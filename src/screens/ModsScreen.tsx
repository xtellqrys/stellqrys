import { useCallback, useEffect, useRef, useState } from 'react';
import { AlertCircle, CheckCircle2, ChevronLeft, ChevronRight, Download, ExternalLink, FolderOpen, Loader2, Search, ShieldCheck, Trash2, X } from 'lucide-react';
import { isTauri } from '@tauri-apps/api/core';
import { getCurrentWebview } from '@tauri-apps/api/webview';
import { useAppStore, useProfileStore, useVersionStore } from '../stores/appStore';
import { trapTabFocus } from '../lib/focus';
import {
  getMinecraftVersion,
  getProfileVersionId,
  getSupportedHtrVersion,
  getVersionedGameDirectory,
  HTR_CLIENT_VERSIONS,
} from '../lib/htrVersions';
import { ensureHtrFabricProfile } from '../lib/htrClientSetup';
import { getPerformancePackSettings, getPerformancePackConflicts, PERFORMANCE_PACK_MODS, setPerformancePackPreset } from '../lib/performancePack';
import {
  getMinecraftDirectory,
  installHtrClient,
  installLocalMods,
  installFabricLoader,
  installModFromUrl,
  installPerformancePack as installPerformancePackNative,
  listInstalledMods,
  getCurseForgeModDetails,
  getCurseForgeModFiles,
  openExternal,
  openModsFolder as openModsFolderInExplorer,
  setModEnabled,
  searchCurseForge,
  showMessage,
  uninstallMod,
  type CurseForgeMod,
  type CurseForgeFile,
  type InstalledMod,
  type PerformancePackResult,
} from '../tauri-commands';

interface ModrinthProject {
  project_id: string;
  slug: string;
  title: string;
  description: string;
  icon_url?: string;
  downloads: number;
  author?: string;
}

interface ModrinthVersion {
  id: string;
  project_id: string;
  version_number: string;
  name: string;
  game_versions: string[];
  loaders: string[];
  files: Array<{
    filename: string;
    url: string;
    primary: boolean;
    size?: number;
    hashes?: { sha1?: string; sha512?: string };
  }>;
  version_type: 'release' | 'beta' | 'alpha';
  date_published: string;
  downloads: number;
  dependencies?: Array<{
    project_id: string | null;
    version_id: string | null;
    dependency_type: 'required' | 'optional' | 'incompatible' | 'embedded';
  }>;
}

interface ModrinthProjectMetadata {
  id?: string;
  game_versions?: string[];
  loaders?: string[];
  title: string;
  description?: string;
  icon_url?: string;
  author?: string;
  downloads?: number;
  license?: {
    id?: string;
    name?: string;
  };
}

interface ModInstallVersion {
  id: string;
  versionNumber: string;
  channel: 'Release' | 'Beta' | 'Alpha';
  publishedAt: string;
  downloads: number;
  fileSize: number;
  fileName: string;
  downloadUrl?: string;
  sha1?: string;
  sha512?: string;
  requiredDependencies: string[];
  modrinthVersion?: ModrinthVersion;
  curseForgeFile?: CurseForgeFile;
}

interface GameVersionTag {
  version: string;
  version_type: string;
  major?: boolean;
}

const performanceMods = [
  { projectId: 'AANobbMI', purpose: 'Rendering engine and frame pacing' },
  { projectId: 'gvQqBUqZ', purpose: 'World simulation and tick optimizations' },
  { projectId: 'uXXizFIs', purpose: 'Lower memory use' },
  { projectId: 'NNAgCjsB', purpose: 'Skip rendering occluded entities' },
  { projectId: '5ZwdcRci', purpose: 'Immediate-mode rendering optimizations' },
] as const;

const popularModsCache = new Map<string, {
  cachedAt: number;
  results: ModResult[];
  totalCount: number;
}>();
const POPULAR_MODS_CACHE_TTL = 5 * 60 * 1000;
const modSearchResultsCache = new Map<string, {
  cachedAt: number;
  results: ModResult[];
  totalCount: number;
}>();
const MOD_SEARCH_CACHE_TTL = 3 * 60 * 1000;
const modrinthGameVersionTagsCache = new Map<string, GameVersionTag[]>();
const modInstallVersionsCache = new Map<string, { cachedAt: number; versions: ModInstallVersion[] }>();
const MOD_INSTALL_CACHE_TTL = 3 * 60 * 1000;
type HtrMinecraftVersion = (typeof HTR_CLIENT_VERSIONS)[number]['minecraftVersion'];

const modLoaderOptions = ['fabric', 'forge', 'neoforge', 'quilt'] as const;
type ModLoader = typeof modLoaderOptions[number];

