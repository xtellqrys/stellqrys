import type { ThemeBackground, ThemeId } from '../lib/themes';

export interface Account {
  id: string;
  type: 'microsoft' | 'mojang' | 'offline';
  username: string;
  localSkin?: {
    path: string;
    fileName: string;
    variant: 'classic' | 'slim';
  };
  skinVariant?: 'classic' | 'slim';
  uuid?: string;
  accessToken?: string;
  refreshToken?: string;
  expiresAt?: number;
  profile?: {
    name: string;
    skins: Array<{ url: string; variant: 'classic' | 'slim' }>;
    capes: Array<{ url: string; alias: string }>;
  };
  isActive: boolean;
}

export interface GameVersion {
  id: string;
  type: 'release' | 'snapshot' | 'old_beta' | 'old_alpha';
  releaseTime: string;
  time: string;
  url: string;
  assets?: string;
  assetIndex?: {
    id: string;
    url: string;
  };
  downloads?: {
    client?: { url: string; sha1: string; size: number };
    server?: { url: string; sha1: string; size: number };
  };
  libraries?: Array<{
    name: string;
    downloads: { artifact: { url: string; path: string; sha1: string; size: number } };
    rules?: Array<{ action: 'allow' | 'disallow'; os?: { name: string } }>;
  }>;
  mainClass?: string;
  arguments?: {
    game: Array<string | { rules: Array<{ action: 'allow' | 'disallow'; os?: { name: string } }>; value: string[] }>;
    jvm: Array<string | { rules: Array<{ action: 'allow' | 'disallow'; os?: { name: string } }>; value: string[] }>;
  };
}

export interface VersionManifest {
  latest: {
    release: string;
    snapshot: string;
  };
  versions: Array<{
    id: string;
    type: string;
    url: string;
    time: string;
    releaseTime: string;
  }>;
}

export interface GameProfile {
  id: string;
  name: string;
  versionId: string;
  // [ADDED] Optional to keep existing persisted profiles backward-compatible.
  accountId?: string | null;
  gameDir: string;
  javaArgs: string;
  memory: {
    min: number;
    max: number;
  };
  resolution?: {
    width: number;
    height: number;
  };
  playtimeSeconds?: number;
  sessionCount?: number;
  lastPlayedAt?: number;
  playHistory?: Array<{
    date: string;
    seconds: number;
    sessions: number;
    hourlySessions?: number[];
  }>;
  resourcePacks: string[];
  performancePack?: {
    enabled: boolean;
    mods: Record<PerformancePackModKey, boolean>;
    preset?: PerformancePackPreset | 'custom';
    promptDismissed?: boolean;
    needsPrompt?: boolean;
  };
  modMenu?: boolean;
  isDefault: boolean;
  createdAt: number;
  updatedAt: number;
}

export const PERFORMANCE_PACK_MOD_KEYS = [
  'sodium',
  'iris',
  'entity-culling',
  'ferrite-core',
  'lithium',
  'immediately-fast',
  'cloth-config',
  'sodium-extra',
  'reeses-sodium-options',
  'more-culling',
  'ebe-reloaded',
  'particle-core',
  'dynamic-fps',
  'exordium',
  'badoptimizations',
  'language-reload',
  'fastquit',
  'fast-ip-ping',
  'krypton',
  'cull-leaves',
] as const;

export type PerformancePackModKey = typeof PERFORMANCE_PACK_MOD_KEYS[number];
export type PerformancePackPreset = 'recommended' | 'max-fps' | 'low-ram' | 'minimal' | 'custom';

export interface TexturePack {
  id: string;
  name: string;
  description: string;
  path: string;
  isZip: boolean;
  packFormat: number;
  isValid: boolean;
  isEnabled: boolean;
  icon?: string;
}

export interface MediaBridgeConfig {
  port: number;
  token: string;
}

export interface MediaSource {
  id: string;
  name: string;
}

export interface SystemMediaState {
  supported: boolean;
  active: boolean;
  title: string;
  artist: string;
  album: string;
  sourceId: string;
  sourceName: string;
  sources: MediaSource[];
  durationMs: number;
  positionMs: number;
  isPlaying: boolean;
  canPlayPause: boolean;
  canSkipNext: boolean;
  canSkipPrevious: boolean;
  canSeek: boolean;
  artworkKey: string;
  artworkBase64: string | null;
}

export interface AppSettings {
  theme: ThemeId;
  reduceMotion: boolean;
  glassIntensity: 'low' | 'medium' | 'high';
  solidMode: boolean;
  uiScale: number;
  density: 'comfortable' | 'compact';
  animatedBackground: boolean;
  backgroundIntensity: number;
  backgroundSpeed: number;
  lowPowerMode: boolean;
  showStartupAnimation: boolean;
  discordRichPresenceEnabled: boolean;
  newsFeedUrl?: string;
  background: ThemeBackground;
  game: {
    javaPath: string;
    automaticMemory: boolean;
    defaultMemory: { min: number; max: number };
    customJvmArgs: string;
    gameDirectory: string;
    performanceProfile: 'balanced' | 'max-fps' | 'low-end';
    applyLauncherTheme: boolean;
  };
  window: {
    width: number;
    height: number;
    isMaximized: boolean;
    afterLaunch: 'stay' | 'minimize' | 'tray' | 'close';
    reopenOnGameExit: boolean;
  };
}

export interface DownloadItem {
  id: string;
  name: string;
  url: string;
  status: 'queued' | 'downloading' | 'paused' | 'completed' | 'failed' | 'cancelled';
  downloadedBytes: number;
  totalBytes: number | null;
  bytesPerSecond: number;
  error: string | null;
}

export interface IntegrityReport {
  versionId: string;
  checkedFiles: number;
  corruptFiles: string[];
}

export interface IntegrityProgress {
  versionId: string;
  completedFiles: number;
  totalFiles: number;
}

export interface LaunchLogEntry {
  id: string;
  timestamp: number;
  level: 'info' | 'warn' | 'error' | 'debug';
  message: string;
  context?: Record<string, unknown>;
}

export interface LaunchOptions {
  account: Account;
  version: GameVersion;
  profile: GameProfile;
  texturePack?: TexturePack;
  javaPath?: string;
  jvmArgs?: string[];
  gameDir?: string;
}

export interface DiagnosticData {
  logs: LaunchLogEntry[];
  config: AppSettings;
  version: string;
  platform: string;
  timestamp: number;
  accounts: Omit<Account, 'accessToken' | 'refreshToken'>[];
  profiles: GameProfile[];
  texturePacks: TexturePack[];
}

// [ADDED] Mods is a first-class navigation destination.
export type TabId = 'play' | 'profiles' | 'accounts' | 'find-mods' | 'stats' | 'skins' | 'news' | 'settings' | 'about';

export interface OnboardingState {
  step: 'welcome' | 'account' | 'version' | 'texturePack' | 'theme' | 'finish' | 'complete';
  completedSteps: string[];
}
