import { create } from 'zustand';
import { persist, createJSONStorage } from 'zustand/middleware';
import type { AppSettings, TabId, OnboardingState, LaunchLogEntry, Account, GameVersion, GameProfile, TexturePack, MusicTrack } from '../types/index';
import { invokeNative } from '../lib/tauri';
import { normalizeTheme } from '../lib/themes';
import { markStartupTask } from '../lib/startupReadiness';

interface AppState {
  activeTab: TabId;
  activePopoverId: string | null;
  setActivePopover: (id: string | null) => void;
  pendingSettingsSection: string | null;
  setPendingSettingsSection: (section: string | null) => void;
  navigationHistory: TabId[];
  navigationIndex: number;
  setActiveTab: (tab: TabId) => void;
  goBack: () => void;
  goForward: () => void;
  addAccountDialogRequested: boolean;
  requestAddAccountDialog: () => void;
  clearAddAccountDialogRequest: () => void;
  isSidebarCollapsed: boolean;
  toggleSidebar: () => void;
  settings: AppSettings;
  updateSettings: (settings: Partial<AppSettings>) => void;
  logs: LaunchLogEntry[];
  addLog: (entry: Omit<LaunchLogEntry, 'id' | 'timestamp'>) => void;
  clearLogs: () => void;
  isLaunchLogExpanded: boolean;
  setLaunchLogExpanded: (expanded: boolean) => void;
  onboarding: OnboardingState;
  setOnboardingStep: (step: OnboardingState['step']) => void;
  completeOnboarding: () => void;
  isLaunching: boolean;
  setIsLaunching: (launching: boolean) => void;
  isGameRunning: boolean;
  setIsGameRunning: (running: boolean) => void;
  launchCancelRequested: boolean;
  requestLaunchCancel: () => void;
  clearLaunchCancelRequest: () => void;
  launchProgress: { stage: string; progress: number } | null;
  setLaunchProgress: (progress: { stage: string; progress: number } | null) => void;
  trayPlayRequested: boolean;
  requestTrayPlay: () => void;
  clearTrayPlayRequest: () => void;
}

const defaultSettings: AppSettings = {
  theme: 'midnight',
  reduceMotion: false,
  glassIntensity: 'medium',
  solidMode: false,
  uiScale: 100,
  density: 'comfortable',
  animatedBackground: true,
  backgroundIntensity: 36,
  backgroundSpeed: 45,
  lowPowerMode: false,
  showStartupAnimation: true,
  discordRichPresenceEnabled: true,
  newsFeedUrl: '',
  background: { type: 'theme', value: 'midnight' },
  music: {
    enabled: true,
    showPlayer: true,
    volume: 0.5,
    trackId: 'default',
    autoPauseOnLaunch: true,
    autoPauseOnHidden: true,
  },
  game: {
    javaPath: '',
    automaticMemory: true,
    defaultMemory: { min: 512, max: 2048 },
    customJvmArgs: '',
    gameDirectory: '',
    performanceProfile: 'balanced',
    applyLauncherTheme: true,
  },
  window: {
    width: 1280,
    height: 800,
    isMaximized: false,
    afterLaunch: 'stay',
    reopenOnGameExit: false,
  },
};

const defaultOnboarding: OnboardingState = {
  step: 'welcome',
  completedSteps: [],
};