async function fetchCompatibleModrinthVersions(
  projectId: string,
  mcVersion: string,
  loader: ModLoader = 'fabric',
): Promise<ModrinthVersion[]> {
  const query = new URLSearchParams({
    game_versions: JSON.stringify([mcVersion]),
    loaders: JSON.stringify([loader]),
  });
  const response = await fetch(
    `https://api.modrinth.com/v2/project/${encodeURIComponent(projectId)}/version?${query}`,
    { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
  );
  if (!response.ok) throw new Error(`Could not load compatible mod files (${response.status}).`);
  const versions = await response.json() as ModrinthVersion[];
  return versions.filter((version) =>
    version.game_versions.includes(mcVersion) && version.loaders.includes(loader),
  );
}

async function fetchModrinthProjectMetadata(projectId: string): Promise<ModrinthProjectMetadata> {
  const response = await fetch(
    `https://api.modrinth.com/v2/project/${encodeURIComponent(projectId)}`,
    { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
  );
  if (!response.ok) throw new Error(`Could not verify project details (${response.status}).`);
  return await response.json() as ModrinthProjectMetadata;
}

async function fetchModrinthGameVersionTags(): Promise<GameVersionTag[]> {
  const cached = modrinthGameVersionTagsCache.get('all');
  if (cached) return cached;
  const response = await fetch('https://api.modrinth.com/v2/tag/game_version', {
    headers: { 'User-Agent': 'HTRLauncher/1.0.15' },
  });
  if (!response.ok) throw new Error(`Could not load Minecraft version metadata (${response.status}).`);
  const tags = await response.json() as GameVersionTag[];
  modrinthGameVersionTagsCache.set('all', tags);
  return tags;
}

function compareGameVersions(left: string, right: string): number {
  return right.localeCompare(left, undefined, { numeric: true, sensitivity: 'base' });
}

function mapModrinthInstallVersions(versions: ModrinthVersion[]): ModInstallVersion[] {
  return versions.flatMap((version) => {
    const file = version.files.find((candidate) => candidate.primary) || version.files[0];
    if (!file) return [];
    const channel: ModInstallVersion['channel'] = version.version_type === 'alpha'
      ? 'Alpha'
      : version.version_type === 'beta' ? 'Beta' : 'Release';
    return [{
      id: version.id,
      versionNumber: version.version_number,
      channel,
      publishedAt: version.date_published,
      downloads: version.downloads,
      fileSize: file.size || 0,
      fileName: file.filename,
      downloadUrl: file.url,
      sha1: file.hashes?.sha1,
      sha512: file.hashes?.sha512,
      requiredDependencies: (version.dependencies || [])
        .filter((dependency) => dependency.dependency_type === 'required')
        .map((dependency) => dependency.project_id || dependency.version_id)
        .filter((id): id is string => !!id),
      modrinthVersion: version,
    }];
  }).sort((left, right) => right.publishedAt.localeCompare(left.publishedAt));
}

function mapCurseForgeInstallVersions(files: CurseForgeFile[]): ModInstallVersion[] {
  return files.map((file) => {
    const channel: ModInstallVersion['channel'] = file.releaseType === 3
      ? 'Alpha'
      : file.releaseType === 2 ? 'Beta' : 'Release';
    return {
      id: String(file.id),
      versionNumber: file.displayName || file.fileName,
      channel,
      publishedAt: file.fileDate,
      downloads: file.downloadCount,
      fileSize: file.fileLength,
      fileName: file.fileName,
      downloadUrl: file.downloadUrl,
      sha1: file.sha1,
      requiredDependencies: file.dependencies
        .filter((dependency) => dependency.relationType === 3)
        .map((dependency) => String(dependency.modId)),
      curseForgeFile: file,
    };
  }).sort((left, right) => right.publishedAt.localeCompare(left.publishedAt));
}

function formatFileSize(bytes: number): string {
  if (!bytes) return 'Size unavailable';
  const units = ['B', 'KB', 'MB', 'GB'];
  let size = bytes;
  let unitIndex = 0;
  while (size >= 1024 && unitIndex < units.length - 1) {
    size /= 1024;
    unitIndex += 1;
  }
  return `${size.toFixed(unitIndex ? 1 : 0)} ${units[unitIndex]}`;
}

async function fetchModrinthVersion(
  projectId: string,
  mcVersion: string,
  loader: ModLoader = 'fabric',
): Promise<ModrinthVersion> {
  const compatible = await fetchCompatibleModrinthVersions(projectId, mcVersion, loader);
  const [version] = compatible;
  if (!version) throw new Error(`No ${loader}-compatible version was found for Minecraft ${mcVersion}.`);
  return version;
}

async function fetchModrinthVersionById(versionId: string): Promise<ModrinthVersion> {
  const response = await fetch(
    `https://api.modrinth.com/v2/version/${encodeURIComponent(versionId)}`,
    { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
  );
  if (!response.ok) throw new Error(`Could not load required mod version (${response.status}).`);
  return await response.json() as ModrinthVersion;
}

async function resolveModrinthDependencies(
  projectId: string,
  mcVersion: string,
  loader: ModLoader = 'fabric',
  rootVersion?: ModrinthVersion,
  includeDependencies = true,
): Promise<ModrinthVersion[]> {
  const resolved: ModrinthVersion[] = [];
  const visited = new Set<string>();

  const visit = async (version: ModrinthVersion): Promise<void> => {
    if (visited.has(version.project_id)) return;
    visited.add(version.project_id);
    for (const dependency of includeDependencies ? version.dependencies || [] : []) {
      if (dependency.dependency_type !== 'required') continue;
      const requiredVersion = dependency.version_id
        ? await fetchModrinthVersionById(dependency.version_id)
        : dependency.project_id
          ? await fetchModrinthVersion(dependency.project_id, mcVersion, loader)
          : null;
      if (!requiredVersion) {
        throw new Error('Modrinth returned an invalid required dependency.');
      }
      const compatible = requiredVersion.game_versions.includes(mcVersion) &&
        requiredVersion.loaders.includes(loader);
      const compatibleVersion = compatible
        ? requiredVersion
        : dependency.project_id
          ? await fetchModrinthVersion(dependency.project_id, mcVersion, loader)
          : null;
      if (!compatibleVersion) {
        throw new Error(`A required dependency does not support Minecraft ${mcVersion} with ${loader}.`);
      }
      await visit(compatibleVersion);
    }
    resolved.push(version);
  };

  await visit(rootVersion || await fetchModrinthVersion(projectId, mcVersion, loader));
  return resolved;
}

interface TrackedMod {
  gameDir: string;
  fileName: string;
  name: string;
  provider: 'modrinth' | 'curseforge';
  projectId?: string;
  slug?: string;
  installedVersion: string;
  latestVersion?: string;
  updateAvailable?: boolean;
  updateCheckError?: string;
}

function normalizeModFileName(fileName: string): string {
  return fileName.toLowerCase().replace(/\.temp(?=\.jar$)/, '');
}

function compareMinecraftVersions(left: string, right: string): number | undefined {
  const parse = (version: string) => {
    if (!/^\d+(?:\.\d+){0,3}$/.test(version)) return undefined;
    return version.split('.').map(Number);
  };
  const leftParts = parse(left);
  const rightParts = parse(right);
  if (!leftParts || !rightParts) return undefined;
  for (let index = 0; index < Math.max(leftParts.length, rightParts.length); index += 1) {
    const difference = (leftParts[index] || 0) - (rightParts[index] || 0);
    if (difference !== 0) return difference;
  }
  return 0;
}

function minecraftConstraintMatches(constraint: string, minecraftVersion: string): boolean | undefined {
  if (constraint.trim() === '*') return true;
  const clauses = constraint.trim().split(/[\s,]+/).filter(Boolean);
  if (clauses.length === 0) return undefined;
  for (const clause of clauses) {
    const match = clause.match(/^(>=|<=|>|<|=|\^|~)?(\d+(?:\.\d+){0,3})$/);
    if (!match) return undefined;
    const operator = match[1] || '=';
    const comparison = compareMinecraftVersions(minecraftVersion, match[2]);
    if (comparison === undefined) return undefined;
    const rangeParts = match[2].split('.').map(Number);
    const major = rangeParts[0] || 0;
    const minor = rangeParts[1] || 0;
    const patch = rangeParts[2] || 0;
    const belowCaretUpperBound = major > 0
      ? compareMinecraftVersions(minecraftVersion, `${major + 1}.0.0`)! < 0
      : minor > 0
        ? compareMinecraftVersions(minecraftVersion, `0.${minor + 1}.0`)! < 0
        : compareMinecraftVersions(minecraftVersion, `0.0.${patch + 1}`)! < 0;
    const matches = operator === '>=' ? comparison >= 0
      : operator === '<=' ? comparison <= 0
        : operator === '>' ? comparison > 0
          : operator === '<' ? comparison < 0
            : operator === '^' ? comparison >= 0 && belowCaretUpperBound
              : operator === '~'
                ? comparison >= 0 && compareMinecraftVersions(minecraftVersion, `${major}.${minor + 1}.0`)! < 0
                : comparison === 0;
    if (!matches) return false;
  }
  return true;
}

function getMinecraftCompatibilityWarning(mod: InstalledMod, minecraftVersion: string): string | undefined {
  if (!minecraftVersion) return undefined;
  if (mod.minecraftBreaks) {
    const breaksSelectedVersion = minecraftConstraintMatches(mod.minecraftBreaks, minecraftVersion);
    if (breaksSelectedVersion === true) {
      return `This mod declares that it breaks on Minecraft ${minecraftVersion}.`;
    }
  }
  if (!mod.minecraftDependency) {
    return 'This mod does not declare Minecraft version support; compatibility is unknown.';
  }
  const supportsSelectedVersion = minecraftConstraintMatches(mod.minecraftDependency, minecraftVersion);
  if (supportsSelectedVersion === false) {
    return `This mod requires Minecraft ${mod.minecraftDependency}; it may not support ${minecraftVersion}.`;
  }
  if (supportsSelectedVersion === undefined) {
    return `Could not verify this mod's Minecraft version constraint (${mod.minecraftDependency}).`;
  }
  if (minecraftVersion.startsWith('26.') && mod.minecraftDependency !== '*' && !mod.minecraftDependency.includes(minecraftVersion)) {
    return `This mod's metadata does not explicitly confirm support for Minecraft ${minecraftVersion}.`;
  }
  return undefined;
}

type ModResult =
  | { provider: 'modrinth'; project: ModrinthProject }
  | { provider: 'curseforge'; project: CurseForgeMod };

interface ModrinthSearchResponse {
  hits: ModrinthProject[];
  total_hits: number;
}

function cacheModSearchResults(
  key: string,
  value: { results: ModResult[]; totalCount: number },
): void {
  const now = Date.now();
  for (const [cachedKey, cached] of modSearchResultsCache) {
    if (now - cached.cachedAt >= MOD_SEARCH_CACHE_TTL) {
      modSearchResultsCache.delete(cachedKey);
    }
  }
  while (modSearchResultsCache.size >= 100) {
    const oldestKey = modSearchResultsCache.keys().next().value;
    if (oldestKey === undefined) break;
    modSearchResultsCache.delete(oldestKey);
  }
  modSearchResultsCache.set(key, { ...value, cachedAt: now });
}

async function searchModrinth(
  query: string,
  mcVersion: string,
  loader: string,
  offset: number,
  popular = false,
): Promise<{ results: ModResult[]; totalCount: number }> {
  const facets = JSON.stringify([
    [`versions:${mcVersion}`],
    [`categories:${loader}`],
    ['project_type:mod'],
  ]);
  const params = new URLSearchParams({
    query: query.trim(),
    limit: '20',
    offset: String(offset),
    facets,
  });
  if (popular) params.set('index', 'downloads');
  const response = await fetch(`https://api.modrinth.com/v2/search?${params}`, {
    headers: { 'User-Agent': 'HTRLauncher/1.0.13' },
  });
  if (!response.ok) {
    const body = await response.text();
    throw new Error(`Modrinth search failed (${response.status})${body ? `: ${body.slice(0, 500)}` : ''}.`);
  }
  const data = await response.json() as ModrinthSearchResponse;
  return {
    results: data.hits.map((project) => ({ provider: 'modrinth', project })),
    totalCount: data.total_hits,
  };
}

function getProfileLoader(versionId: string): string {
  if (versionId.startsWith('forge-')) return 'forge';
  if (versionId.startsWith('neoforge-')) return 'neoforge';
  if (versionId.startsWith('quilt-loader-')) return 'quilt';
  if (versionId.startsWith('fabric-loader-')) return 'fabric';
  return 'vanilla';
}

function loadTrackedMods(): TrackedMod[] {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem('tans-launcher-installed-mods') || '[]');
    if (!Array.isArray(stored)) return [];
    return stored.filter((item): item is TrackedMod =>
      !!item &&
      typeof item === 'object' &&
      typeof item.gameDir === 'string' &&
      typeof item.fileName === 'string' &&
      typeof item.name === 'string' &&
      (item.provider === 'modrinth' || item.provider === 'curseforge') &&
      typeof item.installedVersion === 'string',
    );
  } catch {
    return [];
  }
}

type ModsView = 'installed' | 'find';

interface ModInstallTarget {
  result: ModResult;
  existing?: TrackedMod;
}

interface CuratedModReview {
  minecraftVersion: string;
  mods: Array<{
    target: ModResult;
    versionNumber: string;
    licenseName: string;
    licenseId: string;
    purpose: string;
  }>;
  skipped: Array<{ projectId: string; reason: string }>;
}

interface ModNotice {
  title: string;
  message: string;
  kind: 'success' | 'warning' | 'error';
}

interface ModInstallConfirmation {
  title: string;
  message: string;
  details: string[];
  confirmLabel: string;
  onConfirm: () => void;
}

function ModsManager({ view, embedded = false }: { view: ModsView; embedded?: boolean }) {
  const { settings, addLog, setActiveTab } = useAppStore();
  const {
    selectedVersionId: storedSelectedVersionId,
    manifest,
    setSelectedVersion,
  } = useVersionStore();
  const { profiles, activeProfileId, updateProfile } = useProfileStore();
  const activeProfile = profiles.find((profile) => profile.id === activeProfileId);
  const selectedVersionId = getProfileVersionId(
    activeProfile?.versionId,
    manifest?.latest.release,
    storedSelectedVersionId,
  );
  const mcVersion = selectedVersionId ? getMinecraftVersion(selectedVersionId) : '';
  const [gameDir, setGameDir] = useState('');
  const [installedMods, setInstalledMods] = useState<InstalledMod[]>([]);
  const [isLoadingInstalledMods, setIsLoadingInstalledMods] = useState(true);
  const [installedModsError, setInstalledModsError] = useState<string | null>(null);
  const [query, setQuery] = useState('');
  const [searchError, setSearchError] = useState<string | null>(null);
  const [installedModsQuery, setInstalledModsQuery] = useState('');
  const [installedModsFilter, setInstalledModsFilter] = useState('');
  const [provider, setProvider] = useState<'modrinth' | 'curseforge'>('modrinth');
  const [results, setResults] = useState<ModResult[]>([]);
  const [totalSearchResults, setTotalSearchResults] = useState(0);
  const [searchPageIndex, setSearchPageIndex] = useState(0);
  const [sourceNotice, setSourceNotice] = useState<string | null>(null);
  const [modrinthInstalledResults, setModrinthInstalledResults] = useState<Record<string, InstalledMod>>({});
  const [modrinthMetadataBySha1, setModrinthMetadataBySha1] = useState<Record<string, ModrinthProjectMetadata>>({});
  const [checkingInstalledResults, setCheckingInstalledResults] = useState(false);
  const [isSearching, setIsSearching] = useState(false);
  const [installing, setInstalling] = useState<string | null>(null);
  const [installTarget, setInstallTarget] = useState<ModInstallTarget | null>(null);
  const [curatedInstallQueue, setCuratedInstallQueue] = useState<ModResult[]>([]);
  const [curatedModReview, setCuratedModReview] = useState<CuratedModReview | null>(null);
  const [modNotice, setModNotice] = useState<ModNotice | null>(null);
  const [installConfirmation, setInstallConfirmation] = useState<ModInstallConfirmation | null>(null);
  const [installGameVersionOptions, setInstallGameVersionOptions] = useState<string[]>([]);
  const [releaseGameVersionSet, setReleaseGameVersionSet] = useState<Set<string>>(new Set());
  const [installLoaders, setInstallLoaders] = useState<string[]>([]);
  const [selectedInstallGameVersion, setSelectedInstallGameVersion] = useState('');
  const [selectedInstallLoader, setSelectedInstallLoader] = useState('');
  const [installVersionsByLoader, setInstallVersionsByLoader] = useState<Record<string, ModInstallVersion[]>>({});
  const [selectedInstallVersionId, setSelectedInstallVersionId] = useState('');
  const [showAllGameVersions, setShowAllGameVersions] = useState(false);
  const [includeRequiredDependencies, setIncludeRequiredDependencies] = useState(true);
  const [isLoadingInstallOptions, setIsLoadingInstallOptions] = useState(false);
  const [isInstallingSelectedVersion, setIsInstallingSelectedVersion] = useState(false);
  const [installDialogError, setInstallDialogError] = useState<string | null>(null);
  const [installProjectMetadata, setInstallProjectMetadata] = useState<ModrinthProjectMetadata | null>(null);
  const [installRetryCount, setInstallRetryCount] = useState(0);
  const [trackedMods, setTrackedMods] = useState<TrackedMod[]>(loadTrackedMods);
  const [isDraggingOver, setIsDraggingOver] = useState(false);
  const [togglingMod, setTogglingMod] = useState<string | null>(null);
  const [uninstallingMod, setUninstallingMod] = useState<string | null>(null);
  const [pendingUninstall, setPendingUninstall] = useState<string | null>(null);
  const [uninstallError, setUninstallError] = useState<string | null>(null);
  const [uninstallToast, setUninstallToast] = useState<{ kind: 'success' | 'error'; message: string } | null>(null);
  const [performanceResults, setPerformanceResults] = useState<PerformancePackResult[]>([]);
  const [openingModsFolder, setOpeningModsFolder] = useState(false);
  const dropZoneRef = useRef<HTMLDivElement>(null);
  const uninstallTriggerRef = useRef<HTMLButtonElement | null>(null);
  const uninstallCloseButtonRef = useRef<HTMLButtonElement>(null);
  const installCloseButtonRef = useRef<HTMLButtonElement>(null);
  const modalFocusRef = useRef<HTMLElement>(null);
  const installedModsRequestRef = useRef(0);
  const searchRequestRef = useRef(0);
  const installDialogRef = useRef<HTMLElement>(null);
  const wasUninstallDialogOpenRef = useRef(false);
  const lastSearchKeyRef = useRef('');
  const enabledModCount = installedMods.filter((mod) => mod.enabled).length;
  const selectedIsFabric = selectedVersionId?.startsWith('fabric-loader-') || false;
  const fabricInstallLabel = selectedIsFabric
    ? 'Fabric Installed · 1.21.11'
    : 'Install Fabric for 1.21.11';
  const activeLoader = getProfileLoader(selectedVersionId || '');
  const selectedLoader = activeLoader === 'vanilla' ? 'fabric' : activeLoader;
  const performancePack = getPerformancePackSettings(activeProfile);

  useEffect(() => {
    localStorage.setItem('tans-launcher-installed-mods', JSON.stringify(trackedMods));
  }, [trackedMods]);

  useEffect(() => {
    if (!uninstallToast) return;
    const timeout = window.setTimeout(() => setUninstallToast(null), 3600);
    return () => window.clearTimeout(timeout);
  }, [uninstallToast]);

  useEffect(() => {
    if (installTarget) requestAnimationFrame(() => installCloseButtonRef.current?.focus());
  }, [installTarget]);

  useEffect(() => {
    if (curatedModReview || modNotice || installConfirmation) {
      requestAnimationFrame(() => modalFocusRef.current?.focus());
    }
  }, [curatedModReview, installConfirmation, modNotice]);

  useEffect(() => {
    if (pendingUninstall) {
      wasUninstallDialogOpenRef.current = true;
      requestAnimationFrame(() => uninstallCloseButtonRef.current?.focus());
    } else if (wasUninstallDialogOpenRef.current) {
      wasUninstallDialogOpenRef.current = false;
      uninstallTriggerRef.current?.focus();
    }
  }, [pendingUninstall]);

  const refreshInstalled = useCallback(async (directory: string, requestId?: number) => {
    const activeRequestId = requestId ?? ++installedModsRequestRef.current;
    setIsLoadingInstalledMods(true);
    setInstalledModsError(null);
    try {
      const mods = await listInstalledMods(directory);
      if (activeRequestId !== installedModsRequestRef.current) return;
      setInstalledMods(mods);
    } catch (error) {
      if (activeRequestId !== installedModsRequestRef.current) return;
      const message = error instanceof Error ? error.message : String(error);
      setInstalledModsError(message);
      addLog({ level: 'error', message: 'Failed to list installed mods', context: { error: message } });
      showMessage({ title: 'Installed Mods', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    } finally {
      if (activeRequestId === installedModsRequestRef.current) {
        setIsLoadingInstalledMods(false);
      }
    }
  }, [addLog]);

  useEffect(() => {
    if (selectedVersionId && storedSelectedVersionId !== selectedVersionId) {
      setSelectedVersion(selectedVersionId);
    }
  }, [selectedVersionId, setSelectedVersion, storedSelectedVersionId]);

  const retryLoadInstalledMods = async () => {
    if (gameDir) {
      await refreshInstalled(gameDir);
      return;
    }

    const requestId = ++installedModsRequestRef.current;
    setIsLoadingInstalledMods(true);
    setInstalledModsError(null);
    try {
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const directory = getVersionedGameDirectory(baseDirectory, mcVersion);
      if (requestId !== installedModsRequestRef.current) return;
      setGameDir(directory);
      await refreshInstalled(directory, requestId);
    } catch (error) {
      if (requestId !== installedModsRequestRef.current) return;
      const message = error instanceof Error ? error.message : String(error);
      setInstalledModsError(message);
      setIsLoadingInstalledMods(false);
      addLog({ level: 'error', message: 'Failed to locate the game directory for mods', context: { error: message } });
      showMessage({ title: 'Mods', message, kind: 'error' });
    }
  };

  const handleOpenModsFolder = async () => {
    if (!gameDir || openingModsFolder) return;
    setOpeningModsFolder(true);
    try {
      await openModsFolderInExplorer(gameDir);
      addLog({ level: 'info', message: 'Opened mods folder', context: { gameDir } });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not open mods folder', context: { gameDir, error: message } });
      showMessage({ title: 'Could Not Open Mods Folder', message, kind: 'error' });
    } finally {
      setOpeningModsFolder(false);
    }
  };

  const ensureFabricProfile = useCallback(async (): Promise<string> => {
    if (!selectedVersionId) throw new Error('Select a Minecraft version before installing Fabric.');
    if (selectedVersionId.startsWith('fabric-loader-')) return selectedVersionId;

    const response = await fetch(`https://meta.fabricmc.net/v2/versions/loader/${encodeURIComponent(mcVersion)}`);
    if (!response.ok) throw new Error(`Fabric metadata request failed (${response.status}).`);
    const loaderVersions = await response.json() as Array<{ loader: { version: string; stable: boolean } }>;
    const loader = loaderVersions.find((candidate) => candidate.loader.stable) ?? loaderVersions[0];
    if (!loader) throw new Error(`Fabric does not provide a loader for Minecraft ${mcVersion}.`);

    const fabricVersionId = await installFabricLoader(gameDir, mcVersion, loader.loader.version);
    setSelectedVersion(fabricVersionId);
    if (activeProfileId) updateProfile(activeProfileId, { versionId: fabricVersionId });
    return fabricVersionId;
  }, [activeProfileId, gameDir, mcVersion, selectedVersionId, setSelectedVersion, updateProfile]);

  const handleModEnabledChange = async (fileName: string, enabled: boolean) => {
    if (!gameDir || togglingMod || uninstallingMod || installing !== null) return;
    setTogglingMod(fileName);
    try {
      await setModEnabled(gameDir, fileName, enabled);
      await refreshInstalled(gameDir);
      addLog({ level: 'info', message: `Mod ${enabled ? 'enabled' : 'disabled'}`, context: { fileName, gameDir } });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not change mod state', context: { fileName, error: message } });
      showMessage({ title: 'Mod State Change Failed', message, kind: 'error' });
    } finally {
      setTogglingMod(null);
    }
  };

  const handleUninstallMod = async () => {
    const fileName = pendingUninstall;
    if (!gameDir || !fileName || uninstallingMod || togglingMod || installing !== null) return;
    setUninstallingMod(fileName);
    setUninstallError(null);
    try {
      await uninstallMod(gameDir, fileName);
      setTrackedMods((current) =>
        current.filter((mod) => mod.gameDir !== gameDir || mod.fileName !== fileName),
      );
      setPendingUninstall(null);
      let refreshError: string | null = null;
      try {
        setInstalledMods(await listInstalledMods(gameDir));
        setInstalledModsError(null);
      } catch (error) {
        refreshError = error instanceof Error ? error.message : String(error);
        setInstalledModsError(refreshError);
        addLog({ level: 'warn', message: 'Mod was removed but the installed-mod list could not be refreshed', context: { fileName, error: refreshError } });
      }
      addLog({ level: 'info', message: 'Mod uninstalled', context: { fileName, gameDir } });
      setUninstallToast({
        kind: refreshError ? 'error' : 'success',
        message: refreshError
          ? `Removed ${fileName}, but could not refresh the list: ${refreshError}`
          : `${fileName} was removed from this game directory.`,
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not uninstall mod', context: { fileName, error: message } });
      setUninstallError(message);
    } finally {
      setUninstallingMod(null);
    }
  };

  const installDroppedMods = useCallback(async (sourcePaths: string[]) => {
    if (!sourcePaths.length) return;
    if (installing !== null || togglingMod !== null || uninstallingMod !== null) {
      showMessage({ title: 'Mod Installation', message: 'Wait for the current mod operation to finish before adding local files.', kind: 'warning' });
      return;
    }
    if (!gameDir) {
      showMessage({ title: 'Mods', message: 'The active game directory is not available yet.', kind: 'warning' });
      return;
    }

    setInstalling('local');
    try {
      await ensureFabricProfile();
      const filenames = await installLocalMods(gameDir, sourcePaths);
      await refreshInstalled(gameDir);
      addLog({ level: 'info', message: 'Local mods installed', context: { filenames, gameDir } });
      showMessage({
        title: 'Mods Installed',
        message: `Installed ${filenames.length} mod file(s): ${filenames.join(', ')}`,
        kind: 'info',
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Local mod installation failed', context: { error: message } });
      showMessage({ title: 'Mod Installation Failed', message, kind: 'error' });
    } finally {
      setInstalling(null);
    }
  }, [addLog, ensureFabricProfile, gameDir, installing, refreshInstalled, togglingMod, uninstallingMod]);

  const isPositionOverDropZone = useCallback((position: { x: number; y: number }) => {
    const bounds = dropZoneRef.current?.getBoundingClientRect();
    if (!bounds) return false;
    const scale = window.devicePixelRatio || 1;
    const x = position.x / scale;
    const y = position.y / scale;
    return x >= bounds.left && x <= bounds.right && y >= bounds.top && y <= bounds.bottom;
  }, []);

  useEffect(() => {
    if (!isTauri()) return;
    let unlisten: (() => void) | undefined;
    let disposed = false;
    void getCurrentWebview().onDragDropEvent((event) => {
      const payload = event.payload;
      if (payload.type === 'enter' || payload.type === 'over') {
        setIsDraggingOver(isPositionOverDropZone(payload.position));
      } else if (payload.type === 'leave') {
        setIsDraggingOver(false);
      } else {
        const droppedOnZone = isPositionOverDropZone(payload.position);
        setIsDraggingOver(false);
        if (droppedOnZone) void installDroppedMods(payload.paths);
      }
    }).then((dispose) => {
      if (disposed) dispose();
      else unlisten = dispose;
    }).catch((error) => {
      addLog({ level: 'error', message: 'Could not enable native mod drag and drop', context: { error } });
      showMessage({ title: 'Mod Drop Zone', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    });
    return () => {
      disposed = true;
      unlisten?.();
      setIsDraggingOver(false);
    };
  }, [addLog, installDroppedMods, isPositionOverDropZone]);

  useEffect(() => {
    const requestId = ++installedModsRequestRef.current;
    setGameDir('');
    setInstalledMods([]);
    setIsLoadingInstalledMods(true);
    setInstalledModsError(null);
    let cancelled = false;
    const resolveDirectory = async () => {
      try {
        const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
        const directory = getVersionedGameDirectory(baseDirectory, mcVersion);
        if (cancelled || requestId !== installedModsRequestRef.current) return;
        setGameDir(directory);
        await refreshInstalled(directory, requestId);
      } catch (error) {
        if (!cancelled && requestId === installedModsRequestRef.current) {
          const message = error instanceof Error ? error.message : String(error);
          setInstalledModsError(message);
          setIsLoadingInstalledMods(false);
          addLog({ level: 'error', message: 'Failed to locate the game directory for mods', context: { error: message } });
          showMessage({ title: 'Mods', message: error instanceof Error ? error.message : String(error), kind: 'error' });
        }
      }
    };
    void resolveDirectory();
    return () => {
      cancelled = true;
      if (requestId === installedModsRequestRef.current) {
        installedModsRequestRef.current += 1;
      }
    };
  }, [activeProfile?.gameDir, settings.game.gameDirectory, mcVersion, addLog, refreshInstalled]);

  // [ADDED] Compare tracked Modrinth installs with the newest file compatible with the selected instance.
  useEffect(() => {
    if (!selectedVersionId || !gameDir) return;
    let cancelled = false;
    const tracked = trackedMods.filter((mod) =>
      mod.gameDir === gameDir &&
      mod.provider === 'modrinth' &&
      !!mod.projectId &&
      installedMods.some((installed) => installed.fileName === mod.fileName),
    );
    void Promise.all(tracked.map(async (mod) => {
      try {
        const query = new URLSearchParams({
          game_versions: JSON.stringify([mcVersion]),
          loaders: JSON.stringify(['fabric']),
        });
        const response = await fetch(
          `https://api.modrinth.com/v2/project/${encodeURIComponent(mod.projectId!)}/version?${query}`,
          { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
        );
        if (!response.ok) throw new Error(`Modrinth update check failed (${response.status}).`);
        const versions = await response.json() as ModrinthVersion[];
        const latestVersion = versions[0]?.version_number || versions[0]?.name;
        if (!latestVersion || cancelled) return;
        setTrackedMods((current) => current.map((item) =>
          item.gameDir === mod.gameDir && item.fileName === mod.fileName
            ? { ...item, latestVersion, updateAvailable: latestVersion !== item.installedVersion }
            : item,
        ));
      } catch (error) {
        if (!cancelled) {
          addLog({ level: 'warn', message: `Could not check updates for ${mod.name}`, context: { error } });
        }
      }
    }));
    return () => { cancelled = true; };
  }, [selectedVersionId, gameDir, installedMods, addLog]);

  useEffect(() => {
    if (!selectedVersionId || !gameDir || !isTauri()) return;
    let cancelled = false;
    const tracked = trackedMods.filter((mod) =>
      mod.gameDir === gameDir &&
      mod.provider === 'curseforge' &&
      !!mod.projectId &&
      installedMods.some((installed) => installed.fileName === mod.fileName),
    );
    void Promise.all(tracked.map(async (mod) => {
      try {
        const cacheKey = `curseforge:${mod.projectId}:${mcVersion}:${selectedLoader}`;
        const cached = modInstallVersionsCache.get(cacheKey);
        const versions = cached && Date.now() - cached.cachedAt < MOD_INSTALL_CACHE_TTL
          ? cached.versions
          : mapCurseForgeInstallVersions(await getCurseForgeModFiles(
            Number(mod.projectId),
            mcVersion,
            selectedLoader,
          ));
        if (!cached || Date.now() - cached.cachedAt >= MOD_INSTALL_CACHE_TTL) {
          modInstallVersionsCache.set(cacheKey, { cachedAt: Date.now(), versions });
        }
        const latest = versions.find((version) => version.channel === 'Release') || versions[0];
        if (!latest || cancelled) return;
        setTrackedMods((current) => current.map((item) =>
          item.gameDir === mod.gameDir && item.fileName === mod.fileName
            ? {
              ...item,
              latestVersion: latest.versionNumber,
              updateAvailable: latest.fileName !== item.fileName,
              updateCheckError: undefined,
            }
            : item,
        ));
      } catch (error) {
        const message = error instanceof Error ? error.message : String(error);
        if (!cancelled) {
          setTrackedMods((current) => current.map((item) =>
            item.gameDir === mod.gameDir && item.fileName === mod.fileName
              ? { ...item, updateCheckError: message }
              : item,
          ));
          addLog({ level: 'warn', message: `Could not check CurseForge updates for ${mod.name}`, context: { error: message } });
        }
      }
    }));
    return () => { cancelled = true; };
  }, [selectedVersionId, gameDir, installedMods, mcVersion, selectedLoader, addLog]);

  useEffect(() => {
    const modrinthProjects = results.filter(
      (result): result is Extract<ModResult, { provider: 'modrinth' }> => result.provider === 'modrinth',
    );
    if (!gameDir || !mcVersion || installedMods.length === 0 || modrinthProjects.length === 0) {
      setModrinthInstalledResults({});
      setCheckingInstalledResults(false);
      return;
    }

    let cancelled = false;
    let failedChecks = 0;
    setModrinthInstalledResults({});
    setCheckingInstalledResults(true);
    void Promise.all(modrinthProjects.map(async ({ project }) => {
      try {
        const versions = await fetchCompatibleModrinthVersions(project.project_id, mcVersion);
        const compatibleFiles = new Set(
          versions.flatMap((version) => version.files.map((file) => normalizeModFileName(file.filename))),
        );
        const installed = installedMods.find((mod) => compatibleFiles.has(normalizeModFileName(mod.fileName)));
        return installed ? [project.project_id, installed] as const : null;
      } catch {
        failedChecks += 1;
        return null;
      }
    })).then((matches) => {
      if (cancelled) return;
      const entries = matches.filter((match): match is readonly [string, InstalledMod] => match !== null);
      setModrinthInstalledResults(Object.fromEntries(entries));
      if (failedChecks > 0) {
        addLog({
          level: 'warn',
          message: 'Could not verify installed status for some Modrinth results',
          context: { failedChecks },
        });
      }
    }).finally(() => {
      if (!cancelled) setCheckingInstalledResults(false);
    });

    return () => { cancelled = true; };
  }, [results, gameDir, mcVersion, installedMods, addLog]);

  useEffect(() => {
    let cancelled = false;
    const pending = installedMods.filter((installed) => installed.sha1 && !modrinthMetadataBySha1[installed.sha1]);
    if (pending.length === 0) return;

    void Promise.all(pending.map(async (installed) => {
      try {
        const response = await fetch(
          `https://api.modrinth.com/v2/version_file/${encodeURIComponent(installed.sha1!)}`,
          { headers: { 'User-Agent': 'HTR-Launcher/1.0.14 (contact)' } },
        );
        if (!response.ok) return null;
        const version = await response.json() as { project_id: string };
        if (!version.project_id) return null;
        const projectResponse = await fetch(
          `https://api.modrinth.com/v2/project/${encodeURIComponent(version.project_id)}`,
          { headers: { 'User-Agent': 'HTR-Launcher/1.0.14 (contact)' } },
        );
        if (!projectResponse.ok) return null;
        const project = await projectResponse.json() as ModrinthProjectMetadata;
        return [installed.sha1!, project] as const;
      } catch {
        return null;
      }
    })).then((entries) => {
      if (cancelled) return;
      const resolved = entries.filter((entry): entry is readonly [string, ModrinthProjectMetadata] => entry !== null);
      if (resolved.length === 0) return;
      setModrinthMetadataBySha1((current) => ({
        ...current,
        ...Object.fromEntries(resolved),
      }));
    });

    return () => { cancelled = true; };
  }, [installedMods, modrinthMetadataBySha1]);

  const handleSearch = useCallback(async (searchTerm: string, pageIndex = searchPageIndex) => {
    const requestId = ++searchRequestRef.current;
    const trimmedSearch = searchTerm.trim();
    const searchKey = `${provider}:${mcVersion}:${selectedLoader}:${pageIndex}:${trimmedSearch}`;
    lastSearchKeyRef.current = searchKey;
    if (!selectedVersionId) {
      setSearchError('Select a Minecraft version on the Play page before searching for compatible mods.');
      return;
    }
    if (!trimmedSearch) return;
    const cacheKey = `search:${searchKey}`;
    const cached = modSearchResultsCache.get(cacheKey);
    if (cached && Date.now() - cached.cachedAt < MOD_SEARCH_CACHE_TTL) {
      if (requestId !== searchRequestRef.current) return;
      setResults(cached.results);
      setTotalSearchResults(cached.totalCount);
      setSearchError(null);
      setSourceNotice(provider === 'curseforge' && cached.results.some((result) => result.provider === 'modrinth')
        ? 'Showing cached Modrinth fallback results because CurseForge was unavailable.'
        : null);
      setIsSearching(false);
      return;
    }
    setIsSearching(true);
    setResults([]);
    setTotalSearchResults(0);
    setSearchError(null);
    setSourceNotice(null);
    try {
      let page: { results: ModResult[]; totalCount: number };
      if (provider === 'curseforge') {
        try {
          const curseForgePage = await searchCurseForge(
            trimmedSearch,
            mcVersion,
            selectedLoader,
            false,
            pageIndex * 20,
          );
          if (requestId !== searchRequestRef.current) return;
          page = {
            results: curseForgePage.results.map((project) => ({ provider: 'curseforge', project })),
            totalCount: curseForgePage.totalCount,
          };
        } catch (curseForgeError) {
          const curseForgeMessage = curseForgeError instanceof Error
            ? curseForgeError.message
            : String(curseForgeError);
          try {
            page = await searchModrinth(trimmedSearch, mcVersion, selectedLoader, pageIndex * 20);
            if (requestId !== searchRequestRef.current) return;
          } catch (modrinthError) {
            const modrinthMessage = modrinthError instanceof Error
              ? modrinthError.message
              : String(modrinthError);
            throw new Error(`CurseForge failed: ${curseForgeMessage}. Modrinth fallback failed: ${modrinthMessage}`);
          }
          setSourceNotice(`CurseForge failed: ${curseForgeMessage} Showing Modrinth results instead.`);
          addLog({
            level: 'warn',
            message: 'CurseForge search failed; showing Modrinth fallback results',
            context: { error: curseForgeMessage, query: trimmedSearch },
          });
        }
      } else {
        page = await searchModrinth(trimmedSearch, mcVersion, selectedLoader, pageIndex * 20);
        if (requestId !== searchRequestRef.current) return;
      }
      if (requestId !== searchRequestRef.current) return;
      cacheModSearchResults(cacheKey, {
        results: page.results,
        totalCount: page.totalCount,
      });
      setResults(page.results);
      setTotalSearchResults(page.totalCount);
    } catch (error) {
      if (requestId !== searchRequestRef.current) return;
      const message = error instanceof Error ? error.message : String(error);
      setSearchError(message);
      addLog({ level: 'error', message: 'Mod search failed', context: { provider, error: message } });
    } finally {
      if (requestId === searchRequestRef.current) setIsSearching(false);
    }
  }, [addLog, mcVersion, provider, searchPageIndex, selectedLoader, selectedVersionId]);

  const loadPopularMods = useCallback(async () => {
    const requestId = ++searchRequestRef.current;
    if (!selectedVersionId || !mcVersion) {
      setSearchError('Select a Minecraft version on the Play page to browse compatible mods.');
      setResults([]);
      return;
    }
    const cacheKey = `${provider}:${mcVersion}:${selectedLoader}:${searchPageIndex}`;
    const cached = popularModsCache.get(cacheKey);
    if (cached && Date.now() - cached.cachedAt < POPULAR_MODS_CACHE_TTL) {
      if (requestId !== searchRequestRef.current) return;
      setResults(cached.results);
      setTotalSearchResults(cached.totalCount);
      setSearchError(null);
      setSourceNotice(provider === 'curseforge' && cached.results.some((result) => result.provider === 'modrinth')
        ? 'Showing cached Modrinth fallback results because CurseForge was unavailable.'
        : null);
      setIsSearching(false);
      return;
    }
    const searchCacheKey = `popular:${cacheKey}`;
    const searchCached = modSearchResultsCache.get(searchCacheKey);
    if (searchCached && Date.now() - searchCached.cachedAt < MOD_SEARCH_CACHE_TTL) {
      if (requestId !== searchRequestRef.current) return;
      setResults(searchCached.results);
      setTotalSearchResults(searchCached.totalCount);
      setSearchError(null);
      setSourceNotice(provider === 'curseforge' && searchCached.results.some((result) => result.provider === 'modrinth')
        ? 'Showing cached Modrinth fallback results because CurseForge was unavailable.'
        : null);
      setIsSearching(false);
      return;
    }
    setIsSearching(true);
    setSearchError(null);
    setResults([]);
    setTotalSearchResults(0);
    setSourceNotice(null);
    try {
      let page: { results: ModResult[]; totalCount: number };
      if (provider === 'curseforge') {
        try {
          const curseForgePage = await searchCurseForge(
            '',
            mcVersion,
            selectedLoader,
            true,
            searchPageIndex * 20,
          );
          if (requestId !== searchRequestRef.current) return;
          page = {
            results: curseForgePage.results.map((project) => ({ provider: 'curseforge', project })),
            totalCount: curseForgePage.totalCount,
          };
        } catch (curseForgeError) {
          const curseForgeMessage = curseForgeError instanceof Error
            ? curseForgeError.message
            : String(curseForgeError);
          try {
            page = await searchModrinth('', mcVersion, selectedLoader, searchPageIndex * 20, true);
            if (requestId !== searchRequestRef.current) return;
          } catch (modrinthError) {
            const modrinthMessage = modrinthError instanceof Error
              ? modrinthError.message
              : String(modrinthError);
            throw new Error(`CurseForge failed: ${curseForgeMessage}. Modrinth fallback failed: ${modrinthMessage}`);
          }
          setSourceNotice(`CurseForge failed: ${curseForgeMessage} Showing Modrinth's most-downloaded mods instead.`);
          addLog({
            level: 'warn',
            message: 'CurseForge popular-mod request failed; showing Modrinth fallback results',
            context: { error: curseForgeMessage },
          });
        }
      } else {
        page = await searchModrinth('', mcVersion, selectedLoader, searchPageIndex * 20, true);
        if (requestId !== searchRequestRef.current) return;
      }
      if (requestId !== searchRequestRef.current) return;
      popularModsCache.set(cacheKey, {
        cachedAt: Date.now(),
        results: page.results,
        totalCount: page.totalCount,
      });
      cacheModSearchResults(searchCacheKey, {
        results: page.results,
        totalCount: page.totalCount,
      });
      setResults(page.results);
      setTotalSearchResults(page.totalCount);
    } catch (error) {
      if (requestId !== searchRequestRef.current) return;
      const message = error instanceof Error ? error.message : String(error);
      setSearchError(message);
      addLog({ level: 'error', message: 'Could not load popular mods', context: { provider, error: message } });
    } finally {
      if (requestId === searchRequestRef.current) setIsSearching(false);
    }
  }, [addLog, mcVersion, provider, searchPageIndex, selectedLoader, selectedVersionId]);

  useEffect(() => {
    if (view !== 'find') return;
    if (!query.trim()) {
      void loadPopularMods();
      return;
    }
    const searchKey = `${provider}:${mcVersion}:${selectedLoader}:${searchPageIndex}:${query.trim()}`;
    if (lastSearchKeyRef.current === searchKey) return;
    const timeout = window.setTimeout(() => {
      if (lastSearchKeyRef.current === searchKey) return;
      lastSearchKeyRef.current = searchKey;
      void handleSearch(query, searchPageIndex);
    }, 300);
    return () => window.clearTimeout(timeout);
  }, [handleSearch, loadPopularMods, mcVersion, provider, query, searchPageIndex, selectedLoader, view]);

  const openInstallDialog = (result: ModResult, existing?: TrackedMod) => {
    setInstallTarget({ result, existing });
    setInstallGameVersionOptions([]);
    setReleaseGameVersionSet(new Set());
    setInstallLoaders([]);
    setSelectedInstallGameVersion('');
    setSelectedInstallLoader('');
    setInstallVersionsByLoader({});
    setSelectedInstallVersionId('');
    setShowAllGameVersions(false);
    setIncludeRequiredDependencies(true);
    setInstallProjectMetadata(null);
    setInstallDialogError(null);
  };

  useEffect(() => {
    if (!installTarget) return;
    let cancelled = false;
    setIsLoadingInstallOptions(true);
    setInstallDialogError(null);
    const loadProjectSupport = async () => {
      try {
        const [tags, support] = await Promise.all([
          fetchModrinthGameVersionTags(),
          installTarget.result.provider === 'modrinth'
            ? fetchModrinthProjectMetadata(installTarget.result.project.project_id).then((metadata) => ({
              metadata,
              gameVersions: metadata.game_versions || [],
              loaders: (metadata.loaders || []).map((loader) => loader.toLowerCase()),
            }))
            : Promise.all([
              getCurseForgeModDetails(installTarget.result.project.id),
              Promise.resolve(null),
            ]).then(([details]) => ({
              metadata: null,
              gameVersions: details.gameVersions,
              loaders: details.loaders,
            })),
        ]);
        if (cancelled) return;

        const supportedVersions = [...new Set(support.gameVersions)].sort(compareGameVersions);
        const supportedLoaders = modLoaderOptions.filter((loader) => support.loaders.includes(loader));
        const releaseVersions = new Set(
          tags
            .filter((tag) => tag.version_type === 'release')
            .sort((left, right) => Number(right.major === true) - Number(left.major === true))
            .map((tag) => tag.version),
        );
        setInstallGameVersionOptions(supportedVersions);
        setReleaseGameVersionSet(releaseVersions);
        setInstallLoaders(supportedLoaders);
        setInstallProjectMetadata(support.metadata);
        const profileVersionIsRelease = releaseVersions.has(mcVersion) ||
          (releaseVersions.size === 0 && /^\d+(?:\.\d+)+$/.test(mcVersion));
        const profileVersion = supportedVersions.includes(mcVersion) && profileVersionIsRelease ? mcVersion : '';
        const profileLoader = supportedLoaders.includes(activeLoader as ModLoader) ? activeLoader : '';
        setSelectedInstallGameVersion(profileVersion);
        setSelectedInstallLoader(profileVersion ? profileLoader : '');
      } catch (error) {
        if (!cancelled) {
          const message = error instanceof Error ? error.message : String(error);
          setInstallDialogError(message);
        }
      } finally {
        if (!cancelled) setIsLoadingInstallOptions(false);
      }
    };
    void loadProjectSupport();
    return () => { cancelled = true; };
  }, [activeLoader, installTarget, installRetryCount, mcVersion]);

  useEffect(() => {
    if (!installTarget || !selectedInstallGameVersion || installLoaders.length === 0) {
      setInstallVersionsByLoader({});
      setSelectedInstallVersionId('');
      return;
    }

    let cancelled = false;
    setIsLoadingInstallOptions(true);
    setInstallDialogError(null);
    setInstallVersionsByLoader({});
    setSelectedInstallVersionId('');
    const loadCompatibleVersions = async () => {
      try {
        const entries = await Promise.all(installLoaders.map(async (loader) => {
          const targetId = installTarget.result.provider === 'modrinth'
            ? installTarget.result.project.project_id
            : String(installTarget.result.project.id);
          const cacheKey = `${installTarget.result.provider}:${targetId}:${selectedInstallGameVersion}:${loader}`;
          const cached = modInstallVersionsCache.get(cacheKey);
          if (cached && Date.now() - cached.cachedAt < MOD_INSTALL_CACHE_TTL) {
            return [loader, cached.versions] as const;
          }
          const versions = installTarget.result.provider === 'modrinth'
            ? mapModrinthInstallVersions(await fetchCompatibleModrinthVersions(
              installTarget.result.project.project_id,
              selectedInstallGameVersion,
              loader as ModLoader,
            ))
            : mapCurseForgeInstallVersions(await getCurseForgeModFiles(
              installTarget.result.project.id,
              selectedInstallGameVersion,
              loader,
            ));
          modInstallVersionsCache.set(cacheKey, { cachedAt: Date.now(), versions });
          return [loader, versions] as const;
        }));
        if (cancelled) return;
        const versionsByLoader = Object.fromEntries(entries) as Record<string, ModInstallVersion[]>;
        setInstallVersionsByLoader(versionsByLoader);
        const preferredLoader = versionsByLoader[activeLoader]?.length ? activeLoader : '';
        setSelectedInstallLoader(preferredLoader);
        const preferredVersions = versionsByLoader[preferredLoader] || [];
        const latest = preferredVersions.find((version) => version.channel === 'Release') || preferredVersions[0];
        setSelectedInstallVersionId(latest?.id || '');
      } catch (error) {
        if (!cancelled) {
          const message = error instanceof Error ? error.message : String(error);
          setInstallDialogError(message);
        }
      } finally {
        if (!cancelled) setIsLoadingInstallOptions(false);
      }
    };
    void loadCompatibleVersions();
    return () => { cancelled = true; };
  }, [activeLoader, installLoaders, installRetryCount, installTarget, selectedInstallGameVersion]);

  const completeSelectedModVersionInstall = async (
    target: ModInstallTarget,
    selectedVersion: ModInstallVersion,
    options?: {
      gameVersion: string;
      loader: string;
      includeRequiredDependencies: boolean;
      requiredDependencies: string[];
      notifyOnError?: boolean;
    },
  ) => {
    const result = target.result;
    const resultId = result.provider === 'modrinth' ? result.project.project_id : String(result.project.id);
    const gameVersion = options?.gameVersion ?? selectedInstallGameVersion;
    const loader = options?.loader ?? selectedInstallLoader;
    const shouldInstallDependencies = options?.includeRequiredDependencies ?? includeRequiredDependencies;
    const dependencies = options?.requiredDependencies ?? requiredDependencies;
    setIsInstallingSelectedVersion(true);
    setInstalling(resultId);
    try {
      const replaceOldAfterInstall = !!target.existing && target.existing.fileName !== selectedVersion.fileName;
      if (target.existing) {
        const oldModStillExists = installedMods.some((mod) => mod.fileName === target.existing?.fileName);
        if (oldModStillExists && !replaceOldAfterInstall) {
          await uninstallMod(gameDir, target.existing.fileName);
          setTrackedMods((current) => current.filter((mod) =>
            mod.gameDir !== gameDir || mod.fileName !== target.existing?.fileName,
          ));
        }
      }

      if (result.provider === 'modrinth') {
        if (!selectedVersion.modrinthVersion) throw new Error('Selected Modrinth file metadata is missing.');
        const tree = await resolveModrinthDependencies(
          result.project.project_id,
          gameVersion,
          loader as ModLoader,
          selectedVersion.modrinthVersion,
          shouldInstallDependencies,
        );
        const installedFiles = new Map(
          (await listInstalledMods(gameDir)).map((installed) => [installed.fileName, installed]),
        );
        for (const version of tree) {
          const file = version.files.find((candidate) => candidate.primary) || version.files[0];
          if (!file) throw new Error(`Mod ${version.name} has no downloadable file.`);
          const existing = installedFiles.get(file.filename);
          if (existing) {
            if (!existing.enabled) await setModEnabled(gameDir, file.filename, true);
          } else {
            await installModFromUrl(gameDir, file.url, file.filename, file.hashes?.sha1, file.hashes?.sha512);
          }
          setTrackedMods((current) => [
            ...current.filter((mod) => !(mod.gameDir === gameDir && mod.fileName === file.filename)),
            {
              gameDir,
              fileName: file.filename,
              name: version.project_id === result.project.project_id ? result.project.title : version.name,
              provider: 'modrinth',
              projectId: version.project_id,
              slug: version.project_id === result.project.project_id ? result.project.slug : undefined,
              installedVersion: version.version_number,
            },
          ]);
        }
      } else {
        if (shouldInstallDependencies && dependencies.length > 0) {
          const alreadyInstalled = new Set((await listInstalledMods(gameDir)).map((mod) => mod.fileName));
          for (const dependencyId of dependencies) {
            const numericDependencyId = Number(dependencyId);
            if (!Number.isSafeInteger(numericDependencyId)) continue;
            const [dependencyDetails, dependencyFiles] = await Promise.all([
              getCurseForgeModDetails(numericDependencyId),
              getCurseForgeModFiles(numericDependencyId, gameVersion, loader),
            ]);
            const dependencyVersion = mapCurseForgeInstallVersions(dependencyFiles)
              .find((version) => version.channel === 'Release') || mapCurseForgeInstallVersions(dependencyFiles)[0];
            if (!dependencyVersion?.downloadUrl) {
              throw new Error(`Could not download required dependency ${dependencyDetails.name} from CurseForge.`);
            }
            if (alreadyInstalled.has(dependencyVersion.fileName)) continue;
            await installModFromUrl(
              gameDir,
              dependencyVersion.downloadUrl,
              dependencyVersion.fileName,
              dependencyVersion.sha1,
            );
            alreadyInstalled.add(dependencyVersion.fileName);
            setTrackedMods((current) => [
              ...current.filter((mod) => !(mod.gameDir === gameDir && mod.fileName === dependencyVersion.fileName)),
              {
                gameDir,
                fileName: dependencyVersion.fileName,
                name: dependencyDetails.name,
                provider: 'curseforge',
                projectId: dependencyId,
                installedVersion: dependencyVersion.versionNumber,
              },
            ]);
          }
        }
        const url = selectedVersion.downloadUrl;
        if (!url) {
          const slug = result.project.slug;
          if (!slug) throw new Error('This CurseForge file is not available for direct download and the project has no public slug.');
          await openExternal(`https://www.curseforge.com/minecraft/mc-mods/${encodeURIComponent(slug)}`);
          throw new Error('CurseForge does not allow direct download of this file. The project page was opened in your browser.');
        }
        await installModFromUrl(gameDir, url, selectedVersion.fileName, selectedVersion.sha1);
        setTrackedMods((current) => [
          ...current.filter((mod) => !(mod.gameDir === gameDir && mod.fileName === selectedVersion.fileName)),
          {
            gameDir,
            fileName: selectedVersion.fileName,
            name: result.project.name,
            provider: 'curseforge',
            projectId: String(result.project.id),
            slug: result.project.slug,
            installedVersion: selectedVersion.versionNumber,
          },
        ]);
      }
      if (target.existing && replaceOldAfterInstall &&
          installedMods.some((mod) => mod.fileName === target.existing?.fileName)) {
        await uninstallMod(gameDir, target.existing.fileName);
        setTrackedMods((current) => current.filter((mod) =>
          mod.gameDir !== gameDir || mod.fileName !== target.existing?.fileName,
        ));
      }
      await refreshInstalled(gameDir);
      addLog({ level: 'info', message: 'Mod version installed', context: { provider: result.provider, name: result.provider === 'modrinth' ? result.project.title : result.project.name, version: selectedVersion.versionNumber } });
      if (curatedInstallQueue.length > 0) {
        const [nextTarget, ...remainingTargets] = curatedInstallQueue;
        setCuratedInstallQueue(remainingTargets);
        openInstallDialog(nextTarget);
      } else {
        setInstallTarget(null);
      }
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Mod installation failed', context: { error: message } });
      setInstallDialogError(message);
      if (options?.notifyOnError) {
        await showMessage({ title: 'Mod Update Failed', message, kind: 'error' });
      }
    } finally {
      setIsInstallingSelectedVersion(false);
      setInstalling(null);
    }
  };

  const installSelectedModVersion = async () => {
    const target = installTarget;
    const selectedVersion = (installVersionsByLoader[selectedInstallLoader] || [])
      .find((version) => version.id === selectedInstallVersionId);
    if (!target || !selectedVersion || !selectedInstallGameVersion || !selectedInstallLoader) return;

    const result = target.result;
    const name = result.provider === 'modrinth' ? result.project.title : result.project.name;
    const licenseName = installProjectMetadata?.license?.name || 'License details are not provided by the project API.';
    const licenseId = installProjectMetadata?.license?.id;
    const details = [
      ...(selectedInstallGameVersion !== mcVersion || selectedInstallLoader !== activeLoader
        ? [`This file targets Minecraft ${selectedInstallGameVersion} with ${selectedInstallLoader}; the active profile uses Minecraft ${mcVersion} with ${activeLoader}.`]
        : []),
      `License: ${licenseName}${licenseId ? ` (${licenseId})` : ''}`,
      ...(target.existing
        ? [`Currently installed: ${target.existing.installedVersion}. This will replace that tracked copy.`]
        : []),
      'Review the project license terms before continuing.',
    ];

    setInstallConfirmation({
      title: 'Review mod installation',
      message: `${target.existing ? 'Replace' : 'Install'} ${name} ${selectedVersion.versionNumber}?`,
      details,
      confirmLabel: target.existing ? 'Replace mod' : 'Install mod',
      onConfirm: () => {
        setInstallConfirmation(null);
        void completeSelectedModVersionInstall(target, selectedVersion);
      },
    });
  };

  const installFabric = async () => {
    if (installing !== null || togglingMod !== null || uninstallingMod !== null) return;
    if (!selectedVersionId) {
      setModNotice({ title: 'Version Required', message: 'Select a Minecraft version before installing Fabric.', kind: 'warning' });
      return;
    }
    setInstalling('fabric');
    try {
      const fabricVersionId = await ensureFabricProfile();
      setModNotice({
        title: 'Fabric Loader Installed',
        message: `Fabric Loader is installed for Minecraft ${mcVersion} and is now selected on the Play page.`,
        kind: 'success',
      });
      addLog({ level: 'info', message: 'Fabric installed', context: { fabricVersionId, mcVersion } });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Fabric installation failed', context: { error: message } });
      setModNotice({ title: 'Fabric Installation Failed', message, kind: 'error' });
    } finally {
      setInstalling(null);
    }
  };

  const installHtrClientBuilds = async (targetVersions: HtrMinecraftVersion[], label: string) => {
    if (installing !== null || togglingMod !== null || uninstallingMod !== null) return;
    setInstalling(`htr-client-${label}`);
    const installedVersions: HtrMinecraftVersion[] = [];
    let activeVersion = targetVersions[0];
    try {
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      for (const minecraftVersion of targetVersions) {
        activeVersion = minecraftVersion;
        const fabricProfile = await ensureHtrFabricProfile(baseDirectory, minecraftVersion);
        if (getSupportedHtrVersion(fabricProfile.versionId)?.minecraftVersion !== minecraftVersion) {
          throw new Error(`Fabric profile ${fabricProfile.versionId} is not valid for Minecraft ${minecraftVersion}.`);
        }
        await installHtrClient(fabricProfile.gameDirectory, fabricProfile.versionId);
        installedVersions.push(minecraftVersion);
        addLog({
          level: 'info',
          message: `Installed HTR Client for Minecraft ${minecraftVersion}`,
          context: { gameDir: fabricProfile.gameDirectory, versionId: fabricProfile.versionId },
        });
      }

      setModNotice({
        title: 'HTR Client Installed',
        message: `The HTR Client jar is installed in the separate ${installedVersions.join(' and ')} instance${installedVersions.length === 1 ? '' : 's'}.`,
        kind: 'success',
      });
    } catch (error) {
      const reason = error instanceof Error ? error.message : String(error);
      const message = installedVersions.length > 0
        ? `Installed for Minecraft ${installedVersions.join(', ')}, but setup failed for Minecraft ${activeVersion}: ${reason}`
        : reason;
      addLog({
        level: 'error',
        message: `Could not install HTR Client for Minecraft ${activeVersion}`,
        context: { versions: targetVersions, error: reason },
      });
      setModNotice({ title: 'HTR Client Installation Failed', message, kind: 'error' });
    } finally {
      setInstalling(null);
    }
  };

  const installPerformancePack = async () => {
    if (installing !== null || togglingMod !== null || uninstallingMod !== null) return;
    if (!selectedVersionId || !gameDir) {
      setModNotice({
        title: 'Performance Mods',
        message: 'Select a Minecraft version and wait for the game directory to load first.',
        kind: 'warning',
      });
      return;
    }

    setInstalling('performance-pack');
    try {
      const checks = await Promise.all(performanceMods.map(async (candidate) => {
        try {
          const [project, versions] = await Promise.all([
            fetchModrinthProjectMetadata(candidate.projectId),
            fetchCompatibleModrinthVersions(candidate.projectId, mcVersion),
          ]);
          if (!project.license?.id || !project.license.name) {
            return { candidate, project, version: null, reason: 'No verifiable license metadata' };
          }
          const version = versions[0];
          return version
            ? { candidate, project, version, reason: null }
            : { candidate, project, version: null, reason: `No Fabric file for Minecraft ${mcVersion}` };
        } catch (error) {
          const reason = error instanceof Error ? error.message : String(error);
          return { candidate, project: null, version: null, reason };
        }
      }));
      const compatible = checks.filter(
        (check): check is typeof checks[number] & { project: ModrinthProjectMetadata; version: ModrinthVersion } =>
          check.project !== null && check.version !== null,
      );
      const skipped = checks.filter((check) => !check.project || !check.version);
      if (!compatible.length) {
        throw new Error(`No licensed performance mods are available for Minecraft ${mcVersion}.`);
      }

      const reviewedMods = compatible.map(({ project, version, candidate }) => ({
        target: {
          provider: 'modrinth' as const,
          project: {
            project_id: candidate.projectId,
            slug: candidate.projectId,
            title: project.title,
            description: project.description || '',
            icon_url: project.icon_url,
            downloads: project.downloads || 0,
            author: project.author,
          },
        },
        versionNumber: version.version_number,
        licenseName: project.license?.name || 'License details are not provided by the project API.',
        licenseId: project.license?.id || 'Unknown license ID',
        purpose: candidate.purpose,
      }));
      setCuratedModReview({
        minecraftVersion: mcVersion,
        mods: reviewedMods,
        skipped: skipped.map(({ candidate, reason }) => ({
          projectId: candidate.projectId,
          reason: reason || 'Not available',
        })),
      });
      if (skipped.length) {
        addLog({
          level: 'info',
          message: 'Some curated performance mods were skipped',
          context: { minecraftVersion: mcVersion, skippedCount: skipped.length },
        });
      }
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({
        level: 'error',
        message: 'Performance mod pack installation failed',
        context: { minecraftVersion: mcVersion, error: message },
      });
      setModNotice({
        title: 'Performance Pack Failed',
        message,
        kind: 'error',
      });
    } finally {
      setInstalling(null);
    }
  };

  const confirmCuratedModReview = () => {
    if (!curatedModReview) return;
    const [firstTarget, ...remainingTargets] = curatedModReview.mods.map((mod) => mod.target);
    setCuratedInstallQueue(remainingTargets);
    setCuratedModReview(null);
    if (firstTarget) openInstallDialog(firstTarget);
  };

  const installAutomaticPerformancePack = async () => {
    if (!activeProfileId || !activeProfile || !gameDir || !selectedVersionId) return;
    const supported = getSupportedHtrVersion(selectedVersionId);
    if (!supported) {
      setModNotice({
        title: 'Fabric Required',
        message: 'The Performance Pack requires a supported Fabric profile.',
        kind: 'warning',
      });
      return;
    }
    setInstalling('performance-pack-automatic');
    setPerformanceResults([]);
    const settings = { ...performancePack, enabled: true };
    updateProfile(activeProfileId, { performancePack: settings });
    try {
      const results = await installPerformancePackNative(
        gameDir,
        supported.minecraftVersion,
        supported.loaderVersion,
        PERFORMANCE_PACK_MODS.map(({ key }) => ({
          key,
          enabled: settings.mods[key],
        })),
      );
      setPerformanceResults(results);
      await refreshInstalled(gameDir);
      const ready = results.filter((result) =>
        result.status === 'installed' || result.status === 'cached'
      ).length;
      const skipped = results.length - ready;
      setModNotice({
        title: skipped ? 'Performance Pack Installed with Skips' : 'Performance Pack Installed',
        message: `${ready} mod(s) are ready.${skipped ? ` ${skipped} were unavailable or failed and were left untouched.` : ''}`,
        kind: skipped ? 'warning' : 'success',
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setModNotice({ title: 'Performance Pack Failed', message, kind: 'error' });
    } finally {
      setInstalling(null);
    }
  };

  const filteredInstalledMods = installedMods.filter((installed) => {
    if (!installedModsFilter) return true;
    const tracked = trackedMods.find((mod) => mod.gameDir === gameDir && mod.fileName === installed.fileName);
    return `${installed.fileName} ${tracked?.name || ''}`.toLowerCase().includes(installedModsFilter);
  });
  const installTargetResult = installTarget?.result;
  const installTargetName = installTargetResult
    ? installTargetResult.provider === 'modrinth' ? installTargetResult.project.title : installTargetResult.project.name
    : '';
  const installTargetIcon = installTargetResult
    ? installTargetResult.provider === 'modrinth' ? installTargetResult.project.icon_url : installTargetResult.project.iconUrl
    : undefined;
  const selectedInstallFile = (installVersionsByLoader[selectedInstallLoader] || [])
    .find((version) => version.id === selectedInstallVersionId);
  const visibleGameVersions = installGameVersionOptions.filter((version) =>
    showAllGameVersions || releaseGameVersionSet.has(version) ||
      (releaseGameVersionSet.size === 0 && /^\d+(?:\.\d+)+$/.test(version)),
  );
  const compatibleInstallLoaders = installLoaders.filter((loader) => (installVersionsByLoader[loader] || []).length > 0);
  const requiredDependencies = selectedInstallFile?.requiredDependencies || [];
  const closeInstallDialog = () => {
    if (isInstallingSelectedVersion) return;
    setInstallTarget(null);
    setCuratedInstallQueue([]);
    setInstallDialogError(null);
  };

  return (
    <div className={embedded ? 'space-y-4' : 'max-w-6xl mx-auto space-y-6 animate-in'}>
      {!embedded && <header className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-5">
        <div className="min-w-0">
          <h1 className="text-heading font-semibold">{view === 'find' ? 'Find Mods' : 'Mods'}</h1>
          <p className="mt-1 text-caption text-text-muted">
            {view === 'find'
              ? 'Browse compatible projects for your active Minecraft profile.'
              : 'Manage mods installed in your active game directory.'}
          </p>
          <p className="mt-2 truncate text-caption text-text-subtle">
            {activeProfile?.name || 'No profile selected'} · {selectedVersionId ? mcVersion : 'No Minecraft version selected'}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {view === 'installed' ? (
            <>
              <button type="button" onClick={() => setActiveTab('find-mods')} className="btn-secondary">
                <Search className="h-4 w-4" />
                Browse mods
              </button>
              <span className="badge-primary px-3 py-2">Installed · {installedMods.length}</span>
            </>
          ) : (
            <button type="button" onClick={() => setActiveTab('profiles')} className="btn-secondary">
              Installed · {installedMods.length}
            </button>
          )}
        </div>
      </header>}

      {view === 'find' && enabledModCount > 0 && selectedVersionId && !selectedIsFabric && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-warning/40 bg-warning/10 p-4">
          <p className="text-small">
            {enabledModCount} enabled mod JAR(s) are in this folder, but {selectedVersionId} is vanilla. They will not load until you use a Fabric profile.
          </p>
          <button onClick={() => void installFabric()} disabled={installing !== null} className="btn-secondary shrink-0">
            {installing === 'fabric'
              ? <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              : <ShieldCheck className="mr-2 h-4 w-4" />}
            {fabricInstallLabel}
          </button>
        </div>
      )}

      {/* [ADDED] Native Tauri file-drop events copy local JARs into the active instance. */}
      {view === 'installed' && <div
        ref={dropZoneRef}
        role="region"
        aria-label="Install mods by dropping files or folders"
        aria-live="polite"
        className={`rounded-md border border-dashed p-4 text-left transition-colors ${
          isDraggingOver ? 'border-primary bg-primary/5' : 'border-border bg-surface'
        }`}
      >
        <div className="flex items-center gap-3">
          {installing === 'local' ? <Loader2 className="h-5 w-5 shrink-0 animate-spin text-primary" /> : <Download className="h-5 w-5 shrink-0 text-text-muted" />}
          <div className="min-w-0">
            <p className="font-medium">{isDraggingOver ? 'Drop to install mods' : 'Add local mods'}</p>
            <p className="mt-1 text-caption text-text-muted">Drop JAR files or a mod folder to copy them into this game directory.</p>
          </div>
        </div>
      </div>}

      {view === 'find' && <section id="mod-catalog" className="scroll-mt-6 space-y-4 border-b border-border pb-6">
        <div>
          <h2 className="text-title font-semibold">Find mods</h2>
          <p className="mt-1 text-caption text-text-muted">Search projects compatible with the selected Minecraft version.</p>
        </div>
        <section className="card space-y-4 p-4" aria-labelledby="htr-client-installer-heading">
          <div>
            <h3 id="htr-client-installer-heading" className="font-medium">HTR Client for Fabric</h3>
            <p className="mt-1 text-caption text-text-muted">
              Each version gets its own game directory and compatible Fabric profile, so its mods stay separate.
            </p>
          </div>
          <div className="grid gap-3 md:grid-cols-2">
            {HTR_CLIENT_VERSIONS.map(({ minecraftVersion, javaVersion }) => {
              const installKey = `htr-client-${minecraftVersion}`;
              return (
                <button
                  key={minecraftVersion}
                  type="button"
                  onClick={() => void installHtrClientBuilds([minecraftVersion], minecraftVersion)}
                  disabled={installing !== null || togglingMod !== null || uninstallingMod !== null}
                  aria-busy={installing === installKey}
                  className="flex items-center justify-between gap-3 rounded-lg border border-primary/20 bg-primary/5 p-3 text-left transition-colors hover:bg-primary/10 disabled:opacity-60"
                >
                  <span className="min-w-0">
                    <span className="block font-medium">Minecraft {minecraftVersion}</span>
                    <span className="mt-1 block text-caption text-text-muted">Fabric · Java {javaVersion}</span>
                  </span>
                  {installing === installKey
                    ? <Loader2 className="h-5 w-5 shrink-0 animate-spin text-primary" />
                    : <Download className="h-5 w-5 shrink-0 text-primary" />}
                </button>
              );
            })}
          </div>
          <button
            type="button"
            onClick={() => void installHtrClientBuilds(
              HTR_CLIENT_VERSIONS.map(({ minecraftVersion }) => minecraftVersion),
              'both',
            )}
            disabled={installing !== null || togglingMod !== null || uninstallingMod !== null}
            aria-busy={installing === 'htr-client-both'}
            className="btn-primary"
          >
            {installing === 'htr-client-both'
              ? <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              : <Download className="mr-2 h-4 w-4" />}
            Install both HTR Client jars
          </button>
        </section>
        <section className="card space-y-4 p-4" aria-labelledby="automatic-performance-pack-heading">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="min-w-0">
              <h3 id="automatic-performance-pack-heading" className="font-medium">Automatic Performance Pack</h3>
              <p className="mt-1 text-caption text-text-muted">
                Profile settings are saved automatically. Enabled mods are resolved from Modrinth,
                hash-verified, and refreshed before Play. Unavailable mods are skipped.
              </p>
            </div>
            <label className="flex items-center gap-2 text-small">
              <input
                type="checkbox"
                disabled={!activeProfile}
                checked={performancePack.enabled}
                onChange={(event) => {
                  if (activeProfileId) {
                    updateProfile(activeProfileId, {
                      performancePack: { ...performancePack, enabled: event.target.checked },
                    });
                  }
                }}
              />
              Install before launch
            </label>
          </div>
          {performancePack.needsPrompt && (
            <div className="rounded-md border border-warning/40 bg-warning/10 p-3 text-caption">
              <p>New performance mods are available.</p>
              <div className="mt-2 flex flex-wrap gap-2">
                <button type="button" className="btn-secondary" disabled={!activeProfileId} onClick={() => activeProfileId && updateProfile(activeProfileId, {
                  performancePack: { ...performancePack, preset: 'recommended', needsPrompt: false, mods: setPerformancePackPreset('recommended') },
                })}>Accept Recommended</button>
                <button type="button" className="btn-secondary" disabled={!activeProfileId} onClick={() => activeProfileId && updateProfile(activeProfileId, {
                  performancePack: { ...performancePack, promptDismissed: true, needsPrompt: false },
                })}>Dismiss</button>
              </div>
            </div>
          )}
          <div className="flex flex-wrap gap-2">
            <select
              className="input"
              aria-label="Performance Pack preset"
              value={performancePack.preset || 'custom'}
              disabled={!activeProfile}
              onChange={(event) => {
                const preset = event.target.value;
                if (!activeProfileId) return;
                updateProfile(activeProfileId, {
                  performancePack: preset === 'custom'
                    ? { ...performancePack, preset: 'custom', needsPrompt: false }
                    : { ...performancePack, preset: preset as 'recommended' | 'max-fps' | 'low-ram' | 'minimal', needsPrompt: false, mods: setPerformancePackPreset(preset as 'recommended' | 'max-fps' | 'low-ram' | 'minimal') },
                });
              }}
            >
              <option value="recommended">Recommended</option>
              <option value="max-fps">Max FPS</option>
              <option value="low-ram">Low RAM</option>
              <option value="minimal">Minimal</option>
              <option value="custom">Custom</option>
            </select>
            <button type="button" className="btn-secondary" disabled={!activeProfileId} onClick={() => activeProfileId && updateProfile(activeProfileId, {
              performancePack: { ...performancePack, preset: 'minimal', needsPrompt: false, mods: setPerformancePackPreset('minimal') },
            })}>Safe mode</button>
          </div>
          {getPerformancePackConflicts(performancePack.mods).length > 0 && (
            <p className="text-caption text-warning">Conflicting Performance Pack choices are blocked until they are disabled.</p>
          )}
          <div className="grid gap-2 sm:grid-cols-2">
            {PERFORMANCE_PACK_MODS.map((mod) => {
              const result = performanceResults.find((entry) => entry.key === mod.key);
              return (
                <label key={mod.key} className="flex items-start justify-between gap-3 rounded-md border border-border bg-surface-elevated p-3">
                  <span>
                    <span className="block font-medium">{mod.name}</span>
                    <span className="text-caption text-text-muted">
                      {result
                        ? `${result.status}${result.version ? ` · ${result.version}` : ''}`
                        : mod.description}
                    </span>
                    <span className="mt-1 block text-caption text-text-subtle">
                      {mod.category}
                      {mod.requiredDependency ? ' · Required dependency' : ''}
                      {mod.risky ? ' · Riskier / opt-in' : ''}
                      {mod.conflicts.length > 0 ? ' · Conflicts with HTR Client HUD' : ''}
                    </span>
                  </span>
                  <input
                    type="checkbox"
                    checked={performancePack.mods[mod.key]}
                    disabled={!activeProfile}
                    onChange={(event) => {
                      if (activeProfileId) {
                        if (event.target.checked && mod.conflicts.length > 0) {
                          showMessage({
                            title: 'Conflicting Performance Mod',
                            message: `${mod.name} conflicts with the HTR Client HUD and was not enabled. Use Safe mode if needed.`,
                            kind: 'warning',
                          });
                          return;
                        }
                        updateProfile(activeProfileId, {
                          performancePack: {
                            ...performancePack,
                            mods: { ...performancePack.mods, [mod.key]: event.target.checked },
                          },
                        });
                      }
                    }}
                  />
                </label>
              );
            })}
          </div>
          <button
            type="button"
            onClick={() => void installAutomaticPerformancePack()}
            disabled={!activeProfile || !gameDir || !selectedVersionId || installing !== null}
            className="btn-primary"
          >
            {installing === 'performance-pack-automatic'
              ? <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              : <Download className="mr-2 h-4 w-4" />}
            Install enabled mods now
          </button>
        </section>
        <div className="card flex flex-wrap items-center justify-between gap-4 p-4">
          <div className="min-w-0">
            <h3 className="font-medium">Curated performance mods</h3>
            <p className="mt-1 text-caption text-text-muted">
              Checks current Fabric compatibility and license metadata on Modrinth before each install.
              Review the compatible projects and licenses before continuing.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void installPerformancePack()}
            disabled={!gameDir || !selectedVersionId || installing !== null || togglingMod !== null || uninstallingMod !== null}
            className="btn-secondary shrink-0"
          >
            {installing === 'performance-pack'
              ? <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              : <ShieldCheck className="mr-2 h-4 w-4" />}
            {installing === 'performance-pack' ? 'Checking compatibility…' : 'Review and install'}
          </button>
        </div>
        <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Mod source">
          <button
            type="button"
            aria-pressed={provider === 'modrinth'}
            onClick={() => {
              searchRequestRef.current += 1;
              setIsSearching(false);
              setProvider('modrinth');
              setSearchPageIndex(0);
              setResults([]);
              setTotalSearchResults(0);
              setSearchError(null);
              setSourceNotice(null);
            }}
            className={provider === 'modrinth' ? 'btn-primary' : 'btn-secondary'}
          >
            Modrinth
          </button>
          <button
            type="button"
            aria-pressed={provider === 'curseforge'}
            onClick={() => {
              searchRequestRef.current += 1;
              setIsSearching(false);
              setProvider('curseforge');
              setSearchPageIndex(0);
              setResults([]);
              setTotalSearchResults(0);
              setSearchError(null);
              setSourceNotice(null);
            }}
            className={provider === 'curseforge' ? 'btn-primary' : 'btn-secondary'}
          >
            CurseForge
          </button>
          <button
            type="button"
            onClick={() => void installFabric()}
            disabled={!gameDir || !selectedVersionId || selectedIsFabric || installing !== null || togglingMod !== null || uninstallingMod !== null}
            className="btn-secondary ml-auto"
            aria-label={fabricInstallLabel}
          >
            {installing === 'fabric'
              ? <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              : <ShieldCheck className="mr-2 h-4 w-4" />}
            {fabricInstallLabel}
          </button>
        </div>
        {provider === 'curseforge' && (
          <p className="text-caption text-warning">
            CurseForge requires a developer API key. Configure CURSEFORGE_API_KEY in the native launcher environment; no key is embedded in the frontend.
          </p>
        )}
        <form role="search" onSubmit={(event) => { event.preventDefault(); void handleSearch(query); }} className="flex flex-wrap gap-2">
          <input
            value={query}
            onChange={(event) => {
              searchRequestRef.current += 1;
              setIsSearching(false);
              setQuery(event.target.value);
              setSearchPageIndex(0);
              lastSearchKeyRef.current = '';
              setResults([]);
              setTotalSearchResults(0);
              setSearchError(null);
              setSourceNotice(null);
            }}
            className="input flex-1"
            placeholder="Search mods"
            aria-label="Search mods"
          />
          <button type="submit" className="btn-primary" disabled={isSearching || !selectedVersionId || !query.trim()}>
            {isSearching ? <Loader2 className="mr-2 h-4 w-4 animate-spin" /> : <Search className="mr-2 h-4 w-4" />}
            Search
          </button>
        </form>
      </section>}

      {view === 'find' && <section id="mod-search-results" className="scroll-mt-6 space-y-3">
        <div className="flex items-baseline justify-between gap-3">
          <h2 className="text-title font-semibold">{query.trim() ? 'Search results' : 'Popular mods'}</h2>
          {results.length > 0 && <span className="text-caption text-text-muted">{totalSearchResults.toLocaleString()} found</span>}
        </div>
        {sourceNotice && (
          <p className="rounded-lg border border-warning/40 bg-warning/10 p-3 text-caption text-warning" role="status">
            {sourceNotice}
          </p>
        )}
        {results.map((result) => {
          const id = result.provider === 'modrinth' ? result.project.project_id : String(result.project.id);
          const name = result.provider === 'modrinth' ? result.project.title : result.project.name;
          const description = result.provider === 'modrinth' ? result.project.description : result.project.summary;
          const tracked = result.provider === 'modrinth' && trackedMods.find((mod) =>
            mod.gameDir === gameDir &&
            mod.projectId === result.project.project_id &&
            installedMods.some((installed) => installed.fileName === mod.fileName),
          );
          const installed = tracked
            ? installedMods.find((mod) => mod.fileName === tracked.fileName)
            : result.provider === 'modrinth'
              ? modrinthInstalledResults[result.project.project_id]
              : result.project.fileName
                ? installedMods.find((mod) => normalizeModFileName(mod.fileName) === normalizeModFileName(result.project.fileName!))
                : undefined;
          const checkingInstalledStatus = result.provider === 'modrinth' && checkingInstalledResults && !tracked;
          const iconUrl = result.provider === 'modrinth' ? result.project.icon_url : result.project.iconUrl;
          const downloadCount = result.provider === 'modrinth' ? result.project.downloads : result.project.downloadCount;
          return (
            <article key={`${result.provider}:${id}`} className="card flex items-center gap-4 rounded-lg p-4">
              <div className="flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-md bg-surface-elevated shadow-soft">
                {iconUrl
                  ? <img src={iconUrl} alt="" loading="lazy" referrerPolicy="no-referrer" className="h-full w-full object-cover" onError={(event) => { event.currentTarget.style.display = 'none'; }} />
                  : <ShieldCheck className="h-7 w-7 text-primary" />}
              </div>
              <div className="min-w-0 flex-1">
                <h3 className="truncate font-semibold" title={name}>{name}</h3>
                {result.provider === 'modrinth' && result.project.author && (
                  <p className="mt-0.5 text-caption text-text-subtle">by {result.project.author}</p>
                )}
                <p className="mt-1 line-clamp-2 text-caption text-text-muted" title={description}>{description}</p>
                <p className="mt-1 text-caption text-text-subtle">{downloadCount.toLocaleString()} downloads</p>
              </div>
              <button
                onClick={() => openInstallDialog(result)}
                disabled={installing !== null || togglingMod !== null || uninstallingMod !== null || !gameDir || !!installed || checkingInstalledStatus}
                className="btn-secondary shrink-0"
                aria-label={installed ? `${name} is already installed` : `Install ${name}`}
              >
                {installing === id || checkingInstalledStatus
                  ? <Loader2 className="h-4 w-4 animate-spin" />
                  : installed
                    ? <CheckCircle2 className="h-4 w-4 text-primary" />
                    : <Download className="h-4 w-4" />}
                <span className="ml-2">
                  {installing === id
                    ? 'Installing…'
                    : checkingInstalledStatus
                      ? 'Checking…'
                      : installed
                        ? installed.enabled ? 'Installed' : 'Installed · disabled'
                        : 'Install'}
                </span>
              </button>
            </article>
          );
        })}
        {isSearching && (
          <div className="space-y-3" role="status" aria-label={query.trim() ? 'Searching mods' : 'Loading popular mods'}>
            {[0, 1, 2].map((item) => (
              <div key={item} className="card flex items-center gap-4 rounded-lg p-4">
                <div className="h-14 w-14 shrink-0 animate-pulse rounded-md bg-surface-elevated" />
                <div className="min-w-0 flex-1 space-y-2">
                  <div className="h-4 w-1/3 animate-pulse rounded bg-surface-elevated" />
                  <div className="h-3 w-4/5 animate-pulse rounded bg-surface-elevated" />
                </div>
                <div className="h-9 w-24 animate-pulse rounded-md bg-surface-elevated" />
              </div>
            ))}
          </div>
        )}
        {searchError && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-danger/30 bg-danger-muted p-4" role="alert">
            <p className="text-caption text-text">{searchError}</p>
            <button type="button" className="btn-secondary" onClick={() => query.trim() ? void handleSearch(query) : void loadPopularMods()}>
              Retry
            </button>
          </div>
        )}
        {!results.length && !isSearching && !searchError && (
          <p className="text-caption text-text-muted">
            {query.trim() ? 'No compatible projects found. Try a different search.' : 'No popular mods were found for this version and loader.'}
          </p>
        )}
        {totalSearchResults > 20 && (
          <nav className="flex items-center justify-center gap-3 pt-2" aria-label="Mod search pages">
            <button
              type="button"
              className="btn-secondary"
              disabled={isSearching || searchPageIndex === 0}
              onClick={() => setSearchPageIndex((index) => Math.max(0, index - 1))}
            >
              <ChevronLeft className="mr-1 h-4 w-4" />
              Previous
            </button>
            <span className="text-caption text-text-muted">
              Page {searchPageIndex + 1} of {Math.ceil(totalSearchResults / 20)}
            </span>
            <button
              type="button"
              className="btn-secondary"
              disabled={isSearching || (searchPageIndex + 1) * 20 >= totalSearchResults}
              onClick={() => setSearchPageIndex((index) => index + 1)}
            >
              Next
              <ChevronRight className="ml-1 h-4 w-4" />
            </button>
          </nav>
        )}
      </section>}

      {view === 'installed' && <section id="installed-mods" className="scroll-mt-6 space-y-3 border-t border-border pt-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-title font-semibold">Installed Mods</h2>
          <button
            type="button"
            className="btn-secondary flex items-center gap-2"
            disabled={!gameDir || openingModsFolder}
            onClick={() => void handleOpenModsFolder()}
          >
            {openingModsFolder
              ? <Loader2 className="h-4 w-4 animate-spin" />
              : <FolderOpen className="h-4 w-4" />}
            {openingModsFolder ? 'Opening…' : 'Open Mods Folder'}
          </button>
        </div>
        {!installedModsError && !isLoadingInstalledMods && installedMods.length > 0 && (
          <form
            onSubmit={(event) => {
              event.preventDefault();
              setInstalledModsFilter(installedModsQuery.trim().toLowerCase());
            }}
            className="flex gap-2"
          >
            <input
              type="search"
              value={installedModsQuery}
              onChange={(event) => setInstalledModsQuery(event.target.value)}
              className="input flex-1"
              placeholder="Search installed mods"
              aria-label="Search installed mods"
            />
            <button type="submit" className="btn-primary" disabled={!installedModsQuery.trim()}>
              <Search className="mr-2 h-4 w-4" />
              Search
            </button>
            {installedModsFilter && (
              <button
                type="button"
                className="btn-secondary"
                onClick={() => {
                  setInstalledModsQuery('');
                  setInstalledModsFilter('');
                }}
              >
                Clear
              </button>
            )}
          </form>
        )}
        {installedModsError ? (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-danger/30 bg-danger-muted p-3" role="alert">
            <p className="min-w-0 flex-1 text-caption text-text">{installedModsError}</p>
            <button
              type="button"
              className="btn-secondary shrink-0"
              disabled={isLoadingInstalledMods}
              onClick={() => void retryLoadInstalledMods()}
            >
              Retry
            </button>
          </div>
        ) : isLoadingInstalledMods ? (
          <p className="text-caption text-text-muted" role="status">Loading installed mods…</p>
        ) : installedMods.length > 0
          ? filteredInstalledMods.length > 0
            ? <ul className="space-y-2">{filteredInstalledMods.map((installed) => {
            const { fileName, enabled } = installed;
            const tracked = trackedMods.find((mod) => mod.gameDir === gameDir && mod.fileName === fileName);
          const modrinthMetadata = installed.sha1 ? modrinthMetadataBySha1[installed.sha1] : undefined;
          const displayName = tracked?.name || modrinthMetadata?.title || installed.modName || fileName;
          const description = modrinthMetadata?.description || installed.description || 'No project description available.';
          const iconUrl = modrinthMetadata?.icon_url || installed.iconBase64;
          const knownSource = tracked || (modrinthMetadata?.id ? {
            gameDir,
            fileName,
            name: displayName,
            provider: 'modrinth' as const,
            projectId: modrinthMetadata.id,
            installedVersion: 'Unknown',
          } : undefined);
          const createKnownModResult = (): ModResult | undefined => {
            if (!knownSource?.projectId) return undefined;
            const result: ModResult = knownSource.provider === 'modrinth'
              ? {
                provider: 'modrinth',
                project: {
                  project_id: knownSource.projectId,
                  slug: knownSource.slug || knownSource.projectId,
                  title: knownSource.name,
                  description,
                  icon_url: modrinthMetadata?.icon_url,
                  downloads: 0,
                },
              }
              : {
                provider: 'curseforge',
                project: {
                  id: Number(knownSource.projectId),
                  name: knownSource.name,
                  summary: description,
                  slug: knownSource.slug,
                  downloadCount: 0,
                },
              };
            if (result.provider === 'curseforge' && !Number.isFinite(result.project.id)) return undefined;
            return result;
          };
          const handleChangeVersion = () => {
            const result = createKnownModResult();
            if (!result || !knownSource) return;
            openInstallDialog(result, knownSource);
          };
          const handleUpdateTrackedMod = async () => {
            const result = createKnownModResult();
            if (!result || !knownSource) return;
            try {
              const versions = result.provider === 'modrinth'
                ? mapModrinthInstallVersions(await fetchCompatibleModrinthVersions(
                  result.project.project_id,
                  mcVersion,
                  selectedLoader as ModLoader,
                ))
                : mapCurseForgeInstallVersions(await getCurseForgeModFiles(
                  result.project.id,
                  mcVersion,
                  selectedLoader,
                ));
              const latest = versions.find((version) => version.channel === 'Release') || versions[0];
              if (!latest) throw new Error('No compatible update is available for this Minecraft version and loader.');
              await completeSelectedModVersionInstall(
                { result, existing: knownSource },
                latest,
                {
                  gameVersion: mcVersion,
                  loader: selectedLoader,
                  includeRequiredDependencies: true,
                  requiredDependencies: latest.requiredDependencies,
                  notifyOnError: true,
                },
              );
            } catch (error) {
              const message = error instanceof Error ? error.message : String(error);
              addLog({ level: 'error', message: `Could not update ${knownSource.name}`, context: { error: message } });
              await showMessage({ title: 'Mod Update Failed', message, kind: 'error' });
            }
          };
            return (
            <li key={`${fileName}:${enabled}`} className="card flex flex-wrap items-center gap-4 rounded-lg p-4 text-small">
              <div className="flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-md bg-surface-elevated shadow-soft">
                {iconUrl
                  ? <img src={iconUrl} alt="" loading="lazy" referrerPolicy="no-referrer" className="h-full w-full object-cover" onError={(event) => { event.currentTarget.style.display = 'none'; }} />
                  : <ShieldCheck className="h-7 w-7 text-primary" aria-hidden="true" />}
              </div>
              <div className="min-w-0 flex-1">
                <div className="truncate font-semibold" title={displayName}>{displayName}</div>
                <p className="mt-1 line-clamp-2 text-caption text-text-muted" title={description}>{description}</p>
                {getMinecraftCompatibilityWarning(installed, mcVersion) && (
                  <p className="mt-2 text-caption text-warning" role="status">
                    {getMinecraftCompatibilityWarning(installed, mcVersion)}
                  </p>
                )}
                <div className="mt-1 text-caption text-text-subtle">
                    Installed: {tracked?.installedVersion || 'Version unknown'}
                    {tracked?.provider === 'modrinth' && (
                      <> · Latest: {tracked.latestVersion || 'Checking…'} · {tracked.updateAvailable ? 'Update available' : tracked.latestVersion ? 'Up to date' : 'Status unknown'}</>
                    )}
                    {tracked?.provider === 'curseforge' && (
                      <> · {tracked.updateCheckError
                        ? 'Update check failed'
                        : tracked.latestVersion
                          ? `Latest: ${tracked.latestVersion} · ${tracked.updateAvailable ? 'Update available' : 'Up to date'}`
                          : 'Checking for updates…'}</>
                    )}
                    {tracked?.name && <div className="text-caption text-text-subtle">{fileName}</div>}
                  </div>
                </div>
                <div className="flex shrink-0 items-center gap-3">
                  {knownSource?.projectId && (
                    <button
                      type="button"
                      className="btn-secondary px-2 py-1 text-caption"
                      disabled={installing !== null || togglingMod !== null || uninstallingMod !== null || !gameDir}
                      onClick={tracked?.updateAvailable ? () => void handleUpdateTrackedMod() : handleChangeVersion}
                    >
                      {tracked?.updateAvailable ? 'Update' : 'Change version'}
                    </button>
                  )}
                  <label className="flex items-center gap-2 text-caption text-text-muted">
                    <input
                      type="checkbox"
                      checked={enabled}
                      disabled={installing !== null || togglingMod !== null || uninstallingMod !== null || !gameDir}
                      onChange={(event) => void handleModEnabledChange(fileName, event.target.checked)}
                      aria-label={`Enable ${fileName}`}
                      className="h-4 w-4 accent-primary"
                    />
                    Enabled
                  </label>
                  <button
                    type="button"
                    className="btn-secondary flex items-center gap-1.5 px-2 py-1 text-caption"
                    disabled={installing !== null || togglingMod !== null || uninstallingMod !== null || !gameDir}
                    onClick={(event) => {
                      uninstallTriggerRef.current = event.currentTarget;
                      setUninstallError(null);
                      setPendingUninstall(fileName);
                    }}
                    aria-label={`Uninstall ${fileName}`}
                  >
                    {uninstallingMod === fileName
                      ? <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      : <Trash2 className="h-3.5 w-3.5" />}
                    {uninstallingMod === fileName ? 'Uninstalling…' : 'Uninstall'}
                  </button>
                </div>
              </li>
            );
          })}</ul>
            : <p className="text-caption text-text-muted">No installed mods match “{installedModsFilter}”.</p>
          : <p className="text-caption text-text-muted">No mod JARs are installed in this game directory.</p>}
      </section>}

      {installTarget && (
        <div
          className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) closeInstallDialog();
          }}
        >
          <section
            ref={installDialogRef}
            role="dialog"
            aria-modal="true"
            aria-labelledby="install-mod-title"
            className="card-elevated flex max-h-[calc(100dvh-2rem)] w-full max-w-3xl flex-col overflow-hidden animate-in"
            onKeyDown={(event) => {
              trapTabFocus(event);
              if (event.key === 'Escape') closeInstallDialog();
            }}
          >
            <header className="flex items-center gap-3 border-b border-border p-5">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded-lg bg-surface-elevated">
                {installTargetIcon
                  ? <img src={installTargetIcon} alt="" className="h-full w-full object-cover" />
                  : <ShieldCheck className="h-6 w-6 text-primary" />}
              </div>
              <div className="min-w-0 flex-1">
                <h2 id="install-mod-title" className="truncate text-title font-semibold">Install {installTargetName}</h2>
                <p className="text-caption text-text-muted">
                  Choose a compatible game version, loader, and mod file.
                </p>
              </div>
              <button
                ref={installCloseButtonRef}
                type="button"
                className="btn-icon"
                aria-label="Close install dialog"
                disabled={isInstallingSelectedVersion}
                onClick={closeInstallDialog}
              >
                <X className="h-4 w-4" />
              </button>
            </header>

            <div className="min-h-0 flex-1 space-y-5 overflow-y-auto p-5">
              <div className="grid gap-4 sm:grid-cols-2">
                <label className="space-y-2">
                  <span className="label">Select game version</span>
                  <select
                    className="input w-full"
                    value={selectedInstallGameVersion}
                    onChange={(event) => {
                      setSelectedInstallGameVersion(event.target.value);
                      setSelectedInstallLoader('');
                      setSelectedInstallVersionId('');
                    }}
                    disabled={isLoadingInstallOptions || installGameVersionOptions.length === 0}
                  >
                    <option value="">Select a supported version</option>
                    {visibleGameVersions.map((version) => (
                      <option key={version} value={version}>{version}</option>
                    ))}
                  </select>
                  <label className="flex items-center gap-2 text-caption text-text-muted">
                    <input
                      type="checkbox"
                      checked={showAllGameVersions}
                      onChange={(event) => setShowAllGameVersions(event.target.checked)}
                      className="h-4 w-4 accent-primary"
                    />
                    Show all versions (snapshots, pre-releases, and betas)
                  </label>
                </label>

                <label className="space-y-2">
                  <span className="label">Loader</span>
                  <select
                    className="input w-full"
                    value={selectedInstallLoader}
                    onChange={(event) => {
                      const loader = event.target.value;
                      setSelectedInstallLoader(loader);
                      const versions = installVersionsByLoader[loader] || [];
                      const latest = versions.find((version) => version.channel === 'Release') || versions[0];
                      setSelectedInstallVersionId(latest?.id || '');
                    }}
                    disabled={isLoadingInstallOptions || !selectedInstallGameVersion}
                  >
                    <option value="">Select a compatible loader</option>
                    {compatibleInstallLoaders.map((loader) => (
                      <option key={loader} value={loader}>{loader[0].toUpperCase() + loader.slice(1)}</option>
                    ))}
                  </select>
                  {isLoadingInstallOptions && (
                    <span className="flex items-center gap-2 text-caption text-text-muted" role="status">
                      <Loader2 className="h-3.5 w-3.5 animate-spin" /> Checking compatible loaders…
                    </span>
                  )}
                </label>
              </div>

              {installDialogError && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-danger/30 bg-danger-muted p-3" role="alert">
                  <p className="min-w-0 flex-1 text-caption text-text">{installDialogError}</p>
                  <button
                    type="button"
                    className="btn-secondary"
                    onClick={() => {
                      if (selectedInstallFile && selectedInstallGameVersion && selectedInstallLoader) {
                        void installSelectedModVersion();
                      } else {
                        setInstallRetryCount((count) => count + 1);
                      }
                    }}
                  >
                    Retry
                  </button>
                </div>
              )}

              {!isLoadingInstallOptions && !installDialogError && installGameVersionOptions.length === 0 && (
                <p className="rounded-lg border border-border bg-surface p-4 text-caption text-text-muted">
                  This project does not list supported Minecraft versions.
                </p>
              )}

              {installGameVersionOptions.length > 0 &&
                !installGameVersionOptions.includes(mcVersion) && (
                  <p className="rounded-lg border border-warning/40 bg-warning/10 p-3 text-caption text-warning" role="status">
                    This mod doesn’t list support for your profile’s Minecraft version ({mcVersion || 'not selected'}).
                  </p>
                )}

              {!isLoadingInstallOptions && installGameVersionOptions.length > 0 &&
                visibleGameVersions.length === 0 && !showAllGameVersions && (
                  <p className="text-caption text-text-muted">
                    This project only lists snapshot or pre-release game versions. Enable “Show all versions” to view them.
                  </p>
                )}

              {!isLoadingInstallOptions && selectedInstallGameVersion &&
                installLoaders.length > 0 && compatibleInstallLoaders.length === 0 && (
                  <p className="rounded-lg border border-border bg-surface p-4 text-caption text-text-muted">
                    No versions available for this game version and any supported loader.
                  </p>
                )}

              {selectedInstallGameVersion && selectedInstallLoader && (
                <>
                  <div className="flex items-center justify-between gap-3">
                    <h3 className="font-medium">Available file versions</h3>
                    {isLoadingInstallOptions && <Loader2 className="h-4 w-4 animate-spin text-primary" aria-label="Loading versions" />}
                  </div>
                  {isLoadingInstallOptions ? (
                    <div className="space-y-2" role="status" aria-label="Loading mod versions">
                      {[0, 1, 2].map((item) => (
                        <div key={item} className="h-16 animate-pulse rounded-lg bg-surface-elevated" />
                      ))}
                    </div>
                  ) : (installVersionsByLoader[selectedInstallLoader] || []).length === 0 ? (
                    <p className="rounded-lg border border-border bg-surface p-4 text-caption text-text-muted">
                      No versions available for this game version and loader.
                    </p>
                  ) : (
                    <div className="max-h-64 space-y-2 overflow-y-auto pr-1" role="radiogroup" aria-label="Mod file version">
                      {(installVersionsByLoader[selectedInstallLoader] || []).map((version) => {
                        const isLatest = version.id === (
                          (installVersionsByLoader[selectedInstallLoader] || []).find((item) => item.channel === 'Release')?.id
                          || (installVersionsByLoader[selectedInstallLoader] || [])[0]?.id
                        );
                        const isSelected = selectedInstallVersionId === version.id;
                        return (
                          <button
                            key={version.id}
                            type="button"
                            role="radio"
                            aria-checked={isSelected}
                            onClick={() => setSelectedInstallVersionId(version.id)}
                            className={`w-full rounded-lg border p-3 text-left transition-colors ${
                              isSelected ? 'border-primary bg-primary/10' : 'border-border bg-surface hover:bg-surface-elevated'
                            }`}
                          >
                            <span className="flex flex-wrap items-center gap-2">
                              <span className="font-medium">{version.versionNumber}</span>
                              <span className="badge">{version.channel}</span>
                              {isLatest && <span className="badge-primary">Latest</span>}
                              <span className="ml-auto text-caption text-text-muted">{new Date(version.publishedAt).toLocaleDateString()}</span>
                            </span>
                            <span className="mt-1 flex flex-wrap gap-x-4 text-caption text-text-subtle">
                              <span>{version.downloads.toLocaleString()} downloads</span>
                              <span>{formatFileSize(version.fileSize)}</span>
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </>
              )}

              {requiredDependencies.length > 0 && (
                <label className="flex items-start gap-2 rounded-lg border border-border bg-surface p-3 text-caption text-text-muted">
                  <input
                    type="checkbox"
                    checked={includeRequiredDependencies}
                    onChange={(event) => setIncludeRequiredDependencies(event.target.checked)}
                    className="mt-0.5 h-4 w-4 accent-primary"
                  />
                  <span>
                        Also install {requiredDependencies.length} required dependency/dependencies:
                        {' '}{requiredDependencies.join(', ')}
                  </span>
                </label>
              )}

              {selectedInstallFile && installTarget?.existing && (
                <p className="rounded-lg border border-warning/40 bg-warning/10 p-3 text-caption text-warning">
                  Currently installed: {installTarget.existing.installedVersion}. Installing this file will replace that tracked copy.
                </p>
              )}

              {selectedInstallFile && !selectedInstallFile.downloadUrl && installTargetResult?.provider === 'curseforge' && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-warning/40 bg-warning/10 p-3">
                  <p className="text-caption text-warning">CurseForge restricts direct downloads for this file.</p>
                  <button
                    type="button"
                    className="btn-secondary"
                    onClick={() => {
                      const slug = installTargetResult.project.slug;
                      if (slug) void openExternal(`https://www.curseforge.com/minecraft/mc-mods/${encodeURIComponent(slug)}`);
                    }}
                  >
                    <ExternalLink className="mr-2 h-4 w-4" /> Open on CurseForge
                  </button>
                </div>
              )}

              {selectedInstallGameVersion && selectedInstallLoader &&
                (selectedInstallGameVersion !== mcVersion || selectedInstallLoader !== activeLoader) && (
                  <p className="rounded-lg border border-warning/40 bg-warning/10 p-3 text-caption text-warning" role="alert">
                    This version does not match the active profile ({mcVersion} · {activeLoader}). You’ll be asked to confirm before installation.
                  </p>
                )}
            </div>

            <footer className="flex justify-end gap-2 border-t border-border p-4">
              <button type="button" className="btn-secondary" disabled={isInstallingSelectedVersion} onClick={closeInstallDialog}>
                Cancel
              </button>
              <button
                type="button"
                className="btn-primary"
                disabled={
                  isLoadingInstallOptions ||
                  isInstallingSelectedVersion ||
                  !selectedInstallGameVersion ||
                  !selectedInstallLoader ||
                  !selectedInstallFile?.downloadUrl
                }
                onClick={() => void installSelectedModVersion()}
              >
                {isInstallingSelectedVersion
                  ? <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                  : <Download className="mr-2 h-4 w-4" />}
                {isInstallingSelectedVersion
                  ? installTarget.existing ? 'Replacing…' : 'Installing…'
                  : installTarget.existing ? 'Replace' : 'Install'}
              </button>
            </footer>
          </section>
        </div>
      )}

      {pendingUninstall && (
        <div
          className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !uninstallingMod) setPendingUninstall(null);
          }}
        >
          <section
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="uninstall-mod-title"
            aria-describedby="uninstall-mod-description"
            className="card-elevated w-full max-w-md overflow-hidden animate-in"
            onKeyDown={(event) => {
              trapTabFocus(event);
              if (event.key === 'Escape' && !uninstallingMod) setPendingUninstall(null);
            }}
          >
            <div className="flex items-start gap-4 p-5">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-danger/10 text-danger">
                <Trash2 className="h-5 w-5" />
              </div>
              <div className="min-w-0 flex-1">
                <h2 id="uninstall-mod-title" className="text-title font-semibold">Uninstall mod?</h2>
                <p className="mt-1 break-all text-caption text-text-muted">{pendingUninstall}</p>
              </div>
              <button
                ref={uninstallCloseButtonRef}
                type="button"
                className="btn-icon"
                aria-label="Close uninstall dialog"
                disabled={!!uninstallingMod}
                onClick={() => setPendingUninstall(null)}
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="space-y-3 p-5">
              <p id="uninstall-mod-description" className="text-small text-text-muted">
                This permanently removes the mod JAR from this instance’s {installedMods.find((mod) => mod.fileName === pendingUninstall)?.enabled ? 'mods' : 'disabled_mods'} folder. It won’t affect your other files.
              </p>
              {uninstallError && (
                <p role="alert" className="flex items-start gap-2 rounded-lg border border-danger/30 bg-danger/10 p-3 text-caption text-danger">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{uninstallError}</span>
                </p>
              )}
              {uninstallingMod && (
                <p role="status" className="flex items-center gap-2 text-caption text-text-muted">
                  <Loader2 className="h-4 w-4 animate-spin text-primary" />
                  Removing mod…
                </p>
              )}
            </div>
            <div className="flex justify-end gap-2 p-4">
              <button
                type="button"
                className="btn-secondary"
                disabled={!!uninstallingMod}
                onClick={() => setPendingUninstall(null)}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn-secondary flex items-center gap-2 border-danger/40 text-danger hover:bg-danger/10"
                disabled={!!uninstallingMod}
                onClick={() => void handleUninstallMod()}
              >
                {uninstallingMod
                  ? <Loader2 className="h-4 w-4 animate-spin" />
                  : <Trash2 className="h-4 w-4" />}
                {uninstallingMod ? 'Uninstalling…' : 'Uninstall mod'}
              </button>
            </div>
          </section>
        </div>
      )}

      {uninstallToast && (
        <div
          role={uninstallToast.kind === 'error' ? 'alert' : 'status'}
          className={`fixed bottom-6 right-6 z-[var(--z-toast)] flex max-w-md items-start gap-3 rounded-xl border bg-surface p-4 shadow-elevated animate-in ${
            uninstallToast.kind === 'error' ? 'border-danger/40' : 'border-border'
          }`}
        >
          {uninstallToast.kind === 'error'
            ? <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-danger" />
            : <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-primary" />}
          <p className="flex-1 text-small text-text">{uninstallToast.message}</p>
          <button type="button" className="btn-icon -mr-2 -mt-2" aria-label="Dismiss notification" onClick={() => setUninstallToast(null)}>
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {curatedModReview && (
        <div
          className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setCuratedModReview(null);
          }}
        >
          <section
            ref={modalFocusRef}
            tabIndex={-1}
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="performance-review-title"
            aria-describedby="performance-review-description"
            className="card-elevated flex max-h-[90vh] w-full max-w-2xl flex-col overflow-hidden animate-in"
            onKeyDown={(event) => {
              trapTabFocus(event);
              if (event.key === 'Escape') setCuratedModReview(null);
            }}
          >
            <header className="flex items-start gap-4 border-b border-border p-5">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
                <ShieldCheck className="h-5 w-5" aria-hidden="true" />
              </div>
              <div className="min-w-0 flex-1">
                <h2 id="performance-review-title" className="text-title font-semibold">Review performance mods</h2>
                <p id="performance-review-description" className="mt-1 text-caption text-text-muted">
                  {curatedModReview.mods.length} compatible Modrinth mod(s) for Minecraft {curatedModReview.minecraftVersion} are ready for review.
                </p>
              </div>
              <button type="button" className="btn-icon" aria-label="Close review" onClick={() => setCuratedModReview(null)}>
                <X className="h-4 w-4" />
              </button>
            </header>
            <div className="min-h-0 flex-1 space-y-4 overflow-y-auto p-5">
              <ul className="space-y-2">
                {curatedModReview.mods.map((mod) => (
                  <li key={mod.target.provider === 'modrinth' ? mod.target.project.project_id : mod.target.project.id} className="rounded-lg border border-border bg-surface p-3">
                    <h3 className="font-medium">
                      {mod.target.provider === 'modrinth' ? mod.target.project.title : mod.target.project.name}
                    </h3>
                    <p className="mt-1 text-caption text-text-muted">
                      {mod.versionNumber} · {mod.licenseName} ({mod.licenseId})
                    </p>
                    <p className="mt-1 text-caption text-text-subtle">{mod.purpose}</p>
                  </li>
                ))}
              </ul>
              <p className="rounded-lg border border-warning/40 bg-warning/10 p-3 text-caption text-warning">
                Review each project’s license terms before installing. Custom licenses may have additional restrictions.
              </p>
              <p className="text-caption text-text-muted">
                Continuing opens the normal file-selection dialog for each mod; downloads start only after you confirm that mod’s installation.
              </p>
              {curatedModReview.skipped.length > 0 && (
                <div className="rounded-lg border border-border bg-surface p-3">
                  <h3 className="font-medium">Skipped projects</h3>
                  <ul className="mt-2 list-disc space-y-1 pl-5 text-caption text-text-muted">
                    {curatedModReview.skipped.map((mod) => (
                      <li key={mod.projectId} className="break-words">{mod.projectId}: {mod.reason}</li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
            <footer className="flex justify-end gap-2 border-t border-border p-4">
              <button type="button" className="btn-secondary" onClick={() => setCuratedModReview(null)}>
                Cancel
              </button>
              <button type="button" className="btn-primary" onClick={confirmCuratedModReview}>
                <Download className="mr-2 h-4 w-4" />
                Continue to install
              </button>
            </footer>
          </section>
        </div>
      )}

      {installConfirmation && (
        <div
          className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setInstallConfirmation(null);
          }}
        >
          <section
            ref={modalFocusRef}
            tabIndex={-1}
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="mod-install-confirmation-title"
            aria-describedby="mod-install-confirmation-description"
            className="card-elevated w-full max-w-lg overflow-hidden animate-in"
            onKeyDown={(event) => {
              trapTabFocus(event);
              if (event.key === 'Escape') setInstallConfirmation(null);
            }}
          >
            <header className="flex items-start gap-4 border-b border-border p-5">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
                <ShieldCheck className="h-5 w-5" aria-hidden="true" />
              </div>
              <div className="min-w-0 flex-1">
                <h2 id="mod-install-confirmation-title" className="text-title font-semibold">{installConfirmation.title}</h2>
                <p id="mod-install-confirmation-description" className="mt-1 break-words text-small">{installConfirmation.message}</p>
              </div>
              <button type="button" className="btn-icon" aria-label="Cancel mod installation" onClick={() => setInstallConfirmation(null)}>
                <X className="h-4 w-4" />
              </button>
            </header>
            <ul className="list-disc space-y-2 p-5 pl-10 text-caption text-text-muted">
              {installConfirmation.details.map((detail, index) => <li key={index}>{detail}</li>)}
            </ul>
            <footer className="flex justify-end gap-2 border-t border-border p-4">
              <button type="button" className="btn-secondary" onClick={() => setInstallConfirmation(null)}>
                Cancel
              </button>
              <button
                type="button"
                className="btn-primary"
                onClick={installConfirmation.onConfirm}
              >
                <Download className="mr-2 h-4 w-4" />
                {installConfirmation.confirmLabel}
              </button>
            </footer>
          </section>
        </div>
      )}

      {modNotice && (
        <div
          className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setModNotice(null);
          }}
        >
          <section
            ref={modalFocusRef}
            tabIndex={-1}
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="mod-notice-title"
            aria-describedby="mod-notice-message"
            className="card-elevated w-full max-w-md overflow-hidden animate-in"
            onKeyDown={(event) => {
              trapTabFocus(event);
              if (event.key === 'Escape') setModNotice(null);
            }}
          >
            <header className="flex items-start gap-4 p-5">
              <div className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl ${
                modNotice.kind === 'success'
                  ? 'bg-primary/10 text-primary'
                  : modNotice.kind === 'error' ? 'bg-danger/10 text-danger' : 'bg-warning/10 text-warning'
              }`}>
                {modNotice.kind === 'success'
                  ? <CheckCircle2 className="h-5 w-5" aria-hidden="true" />
                  : <AlertCircle className="h-5 w-5" aria-hidden="true" />}
              </div>
              <div className="min-w-0 flex-1">
                <h2 id="mod-notice-title" className="text-title font-semibold">{modNotice.title}</h2>
                <p id="mod-notice-message" className="mt-1 break-words text-small text-text-muted">{modNotice.message}</p>
              </div>
              <button type="button" className="btn-icon" aria-label="Close message" onClick={() => setModNotice(null)}>
                <X className="h-4 w-4" />
              </button>
            </header>
            <footer className="flex justify-end border-t border-border p-4">
              <button type="button" className="btn-primary" onClick={() => setModNotice(null)}>Close</button>
            </footer>
          </section>
        </div>
      )}
    </div>
  );
}

export function ModsScreen({ embedded = false }: { embedded?: boolean }) {
  return <ModsManager view="installed" embedded={embedded} />;
}

export function FindModsScreen() {
  return <ModsManager view="find" />;
}
