import { invokeNative, requireTauriRuntime } from './lib/tauri';
import { isTauri } from '@tauri-apps/api/core';
import { open, save, message } from '@tauri-apps/plugin-dialog';
import { readTextFile, writeTextFile, BaseDirectory } from '@tauri-apps/plugin-fs';
import { open as shellOpen } from '@tauri-apps/plugin-shell';
import type {
  Account,
  DownloadItem,
  GameVersion,
  IntegrityReport,
} from './types/index';
import type { HtrThemeConfig } from './lib/themes';

export interface AccessResponse {
  status: string;
  authorized: boolean;
}

export async function getMachineId(): Promise<string> {
  return invokeNative('get_machine_id');
}

export async function requestAccess(name: string): Promise<AccessResponse> {
  return invokeNative('request_access', { name });
}

export async function checkAccess(): Promise<AccessResponse> {
  return invokeNative('check_access');
}

export async function fetchVersionManifest(): Promise<{ latest: { release: string; snapshot: string }; versions: GameVersion[] }> {
  return invokeNative('fetch_version_manifest');
}

export async function authenticateMicrosoft(): Promise<Account> {
  // [ADDED] Native OAuth needs the app's registered public client ID; never ship a client secret.
  return invokeNative('authenticate_microsoft');
}

export async function authenticateMojang(username: string, password: string): Promise<Account> {
  return invokeNative('authenticate_mojang', { username, password });
}

export async function authenticateOffline(username: string): Promise<Account> {
  return invokeNative('authenticate_offline', { username });
}

export async function refreshAccount(account: Account): Promise<Account> {
  return invokeNative('refresh_account', { account });
}

export async function uploadMinecraftSkin(
  accessToken: string,
  filePath: string,
  variant: 'classic' | 'slim',
): Promise<void> {
  return invokeNative('upload_minecraft_skin', { accessToken, filePath, variant });
}

export async function saveAccountSkin(accountId: string, filePath: string): Promise<string> {
  return invokeNative('save_account_skin', { accountId, filePath });
}

export async function deleteAccountSkin(accountId: string): Promise<void> {
  return invokeNative('delete_account_skin', { accountId });
}

export async function resetMinecraftSkin(accessToken: string): Promise<void> {
  return invokeNative('reset_minecraft_skin', { accessToken });
}

export async function regenerateLauncherThemePack(
  gameDir: string,
  versionId: string,
  theme: HtrThemeConfig,
  enabled: boolean,
): Promise<void> {
  return invokeNative('regenerate_launcher_theme_pack', {
    gameDir,
    versionId,
    theme,
    enabled,
  });
}

export async function launchGame(options: {
  launchId: string;
  account: Account;
  versionId: string;
  gameDir: string;
  profileName: string;
  javaPath: string;
  jvmArgs: string[];
  memory: { min: number; max: number };
  resolution?: { width: number; height: number };
  resourcePacks: string[];
  htrTheme: HtrThemeConfig;
  applyLauncherTheme: boolean;
  offlineSkinVariant?: 'classic' | 'slim';
  modMenu?: boolean;
}): Promise<{ success: boolean; pid?: number; error?: string }> {
  return invokeNative('launch_game', options);
}

export async function isMinecraftRunning(): Promise<boolean> {
  return invokeNative('is_game_running');
}

export async function stopMinecraftGame(): Promise<void> {
  return invokeNative('stop_game');
}

export async function setDiscordPresenceEnabled(enabled: boolean): Promise<void> {
  return invokeNative('set_discord_presence_enabled', { enabled });
}

export async function listDownloads(): Promise<DownloadItem[]> {
  return invokeNative('list_downloads');
}

export async function clearFinishedDownloads(): Promise<void> {
  return invokeNative('clear_finished_downloads');
}

export async function pauseDownload(id: string): Promise<void> {
  return invokeNative('pause_download', { id });
}

export async function resumeDownload(id: string): Promise<void> {
  return invokeNative('resume_download', { id });
}

export async function cancelDownload(id: string): Promise<void> {
  return invokeNative('cancel_download', { id });
}

export async function retryDownload(id: string): Promise<void> {
  return invokeNative('retry_download', { id });
}

export async function cancelGameLaunch(): Promise<void> {
  return invokeNative('cancel_launch');
}

export async function quarantineIncompatibleBundledMods(
  gameDir: string,
  minecraftVersion: string,
): Promise<string[]> {
  return invokeNative('quarantine_incompatible_bundled_mods', {
    gameDir,
    minecraftVersion,
  });
}

export async function finishLaunch(launchId: string): Promise<void> {
  return invokeNative('finish_launch', { launchId });
}

export async function writeLauncherLaunchLog(
  launchId: string,
  stage: string,
  outcome: string,
): Promise<void> {
  return invokeNative('write_launcher_launch_log', { launchId, stage, outcome });
}

export async function openVersionsFolder(gameDir: string): Promise<void> {
  return invokeNative('open_versions_folder', { gameDir });
}