export const useAppStore = create<AppState>()(
  persist(
    (set) => ({
      activeTab: 'play',
      activePopoverId: null,
      setActivePopover: (id) => set({ activePopoverId: id }),
      pendingSettingsSection: null,
      setPendingSettingsSection: (section) => set({ pendingSettingsSection: section }),
      navigationHistory: ['play'],
      navigationIndex: 0,
      setActiveTab: (tab) => set((state) => {
        if (state.activeTab === tab) return state;
        const history = state.navigationHistory.slice(0, state.navigationIndex + 1);
        history.push(tab);
        return { activeTab: tab, navigationHistory: history, navigationIndex: history.length - 1, activePopoverId: null };
      }),
      goBack: () => set((state) => {
        if (state.navigationIndex <= 0) return state;
        const navigationIndex = state.navigationIndex - 1;
        return {
          activeTab: state.navigationHistory[navigationIndex],
          navigationIndex,
          activePopoverId: null,
        };
      }),
      goForward: () => set((state) => {
        if (state.navigationIndex >= state.navigationHistory.length - 1) return state;
        const navigationIndex = state.navigationIndex + 1;
        return {
          activeTab: state.navigationHistory[navigationIndex],
          navigationIndex,
          activePopoverId: null,
        };
      }),
      // [ADDED] One-shot request used by Play to open the Accounts dialog after navigation.
      addAccountDialogRequested: false,
      requestAddAccountDialog: () => set({ addAccountDialogRequested: true }),
      clearAddAccountDialogRequest: () => set({ addAccountDialogRequested: false }),
      isSidebarCollapsed: false,
      toggleSidebar: () => set((state) => ({ isSidebarCollapsed: !state.isSidebarCollapsed })),
      settings: defaultSettings,
      updateSettings: (newSettings) =>
        set((state) => ({
          settings: { ...state.settings, ...newSettings },
        })),
      logs: [],
      addLog: (entry) =>
        set((state) => ({
          logs: [
            ...state.logs.slice(-999),
            { ...entry, id: crypto.randomUUID(), timestamp: Date.now() },
          ],
        })),
      clearLogs: () => set({ logs: [] }),
      isLaunchLogExpanded: false,
      setLaunchLogExpanded: (expanded) => set({ isLaunchLogExpanded: expanded }),
      onboarding: defaultOnboarding,
      setOnboardingStep: (step) =>
        set((state) => ({
          onboarding: {
            ...state.onboarding,
            step,
            completedSteps: [...new Set([...state.onboarding.completedSteps, state.onboarding.step])],
          },
        })),
      completeOnboarding: () =>
        set({ onboarding: { step: 'complete', completedSteps: ['welcome', 'account', 'version', 'texturePack', 'music', 'theme', 'finish'] } }),
      isLaunching: false,
      setIsLaunching: (launching) => set({ isLaunching: launching }),
      isGameRunning: false,
      setIsGameRunning: (running) => set({ isGameRunning: running }),
      launchCancelRequested: false,
      requestLaunchCancel: () => set({ launchCancelRequested: true }),
      clearLaunchCancelRequest: () => set({ launchCancelRequested: false }),
      launchProgress: null,
      setLaunchProgress: (progress) => set({ launchProgress: progress }),
      trayPlayRequested: false,
      requestTrayPlay: () => set({ trayPlayRequested: true }),
      clearTrayPlayRequest: () => set({ trayPlayRequested: false }),
    }),
    {
      name: 'tans-launcher-app',
      storage: createJSONStorage(() => localStorage),
      version: 7,
      onRehydrateStorage: () => (_state, error) => {
        markStartupTask(
          'settings',
          error ? 'failed' : 'ready',
          error ? `Could not load launcher settings: ${error instanceof Error ? error.message : String(error)}` : undefined,
        );
      },
      migrate: (persistedState, version) => {
        const state = (persistedState ?? {}) as Partial<AppState>;
        const settings = state.settings;
        const activeTab = state.activeTab && [
          'play', 'profiles', 'accounts', 'mods', 'find-mods', 'stats', 'textures', 'skins', 'news', 'settings', 'about',
        ].includes(state.activeTab)
          ? state.activeTab
          : 'play';
        return {
          ...state,
          activeTab,
          navigationHistory: [activeTab],
          navigationIndex: 0,
          onboarding: version < 5 && settings
            ? {
                step: 'complete',
                completedSteps: ['welcome', 'gameLocation', 'account', 'game', 'performance', 'appearance', 'review'],
              }
            : state.onboarding ?? defaultOnboarding,
          settings: {
            ...defaultSettings,
            ...settings,
            uiScale: typeof settings?.uiScale === 'number'
              ? Math.max(90, Math.min(125, settings.uiScale))
              : defaultSettings.uiScale,
            density: settings?.density === 'compact' ? 'compact' : 'comfortable',
            glassIntensity:
              settings?.glassIntensity === 'low' ||
              settings?.glassIntensity === 'high' ||
              settings?.glassIntensity === 'medium'
                ? settings.glassIntensity
                : defaultSettings.glassIntensity,
            solidMode: settings?.solidMode ?? defaultSettings.solidMode,
            animatedBackground: settings?.animatedBackground ?? defaultSettings.animatedBackground,
            backgroundIntensity: settings?.backgroundIntensity ?? defaultSettings.backgroundIntensity,
            backgroundSpeed: settings?.backgroundSpeed ?? defaultSettings.backgroundSpeed,
            lowPowerMode: settings?.lowPowerMode ?? defaultSettings.lowPowerMode,
            showStartupAnimation: settings?.showStartupAnimation ?? defaultSettings.showStartupAnimation,
            discordRichPresenceEnabled:
              settings?.discordRichPresenceEnabled ?? defaultSettings.discordRichPresenceEnabled,
            music: {
              ...defaultSettings.music,
              ...settings?.music,
              showPlayer: settings?.music?.showPlayer ?? defaultSettings.music.showPlayer,
            },
            background: {
              ...defaultSettings.background,
              ...settings?.background,
            },
            game: {
              ...defaultSettings.game,
              ...settings?.game,
              automaticMemory:
                settings?.game?.automaticMemory ?? (version >= 7),
              applyLauncherTheme: settings?.game?.applyLauncherTheme ?? defaultSettings.game.applyLauncherTheme,
            },
            window: {
              ...defaultSettings.window,
              ...settings?.window,
            },
            theme: normalizeTheme(settings?.theme) ?? defaultSettings.theme,
          },
          isSidebarCollapsed: version === 0 ? false : state.isSidebarCollapsed ?? false,
        } as AppState;
      },
      partialize: (state) => ({
        activeTab: state.activeTab,
        settings: state.settings,
        onboarding: state.onboarding,
        isSidebarCollapsed: state.isSidebarCollapsed,
      }),
    }
  )
);

