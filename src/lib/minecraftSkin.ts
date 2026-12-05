import { isTauri } from '@tauri-apps/api/core';
import { BaseDirectory, readTextFile, writeTextFile } from '@tauri-apps/plugin-fs';

const SKIN_CACHE_FILE = 'minecraft-skin-cache.json';
const PROFILE_REQUEST_INTERVAL = 60_000;
const MAX_SKIN_PNG_BYTES = 4 * 1024 * 1024;
export const MINECRAFT_SKIN_HEAD_REFRESH_EVENT = 'minecraft-skin-head-refreshed';

interface SessionProfile {
  properties?: Array<{ name: string; value: string }>;
}

interface TextureProperty {
  textures?: {
    SKIN?: { url?: string };
    CAPE?: { url?: string };
  };
}

interface SkinCacheEntry {
  skinPngBase64?: string;
  skinUrl?: string;
  capeUrl?: string;
  profileFetchedAt?: number;
}

type SkinCache = Record<string, SkinCacheEntry>;

export interface MinecraftTextureProfile {
  skinUrl?: string;
  capeUrl?: string;
}

const skinHeadCache = new Map<string, string>();
const skinHeadLoads = new Map<string, Promise<string | undefined>>();
const textureProfileLoads = new Map<string, Promise<MinecraftTextureProfile>>();
let diskCache: SkinCache | undefined;
let diskCacheLoad: Promise<SkinCache> | undefined;
let diskCacheWrite: Promise<void> = Promise.resolve();

export function getMinecraftTextureUrl(value?: string): string | undefined {
  if (!value) return undefined;

  try {
    const url = new URL(value);
    if (
      url.hostname !== 'textures.minecraft.net'
      || url.username
      || url.password
      || url.port
      || !url.pathname.startsWith('/texture/')
    ) {
      return undefined;
    }

    if (url.protocol === 'http:') url.protocol = 'https:';
    return url.protocol === 'https:' ? url.href : undefined;
  } catch {
    return undefined;
  }
}

export function normalizeMinecraftUuid(value?: string): string | undefined {
  const normalized = value?.replace(/-/g, '').toLowerCase();
  return normalized && /^[0-9a-f]{32}$/.test(normalized) ? normalized : undefined;
}

export async function getMinecraftTextureProfile(
  uuid: string,
  forceRefresh = false,
): Promise<MinecraftTextureProfile> {
  const normalizedUuid = normalizeMinecraftUuid(uuid);
  if (!normalizedUuid) throw new Error('A valid Minecraft UUID is required to load a skin.');

  const cachedLoad = textureProfileLoads.get(normalizedUuid);
  if (cachedLoad) return cachedLoad;

  const cache = await loadSkinCache();
  const cached = cache[normalizedUuid];
  if (!forceRefresh && cached?.profileFetchedAt) return cachedProfile(cached);
  if (forceRefresh && cached?.profileFetchedAt
      && Date.now() - cached.profileFetchedAt < PROFILE_REQUEST_INTERVAL) {
    return cachedProfile(cached);
  }

  const request = fetchTextureProfile(normalizedUuid, cached);
  textureProfileLoads.set(normalizedUuid, request);
  try {
    return await request;
  } finally {
    if (textureProfileLoads.get(normalizedUuid) === request) {
      textureProfileLoads.delete(normalizedUuid);
    }
  }
}

export async function getMinecraftSkinHead(
  uuid?: string,
  skinUrl?: string,
  forceRefresh = false,
): Promise<string | undefined> {
  const normalizedUuid = normalizeMinecraftUuid(uuid);
  if (!normalizedUuid) return undefined;

  if (!forceRefresh) {
    const inMemory = skinHeadCache.get(normalizedUuid);
    if (inMemory) return inMemory;
  }
  const pending = skinHeadLoads.get(normalizedUuid);
  if (pending) return pending;

  const load = loadSkinHead(normalizedUuid, skinUrl, forceRefresh);
  skinHeadLoads.set(normalizedUuid, load);
  try {
    return await load;
  } finally {
    if (skinHeadLoads.get(normalizedUuid) === load) {
      skinHeadLoads.delete(normalizedUuid);
    }
  }
}

export async function refreshMinecraftSkinHead(
  uuid: string,
  skinUrl?: string,
): Promise<string | undefined> {
  const head = await getMinecraftSkinHead(uuid, skinUrl, true);
  const normalizedUuid = normalizeMinecraftUuid(uuid);
  if (head && normalizedUuid && typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent(MINECRAFT_SKIN_HEAD_REFRESH_EVENT, {
      detail: { uuid: normalizedUuid, head },
    }));
  }
  return head;
}