export async function openGameFolder(gameDir: string): Promise<void> {
  return invokeNative('open_game_folder', { gameDir });
}

export async function openLatestLog(gameDir: string): Promise<void> {
  return invokeNative('open_latest_log', { gameDir });
}

export async function getLatestCrashReport(gameDir: string): Promise<string | null> {
  return invokeNative('get_latest_crash_report', { gameDir });
}

export async function listLocalVersions(gameDir: string): Promise<string[]> {
  return invokeNative('list_local_versions', { gameDir });
}

export async function verifyMinecraftFiles(versionId: string, gameDir: string): Promise<IntegrityReport> {
  return invokeNative('verify_minecraft_files', { versionId, gameDir });
}

export async function repairMinecraftFiles(versionId: string, gameDir: string): Promise<void> {
  return invokeNative('repair_minecraft_files', { versionId, gameDir });
}


// [ADDED] Prepare Mojang metadata, client, libraries, natives, and assets before selecting a version.
export async function prepareMinecraftVersion(versionId: string, gameDir: string): Promise<boolean> {
  return invokeNative('prepare_minecraft_version', { versionId, gameDir });
}

export async function detectJava(): Promise<string[]> {
  return invokeNative('detect_java');
}

export async function detectJava21(): Promise<string[]> {
  return invokeNative('detect_java21');
}

export async function ensureJava21(preferredJava?: string): Promise<string> {
  return invokeNative('ensure_java21', { preferredJava: preferredJava || null });
}

export async function getMinecraftReleaseArt(): Promise<string> {
  return invokeNative('get_minecraft_release_art');
}

export interface SystemInfo {
  totalMemoryMb: number;
  logicalCores: number;
  recommendedMemoryMb: number;
}

export async function getSystemInfo(): Promise<SystemInfo> {
  return invokeNative('get_system_info');
}

export async function validateTexturePack(path: string): Promise<{ isValid: boolean; packFormat: number; name: string; description: string; icon?: string }> {
  return invokeNative('validate_texture_pack', { path });
}

export async function copyTexturePackToGameDir(sourcePath: string, gameDir: string): Promise<string> {
  return invokeNative('copy_texture_pack', { sourcePath, gameDir });
}

export interface MinecraftMapInfo {
  name: string;
}

export async function listMaps(gameDir: string): Promise<MinecraftMapInfo[]> {
  return invokeNative('list_maps', { gameDir });
}

export async function copyMapFolder(sourcePath: string, gameDir: string): Promise<string> {
  return invokeNative('copy_map_folder', { sourcePath, gameDir });
}

export async function openMapsFolder(gameDir: string): Promise<void> {
  return invokeNative('open_maps_folder', { gameDir });
}

// [ADDED] Resource-pack state is managed by Rust so options.txt updates are atomic.
export interface InstalledResourcePack {
  name: string;
  enabled: boolean;
}

export async function listResourcePacks(gameDir: string): Promise<InstalledResourcePack[]> {
  return invokeNative('list_resource_packs', { gameDir });
}

export async function setResourcePackEnabled(gameDir: string, filename: string, enabled: boolean): Promise<void> {
  return invokeNative('set_resource_pack_enabled', { gameDir, filename, enabled });
}

export async function downloadTexturePackFromUrl(gameDir: string, url: string): Promise<string> {
  return invokeNative('download_texture_pack_from_url', { gameDir, url });
}

// [ADDED] Modrinth downloads and Fabric installation stay in the native layer.
export async function installModFromUrl(
  gameDir: string,
  url: string,
  filename: string,
  expectedSha1?: string,
  expectedSha512?: string,
): Promise<string> {
  return invokeNative('install_mod_from_url', {
    gameDir,
    url,
    filename,
    expectedSha1: expectedSha1 ?? null,
    expectedSha512: expectedSha512 ?? null,
  });
}

export async function installLocalMods(gameDir: string, sourcePaths: string[]): Promise<string[]> {
  return invokeNative('install_local_mods', { gameDir, sourcePaths });
}

export interface PerformancePackResult {
  key: string;
  name: string;
  status: 'installed' | 'cached' | 'disabled' | 'skipped' | 'failed';
  version?: string;
  fileName?: string;
  message?: string;
}

export async function listBundledDuplicateFiles(gameDir: string): Promise<string[]> {
  return invokeNative('list_bundled_duplicate_files', { gameDir });
}

export async function removeBundledDuplicateFiles(gameDir: string): Promise<string[]> {
  return invokeNative('remove_bundled_duplicate_files', { gameDir });
}

export async function installPerformancePack(
  gameDir: string,
  minecraftVersion: string,
  fabricLoaderVersion: string,
  selections: Array<{ key: string; enabled: boolean }>,
  launchId?: string,
): Promise<PerformancePackResult[]> {
  return invokeNative('install_performance_pack', {
    launchId: launchId || null,
    gameDir,
    minecraftVersion,
    fabricLoaderVersion,
    selections,
  });
}