interface AccountState {
  accounts: Account[];
  activeAccountId: string | null;
  addAccount: (account: Account) => void;
  removeAccount: (id: string) => void;
  setActiveAccount: (id: string) => void;
  updateAccount: (id: string, data: Partial<Account>) => void;
  refreshAccount: (id: string) => Promise<void>;
}

export const useAccountStore = create<AccountState>()(
  persist(
    (set, get) => ({
      accounts: [],
      activeAccountId: null,
      addAccount: (account) =>
        set((state) => ({
          accounts: [...state.accounts.filter((a) => a.id !== account.id), account],
          activeAccountId: state.activeAccountId || account.id,
        })),
      // [FIXED] Choose the next remaining account rather than retaining the removed active ID.
      removeAccount: (id) =>
        set((state) => ({
          accounts: state.accounts.filter((a) => a.id !== id),
          activeAccountId: state.activeAccountId === id
            ? state.accounts.find((account) => account.id !== id)?.id || null
            : state.activeAccountId,
        })),
      setActiveAccount: (id) => set({ activeAccountId: id }),
      updateAccount: (id, data) =>
        set((state) => ({
          accounts: state.accounts.map((a) => (a.id === id ? { ...a, ...data } : a)),
        })),
      // [FIXED] Propagate refresh errors to the account UI instead of swallowing them.
      refreshAccount: async (id) => {
        const { accounts } = get();
        const account = accounts.find((a) => a.id === id);
        if (!account) throw new Error('Account not found.');
        if (account.type !== 'microsoft') throw new Error('Only Microsoft accounts can refresh an access token.');
        const refreshed = await invokeNative<Account>('refresh_account', { account });
        get().updateAccount(id, refreshed);
      },
    }),
    {
      name: 'tans-launcher-accounts',
      storage: createJSONStorage(() => localStorage),
      version: 1,
      onRehydrateStorage: () => (_state, error) => {
        markStartupTask(
          'accounts',
          error ? 'failed' : 'ready',
          error ? `Could not load accounts: ${error instanceof Error ? error.message : String(error)}` : undefined,
        );
      },
      migrate: (persistedState) => {
        const state = (persistedState ?? {}) as Partial<AccountState>;
        return {
          accounts: Array.isArray(state.accounts) ? state.accounts : [],
          activeAccountId: state.activeAccountId ?? null,
        };
      },
      partialize: (state) => ({
        accounts: state.accounts.map(({ accessToken, refreshToken, ...rest }) => rest),
        activeAccountId: state.activeAccountId,
      }),
    }
  )
);