async function loadSkinHead(
  uuid: string,
  fallbackSkinUrl?: string,
  forceRefresh = false,
): Promise<string | undefined> {
  const cache = await loadSkinCache();
  const cached = cache[uuid];
  if (!forceRefresh && cached?.skinPngBase64) {
    const head = `data:image/png;base64,${cached.skinPngBase64}`;
    skinHeadCache.set(uuid, head);
    return head;
  }

  let trustedSkinUrl: string | undefined;
  try {
    const textures = await getMinecraftTextureProfile(uuid, forceRefresh);
    trustedSkinUrl = getMinecraftTextureUrl(textures.skinUrl)
      ?? getMinecraftTextureUrl(fallbackSkinUrl);
  } catch (error) {
    if (cached?.skinPngBase64) {
      const head = `data:image/png;base64,${cached.skinPngBase64}`;
      skinHeadCache.set(uuid, head);
      return head;
    }
    trustedSkinUrl = getMinecraftTextureUrl(fallbackSkinUrl);
    if (!trustedSkinUrl) {
      console.warn('Could not load this Minecraft account skin; using the default head.', error);
      return undefined;
    }
  }
  if (!trustedSkinUrl) return undefined;

  try {
    const response = await fetch(trustedSkinUrl, { cache: 'force-cache' });
    if (!response.ok) throw new Error(`Skin texture request failed (${response.status}).`);
    const bytes = new Uint8Array(await response.arrayBuffer());
    await validateSkinPng(bytes);
    const base64 = bytesToBase64(bytes);
    cache[uuid] = { ...cached, skinUrl: trustedSkinUrl, skinPngBase64: base64 };
    skinHeadCache.set(uuid, `data:image/png;base64,${base64}`);
    await saveSkinCache();
    return skinHeadCache.get(uuid);
  } catch (error) {
    if (cached?.skinPngBase64) {
      const head = `data:image/png;base64,${cached.skinPngBase64}`;
      skinHeadCache.set(uuid, head);
      return head;
    }
    console.warn('Could not download this Minecraft skin; using the default head.', error);
    return undefined;
  }
}

async function fetchTextureProfile(uuid: string, previous: SkinCacheEntry | undefined) {
  const cache = await loadSkinCache();
  cache[uuid] = { ...previous, profileFetchedAt: Date.now() };
  await saveSkinCache();

  const response = await fetch(
    `https://sessionserver.mojang.com/session/minecraft/profile/${encodeURIComponent(uuid)}`,
    { cache: 'no-store' },
  );
  if (!response.ok) throw new Error(`Mojang skin lookup failed (${response.status}).`);

  const profile = await response.json() as SessionProfile;
  const property = profile.properties?.find((entry) => entry.name === 'textures');
  const textures = property ? decodeTextureProperty(property.value).textures : undefined;
  const entry: SkinCacheEntry = {
    ...cache[uuid],
    skinUrl: getMinecraftTextureUrl(textures?.SKIN?.url),
    capeUrl: getMinecraftTextureUrl(textures?.CAPE?.url),
    profileFetchedAt: Date.now(),
  };
  cache[uuid] = entry;
  await saveSkinCache();
  return cachedProfile(entry);
}

function decodeTextureProperty(encoded: string): TextureProperty {
  const normalized = encoded.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=');
  const bytes = Uint8Array.from(atob(padded), (character) => character.charCodeAt(0));
  return JSON.parse(new TextDecoder().decode(bytes)) as TextureProperty;
}

function cachedProfile(entry?: SkinCacheEntry): MinecraftTextureProfile {
  return { skinUrl: entry?.skinUrl, capeUrl: entry?.capeUrl };
}

async function loadSkinCache(): Promise<SkinCache> {
  if (diskCache) return diskCache;
  if (diskCacheLoad) return diskCacheLoad;

  diskCacheLoad = (async () => {
    try {
      const contents = isTauri()
        ? await readTextFile(SKIN_CACHE_FILE, { baseDir: BaseDirectory.AppData })
        : localStorage.getItem(SKIN_CACHE_FILE);
      const parsed = contents ? JSON.parse(contents) as SkinCache : {};
      diskCache = parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {};
    } catch (error) {
      diskCache = {};
      if (isTauri()) console.warn('Could not read the cached Minecraft skins.', error);
    }
    return diskCache;
  })();
  return diskCacheLoad;
}

function saveSkinCache(): Promise<void> {
  const cache = diskCache ?? {};
  const contents = JSON.stringify(cache);
  diskCacheWrite = diskCacheWrite.then(async () => {
    try {
      if (isTauri()) {
        await writeTextFile(SKIN_CACHE_FILE, contents, { baseDir: BaseDirectory.AppData });
      } else {
        localStorage.setItem(SKIN_CACHE_FILE, contents);
      }
    } catch (error) {
      console.warn('Could not persist the Minecraft skin cache.', error);
    }
  });
  return diskCacheWrite;
}

function isPng(bytes: Uint8Array): boolean {
  return bytes.length >= 8
    && bytes[0] === 137
    && bytes[1] === 80
    && bytes[2] === 78
    && bytes[3] === 71
    && bytes[4] === 13
    && bytes[5] === 10
    && bytes[6] === 26
    && bytes[7] === 10;
}

async function validateSkinPng(bytes: Uint8Array): Promise<void> {
  const width = readPngDimension(bytes, 16);
  const height = readPngDimension(bytes, 20);
  if (
    bytes.length > MAX_SKIN_PNG_BYTES
    || !isPng(bytes)
    || width !== 64
    || (height !== 64 && height !== 32)
  ) {
    throw new Error('The Minecraft skin texture was not a valid 64×64 or 64×32 PNG.');
  }

  const pngBuffer = new ArrayBuffer(bytes.byteLength);
  new Uint8Array(pngBuffer).set(bytes);
  const bitmap = await createImageBitmap(new Blob([pngBuffer], { type: 'image/png' }));
  bitmap.close();
}

function readPngDimension(bytes: Uint8Array, offset: number): number {
  if (bytes.length < offset + 4) return 0;
  return ((bytes[offset] << 24) | (bytes[offset + 1] << 16) | (bytes[offset + 2] << 8) | bytes[offset + 3]) >>> 0;
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  const chunkSize = 0x8000;
  for (let offset = 0; offset < bytes.length; offset += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + chunkSize));
  }
  return btoa(binary);
}