export interface InstalledMod {
  fileName: string;
  enabled: boolean;
  sha1?: string;
  modName?: string;
  description?: string;
  iconBase64?: string;
  minecraftDependency?: string;
  minecraftBreaks?: string;
}

// [FIX] List enabled and disabled JARs from their native instance directories.
export async function listInstalledMods(gameDir: string): Promise<InstalledMod[]> {
  return invokeNative('list_installed_mods', { gameDir });
}

export async function openModsFolder(gameDir: string): Promise<void> {
  return invokeNative('open_mods_folder', { gameDir });
}

export async function setModEnabled(gameDir: string, filename: string, enabled: boolean): Promise<void> {
  return invokeNative('set_mod_enabled', { gameDir, filename, enabled });
}

export async function uninstallMod(gameDir: string, filename: string): Promise<void> {
  return invokeNative('uninstall_mod', { gameDir, filename });
}

export async function installFabricLoader(gameDir: string, mcVersion: string, loaderVersion: string): Promise<string> {
  return invokeNative('install_fabric_loader', { gameDir, mcVersion, loaderVersion });
}

export async function installHtrClient(gameDir: string, versionId: string): Promise<void> {
  return invokeNative('install_htr_client', { gameDir, versionId });
}

export interface CurseForgeMod {
  id: number;
  name: string;
  summary: string;
  slug?: string;
  iconUrl?: string;
  downloadCount: number;
  downloadUrl?: string;
  fileName?: string;
}

export interface CurseForgeSearchPage {
  results: CurseForgeMod[];
  totalCount: number;
  index: number;
  pageSize: number;
}

export interface CurseForgeModDetails {
  name: string;
  gameVersions: string[];
  loaders: string[];
}

export interface CurseForgeDependency {
  modId: number;
  relationType: number;
}

export interface CurseForgeFile {
  id: number;
  displayName: string;
  fileName: string;
  releaseType: number;
  fileDate: string;
  downloadCount: number;
  fileLength: number;
  downloadUrl?: string;
  sha1?: string;
  gameVersions: string[];
  dependencies: CurseForgeDependency[];
}

export async function searchCurseForge(
  query: string,
  mcVersion: string,
  modLoader: string,
  sortByDownloads = false,
  index = 0,
): Promise<CurseForgeSearchPage> {
  return invokeNative('search_curseforge', { query, mcVersion, modLoader, sortByDownloads, index });
}

export async function getCurseForgeModDetails(modId: number): Promise<CurseForgeModDetails> {
  return invokeNative('curseforge_get_mod_details', { modId });
}

export async function getCurseForgeModFiles(
  modId: number,
  mcVersion: string,
  modLoader: string,
): Promise<CurseForgeFile[]> {
  return invokeNative('curseforge_get_mod_files', { modId, mcVersion, modLoader });
}

export async function getMinecraftDirectory(): Promise<string> {
  return invokeNative('get_minecraft_directory');
}

export async function selectFile(options: { title: string; filters: Array<{ name: string; extensions: string[] }>; directory?: boolean }): Promise<string | null> {
  requireTauriRuntime();
  return open(options);
}

export async function selectDirectory(title: string): Promise<string | null> {
  requireTauriRuntime();
  return open({ title, directory: true });
}

export async function saveFile(options: { title: string; filters: Array<{ name: string; extensions: string[] }>; defaultPath?: string }): Promise<string | null> {
  requireTauriRuntime();
  return save(options);
}

export async function showMessage(options: { title: string; message: string; kind?: 'info' | 'warning' | 'error' }): Promise<void> {
  if (!isTauri()) {
    window.alert(`${options.title}\n\n${options.message}`);
    return;
  }
  await message(options.message, { title: options.title, kind: options.kind || 'info' });
}

// [FIXED] Absolute user-selected paths are not incorrectly resolved relative to AppConfig.
export async function readFileText(path: string, baseDir?: BaseDirectory): Promise<string> {
  requireTauriRuntime();
  return readTextFile(path, baseDir ? { baseDir } : undefined);
}

export async function writeFileText(path: string, content: string, baseDir?: BaseDirectory): Promise<void> {
  requireTauriRuntime();
  return writeTextFile(path, content, baseDir ? { baseDir } : undefined);
}

export async function openExternal(url: string): Promise<void> {
  if (!isTauri()) {
    window.open(url, '_blank', 'noopener,noreferrer');
    return;
  }
  return shellOpen(url);
}

// [FIXED] Use the platform shell for both external URLs and user-selected directories.
export async function openLocalPath(path: string): Promise<void> {
  requireTauriRuntime();
  return shellOpen(path);
}

export async function exportDiagnostics(data: string): Promise<string | null> {
  const path = await save({
    title: 'Save Diagnostics',
    filters: [{ name: 'JSON', extensions: ['json'] }],
    defaultPath: 'htr-launcher-diagnostics.json',
  });
  if (path) await writeFileText(path, data);
  return path;
}