interface VersionState {
  versions: GameVersion[];
  manifest: { latest: { release: string; snapshot: string } } | null;
  selectedVersionId: string | null;
  filter: 'all' | 'release' | 'snapshot';
  search: string;
  isLoading: boolean;
  error: string | null;
  fetchVersions: () => Promise<void>;
  setSelectedVersion: (id: string) => void;
  setFilter: (filter: 'all' | 'release' | 'snapshot') => void;
  setSearch: (search: string) => void;
}

export const useVersionStore = create<VersionState>()(
  persist(
    (set) => ({
      versions: [],
      manifest: null,
      selectedVersionId: null,
      filter: 'all',
      search: '',
      isLoading: false,
      error: null,
      fetchVersions: async () => {
        set({ isLoading: true, error: null });
        try {
          const manifest = await invokeNative<{ latest: { release: string; snapshot: string }; versions: GameVersion[] }>('fetch_version_manifest');
          set({ manifest, versions: manifest.versions, isLoading: false });
        } catch (error) {
          set({ error: error instanceof Error ? error.message : 'Failed to fetch versions', isLoading: false });
        }
      },
      setSelectedVersion: (id) => set({ selectedVersionId: id }),
      setFilter: (filter) => set({ filter }),
      setSearch: (search) => set({ search }),
    }),
    {
      name: 'tans-launcher-version',
      storage: createJSONStorage(() => localStorage),
      version: 1,
      partialize: (state) => ({ selectedVersionId: state.selectedVersionId }),
      migrate: (persistedState) => {
        const state = (persistedState ?? {}) as Partial<VersionState>;
        return {
          selectedVersionId: typeof state.selectedVersionId === 'string'
            ? state.selectedVersionId
            : null,
        } as VersionState;
      },
    },
  ),
);

interface ProfileState {
  profiles: GameProfile[];
  activeProfileId: string | null;
  createProfile: (profile: Omit<GameProfile, 'id' | 'createdAt' | 'updatedAt'>) => GameProfile;
  updateProfile: (id: string, data: Partial<GameProfile>) => void;
  deleteProfile: (id: string) => void;
  setActiveProfile: (id: string) => void;
}

export const useProfileStore = create<ProfileState>()(
  persist(
    (set) => ({
      profiles: [],
      activeProfileId: null,
      createProfile: (profile) => {
        const newProfile: GameProfile = {
          ...profile,
          id: crypto.randomUUID(),
          createdAt: Date.now(),
          updatedAt: Date.now(),
        };
        set((state) => ({
          profiles: [...state.profiles, newProfile],
          activeProfileId: state.profiles.length === 0 ? newProfile.id : state.activeProfileId,
        }));
        return newProfile;
      },
      updateProfile: (id, data) =>
        set((state) => ({
          profiles: state.profiles.map((p) =>
            p.id === id ? { ...p, ...data, updatedAt: Date.now() } : p
          ),
        })),
      deleteProfile: (id) =>
        set((state) => ({
          profiles: state.profiles.filter((p) => p.id !== id),
          activeProfileId: state.activeProfileId === id ? state.profiles[0]?.id || null : state.activeProfileId,
        })),
      setActiveProfile: (id) => set({ activeProfileId: id }),
    }),
    {
      name: 'tans-launcher-profiles',
      storage: createJSONStorage(() => localStorage),
      version: 1,
      onRehydrateStorage: () => (_state, error) => {
        markStartupTask(
          'instances',
          error ? 'failed' : 'ready',
          error ? `Could not load instances: ${error instanceof Error ? error.message : String(error)}` : undefined,
        );
      },
      migrate: (persistedState) => {
        const state = (persistedState ?? {}) as Partial<ProfileState>;
        return {
          profiles: Array.isArray(state.profiles) ? state.profiles : [],
          activeProfileId: state.activeProfileId ?? null,
        };
      },
    }
  )
);

interface TexturePackState {
  packs: TexturePack[];
  addPack: (pack: Omit<TexturePack, 'id'>) => TexturePack;
  removePack: (id: string) => void;
  togglePack: (id: string) => void;
  validatePack: (id: string) => Promise<void>;
}

export const useTexturePackStore = create<TexturePackState>()(
  persist(
    (set, get) => ({
      packs: [],
      addPack: (pack) => {
        const newPack: TexturePack = { ...pack, id: crypto.randomUUID() };
        set((state) => ({ packs: [...state.packs, newPack] }));
        return newPack;
      },
      removePack: (id) => set((state) => ({ packs: state.packs.filter((p) => p.id !== id) })),
      togglePack: (id) =>
        set((state) => ({
          packs: state.packs.map((p) => (p.id === id ? { ...p, isEnabled: !p.isEnabled } : p)),
        })),
      validatePack: async (id) => {
        try {
          const result = await invokeNative<{ isValid: boolean; packFormat: number; name: string; description: string; icon?: string }>(
            'validate_texture_pack',
            { path: get().packs.find((p) => p.id === id)?.path }
          );
          set((state) => ({
            packs: state.packs.map((p) =>
              p.id === id ? { ...p, ...result } : p
            ),
          }));
        } catch (error) {
          set((state) => ({
            packs: state.packs.map((p) =>
              p.id === id ? { ...p, isValid: false } : p
            ),
          }));
        }
      },
    }),
    {
      name: 'tans-launcher-texture-packs',
      storage: createJSONStorage(() => localStorage),
      version: 1,
      migrate: (persistedState) => {
        const state = (persistedState ?? {}) as Partial<TexturePackState>;
        return {
          packs: Array.isArray(state.packs) ? state.packs : [],
        };
      },
    }
  )
);

interface MusicState {
  tracks: MusicTrack[];
  currentTrackId: string | null;
  isPlaying: boolean;
  volume: number;
  isMuted: boolean;
  addTrack: (track: Omit<MusicTrack, 'id'>) => MusicTrack;
  removeTrack: (id: string) => void;
  setCurrentTrack: (id: string) => void;
  resetCurrentTrack: () => void;
  setPlaying: (playing: boolean) => void;
  setVolume: (volume: number) => void;
  setMuted: (muted: boolean) => void;
}

export const useMusicStore = create<MusicState>()(
  persist(
    (set, get) => ({
      tracks: [],
      currentTrackId: null,
      isPlaying: false,
      volume: 0.5,
      isMuted: false,
      addTrack: (track) => {
        const newTrack: MusicTrack = { ...track, id: crypto.randomUUID() };
        set((state) => ({ tracks: [...state.tracks, newTrack] }));
        if (!get().currentTrackId) {
          set({ currentTrackId: newTrack.id });
        }
        return newTrack;
      },
      removeTrack: (id) =>
        set((state) => ({
          tracks: state.tracks.filter((t) => t.id !== id),
          currentTrackId: state.currentTrackId === id ? state.tracks[0]?.id || null : state.currentTrackId,
        })),
      setCurrentTrack: (id) => set({ currentTrackId: id, isPlaying: true }),
      // [FIX] Reset custom music selection and stop playback when onboarding uses the default option.
      resetCurrentTrack: () => set({ currentTrackId: null, isPlaying: false }),
      setPlaying: (isPlaying) => set({ isPlaying }),
      setVolume: (volume) => set({ volume: Math.max(0, Math.min(1, volume)) }),
      setMuted: (isMuted) => set({ isMuted }),
    }),
    {
      name: 'tans-launcher-music',
      storage: createJSONStorage(() => localStorage),
      version: 1,
      migrate: (persistedState) => {
        const state = (persistedState ?? {}) as Partial<MusicState>;
        return {
          tracks: Array.isArray(state.tracks) ? state.tracks : [],
          currentTrackId: state.currentTrackId ?? null,
          volume: typeof state.volume === 'number'
            ? Math.max(0, Math.min(1, state.volume))
            : 0.5,
          isMuted: state.isMuted ?? false,
        };
      },
      partialize: (state) => ({
        tracks: state.tracks,
        currentTrackId: state.currentTrackId,
        volume: state.volume,
        isMuted: state.isMuted,
      }),
    }
  )
);
