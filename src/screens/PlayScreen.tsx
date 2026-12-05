import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { MicrosoftMark } from '../components/MicrosoftMark';
import { MinecraftSkinHead } from '../components/MinecraftSkinHead';
import { TypingWordmark } from '../components/TypingWordmark';
import { useAppStore } from '../stores/appStore';
import { useAccountStore } from '../stores/appStore';
import { useVersionStore } from '../stores/appStore';
import { useProfileStore } from '../stores/appStore';
import { useTexturePackStore } from '../stores/appStore';
import { Play, User, Box as Cube, Loader2, AlertCircle, CheckCircle, Plus, ChevronDown, Copy, FileText, Image, FolderOpen, RefreshCw, Settings as SettingsIcon, X } from 'lucide-react';
import { isTauri } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { getCurrentWindow } from '@tauri-apps/api/window';
import { AnchoredPopover } from '../components/AnchoredPopover';
import { getPerformanceJvmArgs } from '../lib/performance';
import { parseJvmArguments } from '../lib/performance';
import { createHtrThemeConfig } from '../lib/themes';
import {
  getProfileVersionId,
  getMinecraftVersion,
  getSupportedHtrVersion,
  getVersionedGameDirectory,
  isUnsupportedSavedProfile,
  HTR_CLIENT_VERSIONS,
} from '../lib/htrVersions';
import { ensureHtrFabricProfile } from '../lib/htrClientSetup';
import { getPerformancePackSettings, performancePackSelections } from '../lib/performancePack';
import {
  authenticateOffline,
  authenticateMicrosoft,
  cancelGameLaunch,
  beginLaunch,
  finishLaunch,
  getLatestCrashReport,
  getSystemInfo,
  getMinecraftDirectory,
  launchGame,
  listLocalVersions,
  openVersionsFolder,
  openGameFolder,
  openLatestLog,
  detectJava,
  ensureJava21,
  getMinecraftReleaseArt,
  isMinecraftRunning,
  installPerformancePack,
  showMessage,
  stopMinecraftGame,
} from '../tauri-commands';

const FEATURED_VERSION_ID = '1.21.11';

export function PlayScreen() {
  const {
    settings,
    addLog,
    isLaunching,
    setIsLaunching,
    isGameRunning,
    setIsGameRunning,
    launchProgress,
    setLaunchProgress,
    requestLaunchCancel,
    clearLaunchCancelRequest,
    requestAddAccountDialog,
    setActiveTab,
    trayPlayRequested,
    clearTrayPlayRequest,
    activePopoverId,
    setActivePopover,
    logs,
    setLaunchLogExpanded,
  } = useAppStore();
  const { accounts, activeAccountId, addAccount, setActiveAccount, refreshAccount: refreshAccountStore } = useAccountStore();
  const {
    selectedVersionId: storedSelectedVersionId,
    setSelectedVersion,
    fetchVersions,
  } = useVersionStore();
  const { profiles, activeProfileId, createProfile, updateProfile, setActiveProfile } = useProfileStore();
  const { packs } = useTexturePackStore();

  const activeProfile = profiles.find(p => p.id === activeProfileId);
  const profileVersionId = getProfileVersionId(
    activeProfile?.versionId,
    undefined,
    storedSelectedVersionId,
  );
  const selectedVersionId = profileVersionId && getSupportedHtrVersion(profileVersionId)
    ? profileVersionId
    : null;
  // A profile-level account selection takes precedence over the global selection.
  const activeAccount = accounts.find((account) => account.id === (activeProfile?.accountId || activeAccountId));
  const selectedMinecraftVersion = selectedVersionId ? getMinecraftVersion(selectedVersionId) : null;
  const enabledPacks = packs.filter(p => p.isEnabled && p.isValid);

  const showAccountMenu = activePopoverId === 'play-account';
  const showVersionMenu = activePopoverId === 'play-version';
  const showProfileMenu = activePopoverId === 'play-profile';
  const [recommendedSetupVersion, setRecommendedSetupVersion] = useState<string | null>(null);
  const [isAuthenticatingMicrosoft, setIsAuthenticatingMicrosoft] = useState(false);
  const [localVersions, setLocalVersions] = useState<string[]>([]);
  const [isLoadingLocalVersions, setIsLoadingLocalVersions] = useState(false);
  const [offlineUsername, setOfflineUsername] = useState('');
  const [launchError, setLaunchError] = useState<string | null>(null);
  const [skippableLaunchMod, setSkippableLaunchMod] = useState<{ key: string; name: string } | null>(null);
  const [releaseArtUrl, setReleaseArtUrl] = useState<string | null>(null);
  const [isStoppingGame, setIsStoppingGame] = useState(false);
  const [isQuickActionBusy, setIsQuickActionBusy] = useState(false);
  const launchedProfileIdRef = useRef<string | null>(null);
  const accountSelectorRef = useRef<HTMLButtonElement>(null);
  const versionSelectorRef = useRef<HTMLButtonElement>(null);
  const profileSelectorRef = useRef<HTMLButtonElement>(null);
  const launchFlightRef = useRef(false);
  const launchIdRef = useRef<string | null>(null);
  const launchProgressMaxRef = useRef(0);

  useEffect(() => {
    if (!isTauri() || !settings.game.automaticMemory) return;
    let active = true;
    void getSystemInfo()
      .then(({ recommendedMemoryMb }) => {
        if (!active) return;
        const memory = {
          min: Math.min(512, recommendedMemoryMb),
          max: recommendedMemoryMb,
        };
        const activeProfile = useProfileStore.getState().profiles.find(
          (profile) => profile.id === useProfileStore.getState().activeProfileId,
        );
        if (activeProfile && (
          activeProfile.memory.min !== memory.min || activeProfile.memory.max !== memory.max
        )) {
          updateProfile(activeProfile.id, { memory });
        }
        const currentDefault = useAppStore.getState().settings.game.defaultMemory;
        if (currentDefault.min !== memory.min || currentDefault.max !== memory.max) {
          useAppStore.getState().updateSettings({
            game: {
              ...useAppStore.getState().settings.game,
              defaultMemory: memory,
            },
          });
        }
      })
      .catch((error: unknown) => {
        addLog({
          level: 'warn',
          message: 'Could not apply automatic memory recommendation',
          context: { error: error instanceof Error ? error.message : String(error) },
        });
      });
    return () => {
      active = false;
    };
  }, [addLog, settings.game.automaticMemory, updateProfile]);
  React.useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    void getMinecraftReleaseArt()
      .then((url) => {
        if (active) setReleaseArtUrl(url);
      })
      .catch(() => {
        if (active) setReleaseArtUrl(null);
      });
    return () => {
      active = false;
    };
  }, []);
  React.useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen<{ stage: string; progress: number; launchId: string }>('htr-launch-progress', ({ payload }) => {
      if (
        !useAppStore.getState().launchCancelRequested
        && payload.launchId === launchIdRef.current
      ) {
        const progress = Math.max(launchProgressMaxRef.current, payload.progress);
        launchProgressMaxRef.current = progress;
        setLaunchProgress({ stage: payload.stage, progress });
      }
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not receive launch progress updates', context: { error: message } });
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog, setLaunchProgress]);

  const visibleLocalVersions = localVersions.filter((versionId) => getSupportedHtrVersion(versionId));

  const canLaunch = !!activeAccount
    && !!selectedVersionId
    && !!getSupportedHtrVersion(selectedVersionId);

  const refreshLocalVersions = async () => {
    setIsLoadingLocalVersions(true);
    try {
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const discoveredVersions = await Promise.all(
        HTR_CLIENT_VERSIONS.map(async ({ minecraftVersion }) => {
          const versionGameDir = getVersionedGameDirectory(baseDirectory, minecraftVersion);
          const versionIds = await listLocalVersions(versionGameDir);
          return versionIds.filter((versionId) =>
            getSupportedHtrVersion(versionId)?.minecraftVersion === minecraftVersion,
          );
        }),
      );
      const supportedProfiles = [...new Set(discoveredVersions.flat())];
      setLocalVersions(supportedProfiles);
      return supportedProfiles;
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not load installed Minecraft versions', context: { error: message } });
      showMessage({ title: 'Could Not Load Installed Versions', message, kind: 'error' });
      return null;
    } finally {
      setIsLoadingLocalVersions(false);
    }
  };

  const handleToggleVersionMenu = () => {
    const shouldOpen = !showVersionMenu;
    setActivePopover(shouldOpen ? 'play-version' : null);
    if (shouldOpen) {
      void refreshLocalVersions();
    }
  };

  const handleSelectVersion = (versionId: string) => {
    if (!getSupportedHtrVersion(versionId)) {
      showMessage({
        title: 'Unsupported Fabric Profile',
        message: 'Choose a Fabric Loader profile for Minecraft 1.21.11.',
        kind: 'warning',
      });
      return;
    }
    setSelectedVersion(versionId);
    if (activeProfile) updateProfile(activeProfile.id, { versionId });
    setLaunchError(null);
    closeSelectors(true);
  };

  const handleSelectAccount = (accountId: string) => {
    if (activeProfile?.accountId) {
      updateProfile(activeProfile.id, { accountId });
    } else {
      setActiveAccount(accountId);
    }
    setLaunchError(null);
    closeSelectors(true);
  };

  const closeSelectors = (restoreFocus = false) => {
    const activeSelector = showAccountMenu
      ? accountSelectorRef
      : showVersionMenu
        ? versionSelectorRef
        : showProfileMenu
          ? profileSelectorRef
          : null;
    setActivePopover(null);
    if (restoreFocus && activeSelector?.current) {
      requestAnimationFrame(() => activeSelector.current?.focus());
    }
  };

  const setMonotonicLaunchProgress = (stage: string, progress: number) => {
    const nextProgress = Math.max(launchProgressMaxRef.current, progress);
    launchProgressMaxRef.current = nextProgress;
    setLaunchProgress({ stage, progress: nextProgress });
  };

  const handleCancelLaunch = async () => {
    requestLaunchCancel();
    setLaunchProgress({ stage: 'Cancelling launch...', progress: launchProgress?.progress ?? 0 });
    try {
      await cancelGameLaunch();
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Failed to cancel game launch', context: { error: message } });
      showMessage({ title: 'Could Not Cancel Launch', message, kind: 'error' });
    }
  };

  const waitForLaunchOperation = async <T,>(
    operation: Promise<T>,
    timeoutMs: number,
    timeoutMessage: string,
  ): Promise<T> => {
    let timeoutId: number | undefined;
    let cancelCheckId: number | undefined;
    const cancellation = new Promise<never>((_, reject) => {
      cancelCheckId = window.setInterval(() => {
        if (useAppStore.getState().launchCancelRequested) {
          reject(new Error('Launch cancelled.'));
        }
      }, 200);
    });
    const timeout = new Promise<never>((_, reject) => {
      timeoutId = window.setTimeout(() => {
        requestLaunchCancel();
        void cancelGameLaunch().catch(() => undefined);
        reject(new Error(timeoutMessage));
      }, timeoutMs);
    });
    try {
      return await Promise.race([operation, cancellation, timeout]);
    } finally {
      if (timeoutId !== undefined) window.clearTimeout(timeoutId);
      if (cancelCheckId !== undefined) window.clearInterval(cancelCheckId);
    }
  };

  const getActiveGameDirectory = async (): Promise<string> => {
    if (!selectedVersionId) throw new Error('Select a Minecraft version first.');
    const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory
      || await getMinecraftDirectory();
    return getVersionedGameDirectory(baseDirectory, getMinecraftVersion(selectedVersionId));
  };

  const handleLaunch = async () => {
    if (launchFlightRef.current || isLaunching || isGameRunning) return;
    const throwIfLaunchCancelled = () => {
      if (useAppStore.getState().launchCancelRequested) {
        throw new Error('Launch cancelled.');
      }
    };

    if (!activeAccount) {
      showMessage({ title: 'Account Required', message: 'Select or add a Minecraft account before launching.', kind: 'warning' });
      return;
    }
    if (!selectedVersionId) {
      showMessage({ title: 'Version Required', message: 'Select a Minecraft version before launching.', kind: 'warning' });
      return;
    }
    if (!getSupportedHtrVersion(selectedVersionId)) {
      showMessage({
        title: 'Fabric Profile Required',
        message: isUnsupportedSavedProfile(selectedVersionId)
          ? 'This profile uses an unsupported Minecraft version. It was kept unchanged and cannot be launched.'
          : 'Select a Fabric Loader profile for Minecraft 1.21.11 before launching.',
        kind: 'warning',
      });
      return;
    }

    launchFlightRef.current = true;
    const launchId = crypto.randomUUID();
    launchIdRef.current = launchId;
    launchProgressMaxRef.current = 0;
    setSkippableLaunchMod(null);
    setIsLaunching(true);
    setLaunchError(null);
    clearLaunchCancelRequest();
    setMonotonicLaunchProgress('Preparing your session...', 0);
    addLog({ level: 'info', message: 'Starting game launch', context: { account: activeAccount.username, version: selectedVersionId } });

    try {
      setMonotonicLaunchProgress('Checking access', 5);
      await waitForLaunchOperation(
        beginLaunch(launchId),
        30_000,
        'Access check timed out. Retrying cached access may take another moment.',
      );
      throwIfLaunchCancelled();
      // [FIXED] Refresh expired or non-persisted Microsoft tokens before starting Java.
      let accountForLaunch = activeAccount;
      if (
        activeAccount.type === 'microsoft' &&
        (!activeAccount.accessToken || (activeAccount.expiresAt && activeAccount.expiresAt <= Date.now() + 60_000))
      ) {
        await refreshAccountStore(activeAccount.id);
        throwIfLaunchCancelled();
        const refreshedAccount = useAccountStore.getState().accounts.find((account) => account.id === activeAccount.id);
        if (!refreshedAccount?.accessToken) {
          throw new Error('Microsoft account refresh did not return a valid Minecraft access token. Sign in again.');
        }
        accountForLaunch = refreshedAccount;
      }

      const gameDir = await getActiveGameDirectory();
      throwIfLaunchCancelled();
      const supportedHtrVersion = getSupportedHtrVersion(selectedVersionId);
      setMonotonicLaunchProgress(
        supportedHtrVersion ? 'Checking Java 21 runtime...' : 'Checking Java runtime...',
        8,
      );
      const javaPath = supportedHtrVersion
        ? await waitForLaunchOperation(
            ensureJava21(settings.game.javaPath || undefined),
            90_000,
            'Java 21 preparation timed out. Check your internet connection and retry.',
          )
        : settings.game.javaPath || (await detectJava())[0] || '';
      throwIfLaunchCancelled();
      if (!javaPath && !supportedHtrVersion) {
        throw new Error('Java was not found. Open Settings and use Detect Java to configure a runtime.');
      }
      const userJvmArgs = [
        ...parseJvmArguments(settings.game.customJvmArgs),
        ...parseJvmArguments(activeProfile?.javaArgs || ''),
      ];
      const jvmArgs = [
        ...userJvmArgs,
        ...getPerformanceJvmArgs(settings.game.performanceProfile, userJvmArgs),
      ];
      const memory = activeProfile?.memory || settings.game.defaultMemory;

      const performancePack = getPerformancePackSettings(activeProfile);
      if (performancePack.enabled && supportedHtrVersion) {
        const stageStarted = performance.now();
        setMonotonicLaunchProgress('Resolving Performance Pack...', 12);
        addLog({
          level: 'info',
          message: 'Launch stage: resolving Performance Pack',
          context: { elapsedMs: 0, modCount: performancePackSelections(performancePack).length },
        });
        const packResults = await waitForLaunchOperation(
          installPerformancePack(
            gameDir,
            supportedHtrVersion.minecraftVersion,
            supportedHtrVersion.loaderVersion,
            performancePackSelections(performancePack),
            launchId,
          ),
          300_000,
          'Performance Pack resolution timed out. Cancel and retry, or use Safe mode.',
        );
        const failedMod = packResults.find((result) =>
          result.status === 'failed' || result.status === 'skipped',
        );
        if (failedMod) {
          setSkippableLaunchMod({ key: failedMod.key, name: failedMod.name });
          throw new Error(`Performance mod "${failedMod.name}" failed to resolve or verify.`);
        }
        throwIfLaunchCancelled();
        addLog({
          level: 'info',
          message: 'Launch stage: Performance Pack resolved',
          context: { elapsedMs: Math.round(performance.now() - stageStarted) },
        });
      }

      throwIfLaunchCancelled();
      const htrTheme = createHtrThemeConfig(
        settings.theme,
        settings.background,
        settings.glassIntensity,
        settings.solidMode,
        settings.reduceMotion,
      );
      setMonotonicLaunchProgress('Preparing launch...', 82);
      const result = await waitForLaunchOperation(
        launchGame({
          launchId,
          account: accountForLaunch,
          versionId: selectedVersionId,
          gameDir,
          profileName: activeProfile?.name || 'Default',
          javaPath,
          jvmArgs,
          memory,
          resolution: activeProfile?.resolution,
          resourcePacks: enabledPacks.map(p => p.path),
          htrTheme,
          applyLauncherTheme: settings.game.applyLauncherTheme,
          modMenu: activeProfile?.modMenu === true,
          offlineSkinVariant: accountForLaunch.type === 'offline' && accountForLaunch.localSkin
            ? accountForLaunch.localSkin.variant
            : undefined,
        }),
        300_000,
        'Minecraft preparation timed out. Cancel and retry, or check your network and Java configuration.',
      );

      if (result.success) {
        await finishLaunch(launchId).catch(() => undefined);
        launchFlightRef.current = false;
        launchIdRef.current = null;
        clearLaunchCancelRequest();
        launchedProfileIdRef.current = activeProfileId;
        setIsGameRunning(true);
        if (activeProfile) {
          updateProfile(activeProfile.id, {
            sessionCount: (activeProfile.sessionCount || 0) + 1,
            lastPlayedAt: Date.now(),
          });
        }
        addLog({ level: 'info', message: 'Game launched successfully', context: { pid: result.pid } });
        setMonotonicLaunchProgress('Game started!', 100);


        setTimeout(() => {
          setIsLaunching(false);
          setLaunchProgress(null);
          if (settings.window.afterLaunch !== 'stay' && isTauri()) {
            const windowAction = settings.window.afterLaunch === 'close'
              ? getCurrentWindow().close()
              : settings.window.afterLaunch === 'tray'
              ? getCurrentWindow().hide()
              : getCurrentWindow().minimize();
            void windowAction.catch((error: unknown) => {
              const message = error instanceof Error ? error.message : String(error);
              addLog({ level: 'error', message: `Could not ${settings.window.afterLaunch === 'tray' || settings.window.afterLaunch === 'close' ? 'hide' : 'minimize'} the launcher after game startup`, context: { error: message } });
            });
          }
        }, 450);
      } else {
        throw new Error(result.error || 'Launch failed');
      }
    } catch (error) {
      await finishLaunch(launchId).catch(() => undefined);
      launchFlightRef.current = false;
      launchIdRef.current = null;
      const message = error instanceof Error
        ? error.message
        : typeof error === 'string'
          ? error
          : error && typeof error === 'object' && 'message' in error && typeof error.message === 'string'
            ? error.message
            : 'Launch failed';
      if (useAppStore.getState().launchCancelRequested || message.toLowerCase().includes('launch cancelled')) {
        addLog({ level: 'info', message: 'Game launch cancelled' });
      } else {
        setLaunchError(`${message} If this happened right after changing the Performance Pack, use Safe mode to keep only the original seven mods.`);
        addLog({ level: 'error', message: `Launch failed: ${message}`, context: { error: message } });
        setLaunchLogExpanded(true);
      }
      clearLaunchCancelRequest();
      setIsLaunching(false);
      setLaunchProgress(null);
    }
  };

  useEffect(() => {
    if (!isTauri()) return;
    void isMinecraftRunning()
      .then(setIsGameRunning)
      .catch((error: unknown) => {
        addLog({
          level: 'error',
          message: 'Could not inspect the current Minecraft process',
          context: { error: error instanceof Error ? error.message : String(error) },
        });
      });
  }, [addLog, setIsGameRunning]);

  useEffect(() => {
    const profileId = launchedProfileIdRef.current;
    if (!isGameRunning || !profileId) return;
    const startedAt = Date.now();
    return () => {
      const elapsedSeconds = Math.max(0, Math.floor((Date.now() - startedAt) / 1000));
      const currentProfile = useProfileStore.getState().profiles.find(
        (profile) => profile.id === profileId,
      );
      if (currentProfile && elapsedSeconds > 0) {
        const startedDate = new Date(startedAt);
        const date = `${startedDate.getFullYear()}-${String(startedDate.getMonth() + 1).padStart(2, '0')}-${String(startedDate.getDate()).padStart(2, '0')}`;
        const addHourlySession = (hourlySessions?: number[]) => {
          const hours = hourlySessions ? [...hourlySessions] : Array.from({ length: 24 }, () => 0);
          hours[startedDate.getHours()] = (hours[startedDate.getHours()] || 0) + 1;
          return hours;
        };
        const previousHistory = currentProfile.playHistory || [];
        const existingDay = previousHistory.find((entry) => entry.date === date);
        const playHistory = existingDay
          ? previousHistory.map((entry) => entry.date === date
              ? {
                  ...entry,
                  seconds: entry.seconds + elapsedSeconds,
                  sessions: entry.sessions + 1,
                  hourlySessions: addHourlySession(entry.hourlySessions),
                }
              : entry)
          : [
              ...previousHistory,
              {
                date,
                seconds: elapsedSeconds,
                sessions: 1,
                hourlySessions: addHourlySession(),
              },
            ].slice(-31);
        updateProfile(profileId, {
          playtimeSeconds: (currentProfile.playtimeSeconds || 0) + elapsedSeconds,
          playHistory,
        });
      }
      launchedProfileIdRef.current = null;
    };
  }, [isGameRunning, updateProfile]);

  useEffect(() => {
    if (!trayPlayRequested) return;
    clearTrayPlayRequest();
    void handleLaunch();
  }, [clearTrayPlayRequest, handleLaunch, trayPlayRequested]);

  const handleStopGame = async () => {
    if (isStoppingGame) return;
    setIsStoppingGame(true);
    try {
      await stopMinecraftGame();
      setIsGameRunning(false);
      addLog({ level: 'info', message: 'Stopped Minecraft' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not stop Minecraft', context: { error: message } });
      await showMessage({ title: 'Could Not Stop Minecraft', message, kind: 'error' });
    } finally {
      setIsStoppingGame(false);
    }
  };

  const handleCopyFailureDiagnostics = async () => {
    const diagnostics = {
      application: '.gg/htrdx',
      capturedAt: new Date().toISOString(),
      platform: navigator.userAgent,
      error: launchError,
      recentLogs: logs.slice(-100).map(({ timestamp, level, message, context }) => ({
        timestamp: new Date(timestamp).toISOString(),
        level,
        message,
        context,
      })),
    };
    try {
      await navigator.clipboard.writeText(JSON.stringify(diagnostics, null, 2));
      addLog({ level: 'info', message: 'Launch diagnostics copied to clipboard' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not copy launch diagnostics', context: { error: message } });
      await showMessage({ title: 'Copy Diagnostics Failed', message, kind: 'error' });
    }
  };

  const handleOpenGameFolder = async () => {
    setIsQuickActionBusy(true);
    try {
      await openGameFolder(await getActiveGameDirectory());
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      await showMessage({ title: 'Could Not Open Game Folder', message, kind: 'error' });
    } finally {
      setIsQuickActionBusy(false);
    }
  };

  const handleOpenLatestLog = async () => {
    setIsQuickActionBusy(true);
    try {
      await openLatestLog(await getActiveGameDirectory());
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      await showMessage({ title: 'Could Not Open Latest Log', message, kind: 'error' });
    } finally {
      setIsQuickActionBusy(false);
    }
  };

  const handleCopyCrashReport = async () => {
    setIsQuickActionBusy(true);
    try {
      const report = await getLatestCrashReport(await getActiveGameDirectory());
      if (!report) {
        await showMessage({ title: 'No Crash Report', message: 'No Minecraft crash report was found for this profile.', kind: 'info' });
        return;
      }
      await navigator.clipboard.writeText(report);
      addLog({ level: 'info', message: 'Latest Minecraft crash report copied to clipboard' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      await showMessage({ title: 'Could Not Copy Crash Report', message, kind: 'error' });
    } finally {
      setIsQuickActionBusy(false);
    }
  };

  const handleOpenVersionsFolder = async () => {
    try {
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const gameDir = getVersionedGameDirectory(
        baseDirectory,
        getMinecraftVersion(selectedVersionId || FEATURED_VERSION_ID),
      );
      await openVersionsFolder(gameDir);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not open Minecraft versions folder', context: { error: message } });
      showMessage({ title: 'Could Not Open Versions Folder', message, kind: 'error' });
    }
  };

  const handleMicrosoftAuth = async () => {
    setIsAuthenticatingMicrosoft(true);
    try {
      const account = await authenticateMicrosoft();
      addAccount(account);
      setActiveAccount(account.id);
      if (activeProfile?.accountId) updateProfile(activeProfile.id, { accountId: account.id });
      closeSelectors(true);
      addLog({ level: 'info', message: `Signed in to Minecraft as ${account.username}` });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Microsoft sign-in failed', context: { error: message } });
      await showMessage({ title: 'Microsoft Sign-In Failed', message, kind: 'error' });
    } finally {
      setIsAuthenticatingMicrosoft(false);
    }
  };

  const handleOfflineAuth = async () => {
    if (!offlineUsername.trim()) return;
    try {
      const account = await authenticateOffline(offlineUsername.trim());
      addAccount(account);
      setActiveAccount(account.id);
      if (activeProfile?.accountId) updateProfile(activeProfile.id, { accountId: account.id });
      setOfflineUsername('');
      addLog({ level: 'info', message: `Signed in as ${account.username} (Offline)` });
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Offline authentication failed';
      addLog({ level: 'error', message: 'Offline auth failed', context: { error: message } });
      showMessage({ title: 'Authentication Failed', message, kind: 'error' });
    }
    closeSelectors(true);
  };

  const handleRecommendedFabricSetup = async (minecraftVersion: string) => {
    if (recommendedSetupVersion !== null) return;
    setRecommendedSetupVersion(minecraftVersion);
    try {
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const profile = await ensureHtrFabricProfile(baseDirectory, minecraftVersion);
      setSelectedVersion(profile.versionId);
      if (activeProfile) updateProfile(activeProfile.id, { versionId: profile.versionId });
      closeSelectors(true);
      addLog({
        level: 'info',
        message: `Prepared recommended Fabric profile for Minecraft ${minecraftVersion}`,
        context: {
          gameDir: profile.gameDirectory,
          versionId: profile.versionId,
          loaderVersion: profile.loaderVersion,
          loaderInstalled: profile.installed,
        },
      });
      setActiveTab('find-mods');
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({
        level: 'error',
        message: `Could not prepare Fabric for Minecraft ${minecraftVersion}`,
        context: { error: message },
      });
      showMessage({ title: 'Fabric Setup Failed', message, kind: 'error' });
    } finally {
      setRecommendedSetupVersion(null);
    }
  };

  React.useEffect(() => {
    if (!isTauri()) return;
    if (useVersionStore.getState().versions.length === 0) void fetchVersions();
    // [FIXED] Re-read persisted state so React StrictMode's second effect pass cannot create a duplicate default profile.
    if (useProfileStore.getState().profiles.length === 0) {
      const profile = createProfile({
        name: 'Default',
        versionId: 'latest-release',
        gameDir: '',
        javaArgs: '',
        memory: settings.game.defaultMemory,
        resourcePacks: [],
        isDefault: true,
      });
      setActiveProfile(profile.id);
    }
  }, [createProfile, fetchVersions, setActiveProfile, settings.game.defaultMemory]);

  // [FIXED] Reflect profile changes made on the Profiles page when returning to Play.
  React.useEffect(() => {
    if (selectedVersionId && storedSelectedVersionId !== selectedVersionId) {
      setSelectedVersion(selectedVersionId);
    }
  }, [selectedVersionId, setSelectedVersion, storedSelectedVersionId]);

  return (
    <div className="play-screen max-w-7xl mx-auto space-y-5 animate-in">
      {isLaunching && launchProgress && createPortal(
        <div className="launch-experience-overlay" role="status" aria-live="polite">
          <div className="launch-experience-card">
            <div
              className={`launch-experience-ring ${launchProgress.stage === 'Game started!' ? 'launch-experience-ring--success' : ''}`}
              role="progressbar"
              aria-label="Minecraft launch progress"
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={launchProgress.progress}
              aria-valuetext={`${launchProgress.stage}, ${launchProgress.progress}%`}
            >
              <svg viewBox="0 0 112 112" aria-hidden="true">
                <circle className="launch-ring-track" cx="56" cy="56" r="48" />
                <circle
                  className="launch-ring-value"
                  cx="56"
                  cy="56"
                  r="48"
                  style={{ strokeDashoffset: 301.59 * (1 - Math.min(100, Math.max(0, launchProgress.progress)) / 100) }}
                />
              </svg>
              <TypingWordmark className="launch-ring-wordmark" reducedMotion={settings.reduceMotion} />
            </div>
            <p className="launch-experience-brand">.GG/HTRDX</p>
            <h2 className="launch-experience-title">
              {launchProgress.stage === 'Game started!' ? 'You’re all set' : 'Getting your world ready'}
            </h2>
            <p key={launchProgress.stage} className="launch-experience-stage">{launchProgress.stage}</p>
            <span className="launch-experience-percent">{launchProgress.progress}%</span>
            {launchProgress.stage !== 'Game started!' && (
              <button
                type="button"
                onClick={() => void handleCancelLaunch()}
                disabled={launchProgress.stage === 'Cancelling launch...'}
                className="launch-experience-cancel"
              >
                {launchProgress.stage === 'Cancelling launch...' ? 'Cancelling…' : 'Cancel launch'}
              </button>
            )}
          </div>
        </div>,
        document.body
      )}
      <section
        className="play-home-hero relative isolate overflow-hidden rounded-xl p-6 sm:p-9"
        style={releaseArtUrl ? { backgroundImage: `url("${releaseArtUrl}")`, backgroundPosition: 'center', backgroundSize: 'cover' } : undefined}
      >
        <div className="play-home-hero__overlay absolute inset-0" aria-hidden="true" />
        <div className="relative z-10 max-w-xl">
          <p className="play-section-label">Selected profile</p>
          <h1 className="mt-3 text-3xl font-semibold leading-tight sm:text-5xl">
            {activeProfile?.name || '1.21.11 Fabric'}
          </h1>
          <p className="mt-2 text-body text-text-muted">Minecraft 1.21.11 · Fabric</p>
          <div className="mt-6 flex items-center gap-2">
            <button
              type="button"
              data-launch-game
              className="btn-primary h-12 px-7"
              onClick={() => void handleLaunch()}
              disabled={isLaunching || isGameRunning}
            >
              <Play className="mr-2 h-4 w-4" />
              {isLaunching ? 'Launching…' : isGameRunning ? 'Running' : 'Launch'}
            </button>
            <button
              type="button"
              className="btn-icon h-12 w-12"
              aria-label="Open profile settings"
              title="Profile settings"
              onClick={() => {
                if (activeProfile) setActiveProfile(activeProfile.id);
                setActiveTab('profiles');
              }}
            >
              <SettingsIcon className="h-5 w-5" />
            </button>
          </div>
        </div>
      </section>

      <section aria-labelledby="profile-cards-heading" className="space-y-3">
        <h2 id="profile-cards-heading" className="play-section-label">Profiles</h2>
        <div className="play-profile-card-row">
          {profiles.map((profile) => (
            <button
              type="button"
              key={profile.id}
              className={`play-profile-card ${profile.id === activeProfileId ? 'play-profile-card--selected' : ''}`}
              onClick={() => setActiveProfile(profile.id)}
            >
              <span className="play-profile-card__art" aria-hidden="true" />
              <span className="min-w-0">
                <span className="block truncate text-body font-semibold">{profile.name}</span>
                <span className="block text-caption text-text-muted">Minecraft 1.21.11 · Fabric</span>
              </span>
            </button>
          ))}
          <button
            type="button"
            className="play-profile-card play-profile-card--add"
            onClick={() => setActiveTab('profiles')}
            aria-label="Create profile"
          >
            <Plus className="h-5 w-5" />
            <span className="text-caption font-semibold">Create profile</span>
          </button>
        </div>
      </section>

      <div className="play-dashboard-grid hidden" aria-hidden="true">
        <div className="play-primary-column space-y-4">
          <div className="play-selectors grid gap-4">
            <div className="glass-surface relative min-w-0 rounded-lg p-4">
              <div className="min-w-0">
            <h2 className="play-section-label">Account</h2>

            <AnchoredPopover
              id="play-account-menu"
              label="Choose an account"
              anchor={accountSelectorRef.current}
              open={showAccountMenu}
              onClose={() => closeSelectors()}
              width={500}
              className="overflow-y-auto p-4"
            >
              <>
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-medium">Choose an account</h3>
                  <button type="button" className="btn-ghost btn-icon" onClick={() => closeSelectors()} aria-label="Close account selector">
                    <X className="h-4 w-4" />
                  </button>
                </div>
                <button
                  data-popover-item="true"
                  onClick={handleMicrosoftAuth}
                  disabled={isAuthenticatingMicrosoft}
                  className="btn-secondary w-full justify-center gap-3 py-3"
                >
                  <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-600">
                    <MicrosoftMark className="h-5 w-5" />
                  </div>
                  {isAuthenticatingMicrosoft && <Loader2 className="h-4 w-4 animate-spin" />}
                  <span>{isAuthenticatingMicrosoft ? 'Waiting for Microsoft sign-in...' : 'Sign in with Microsoft'}</span>
                </button>

                <div className="relative">
                  <div className="absolute inset-0 flex items-center">
                    <div className="w-full border-t border-border" />
                  </div>
                  <div className="relative flex justify-center text-caption text-text-subtle">
                    <span className="bg-surface px-2">or</span>
                  </div>
                </div>

                <section className="mb-3 space-y-2 rounded-lg border border-border p-3">
                  <div>
                    <p className="text-caption font-medium text-text-muted">HTR Client versions</p>
                    <p className="text-caption text-text-subtle">Each version uses its own Fabric profile and game folder.</p>
                  </div>
                  {HTR_CLIENT_VERSIONS.map(({ minecraftVersion, loaderVersion }) => {
                    const versionId = `fabric-loader-${loaderVersion}-${minecraftVersion}`;
                    return (
                      <button
                        key={minecraftVersion}
                        type="button"
                        data-popover-item="true"
                        onClick={() => handleSelectVersion(versionId)}
                        className={`w-full rounded-lg p-3 text-left transition-colors ${
                          selectedVersionId === versionId
                            ? 'border border-primary/30 bg-primary/10'
                            : 'hover:bg-surface-elevated'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-3">
                          <div>
                            <span className="badge-primary">HTR Client</span>
                            <span className="ml-2 font-mono text-body">Minecraft {minecraftVersion}</span>
                          </div>
                          {selectedVersionId === versionId && <CheckCircle className="h-5 w-5 shrink-0 text-primary" />}
                        </div>
                      </button>
                    );
                  })}
                </section>

                <div className="space-y-3">
                  <label htmlFor="offline-username" className="label">Offline Username</label>
                  <input
                    id="offline-username"
                    type="text"
                    value={offlineUsername}
                    onChange={(e) => setOfflineUsername(e.target.value)}
                    placeholder="Enter username for offline play"
                    className="input"
                    onKeyDown={(e) => e.key === 'Enter' && handleOfflineAuth()}
                  />
                  <button
                    data-popover-item="true"
                    onClick={handleOfflineAuth}
                    disabled={!offlineUsername.trim()}
                    className="btn-secondary w-full justify-center"
                  >
                    Play Offline
                  </button>
                </div>

                {accounts.length > 0 && (
                  <div className="pt-4 border-t border-border space-y-2">
                    <p className="text-caption text-text-muted">Signed in accounts:</p>
                    {accounts.map((account) => (
                      <button
                        key={account.id}
                        data-popover-item="true"
                        onClick={() => handleSelectAccount(account.id)}
                        className={`w-full flex items-center justify-between p-3 rounded-lg transition-colors ${
                          account.id === activeAccount?.id
                            ? 'bg-primary/10 border border-primary/30'
                            : 'hover:bg-surface-elevated'
                        }`}
                      >
                        <div className="flex items-center gap-3">
                          <MinecraftSkinHead account={account} size={32} />
                          <div className="min-w-0">
                            <p className="truncate font-medium" title={account.username}>{account.username}</p>
                            {account.type === 'microsoft' ? (
                              <span className="inline-flex items-center gap-1 text-caption text-text-muted" aria-label="Microsoft account" title="Microsoft account">
                                <MicrosoftMark className="h-4 w-4" />
                              </span>
                            ) : (
                              <p className="text-caption text-text-muted capitalize">{account.type}</p>
                            )}
                          </div>
                        </div>
                        {account.id === activeAccount?.id && <CheckCircle className="h-5 w-5 text-primary" />}
                      </button>
                    ))}
                  </div>
                )}
                <button
                  type="button"
                  data-popover-item="true"
                  className="btn-ghost w-full justify-start px-2"
                  onClick={() => {
                    closeSelectors();
                    setActiveTab('accounts');
                  }}
                >
                  Manage accounts
                </button>
              </>
            </AnchoredPopover>

            <button
                type="button"
                id="play-account-selector"
                ref={accountSelectorRef}
                onClick={() => {
                  if (activeAccount) {
                    const shouldOpen = !showAccountMenu;
                    closeSelectors();
                    setActivePopover(shouldOpen ? 'play-account' : null);
                  } else {
                    requestAddAccountDialog();
                    setActiveTab('accounts');
                  }
                }}
                aria-expanded={showAccountMenu}
                aria-controls="play-account-menu"
                aria-label={activeAccount ? `Manage account ${activeAccount.username}` : 'Add account'}
                className={`w-full text-left flex items-center gap-3 rounded-md px-3 py-3 transition-all duration-fast hover:-translate-y-px focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                activeAccount ? 'bg-surface-elevated hover:bg-surface' : 'bg-warning-muted'
              }`}>
                {activeAccount
                  ? <MinecraftSkinHead account={activeAccount} size={32} />
                  : <User className="h-6 w-6 text-primary" aria-hidden="true" />}
                <div className="flex-1 min-w-0">
                  <p className="font-medium break-words">{activeAccount?.username || 'No account selected'}</p>
                  <p className="text-caption text-text-muted capitalize">{activeAccount?.type || 'Click to add account'}</p>
                </div>
                {activeAccount && activeAccount.accessToken && activeAccount.expiresAt && activeAccount.expiresAt < Date.now() + 3600000 && (
                  <AlertCircle className="h-5 w-5 text-warning" aria-label="Token expiring soon" />
                )}
              </button>
          </div>

            </div>
          <div className="glass-surface relative min-w-0 rounded-lg p-4">
            <div className="min-w-0">
              <div className="min-w-0">
              <h2 className="play-section-label">Version</h2>

            <AnchoredPopover
              id="play-version-menu"
              label="Choose a Minecraft version"
              anchor={versionSelectorRef.current}
              open={showVersionMenu}
              onClose={() => closeSelectors()}
              width={520}
              align="center"
              className="overflow-y-auto p-4"
            >
              <>
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-medium">Choose a Minecraft version</h3>
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      className="btn-ghost btn-icon"
                      onClick={() => void handleOpenVersionsFolder()}
                      aria-label="Open Minecraft versions folder"
                      title="Open Minecraft versions folder to add custom profiles"
                    >
                      <FolderOpen className="h-4 w-4" />
                    </button>
                    <button type="button" className="btn-ghost btn-icon" onClick={() => closeSelectors()} aria-label="Close version selector">
                      <X className="h-4 w-4" />
                    </button>
                  </div>
                </div>
                <section className="space-y-2 rounded-lg border border-primary/20 p-3">
                  <div>
                    <p className="text-caption font-medium text-text-muted">Recommended for HTR Client</p>
                    <p className="text-caption text-text-subtle">
                      Install a stable Fabric Loader profile, then choose which HTR Client jar to install.
                    </p>
                  </div>
                  {HTR_CLIENT_VERSIONS.map(({ minecraftVersion, javaVersion }) => (
                    <button
                      key={minecraftVersion}
                      type="button"
                      data-popover-item="true"
                      onClick={() => void handleRecommendedFabricSetup(minecraftVersion)}
                      disabled={recommendedSetupVersion !== null}
                      aria-busy={recommendedSetupVersion === minecraftVersion}
                      className="w-full rounded-lg border border-primary/20 bg-primary/5 p-3 text-left transition-colors hover:bg-primary/10 disabled:opacity-60"
                    >
                      <div className="flex items-center justify-between gap-3">
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="badge-primary">Recommended</span>
                            <span className="font-mono text-body">Minecraft {minecraftVersion}</span>
                          </div>
                          <p className="mt-1 text-caption text-text-muted">
                            Stable Fabric Loader · Java {javaVersion}
                          </p>
                        </div>
                        {recommendedSetupVersion === minecraftVersion
                          ? <Loader2 className="h-5 w-5 shrink-0 animate-spin text-primary" />
                          : <span className="text-small text-primary">Install + Find Mods</span>}
                      </div>
                    </button>
                  ))}
                </section>

                <div className="max-h-64 overflow-y-auto space-y-1">
                    <div className="flex items-center justify-between gap-3">
                      <p className="text-caption font-medium text-text-muted">Installed Fabric profiles</p>
                      <button
                        type="button"
                        onClick={() => void refreshLocalVersions()}
                        disabled={isLoadingLocalVersions}
                        className="btn-secondary flex items-center gap-1.5 px-2 py-1 text-caption"
                        aria-label="Refresh installed Minecraft versions"
                      >
                        <RefreshCw className={`h-3.5 w-3.5 ${isLoadingLocalVersions ? 'animate-spin' : ''}`} />
                        Refresh
                      </button>
                    </div>
                    {isLoadingLocalVersions ? (
                      <div className="flex items-center gap-2 py-2 text-caption text-text-muted">
                        <Loader2 className="h-4 w-4 animate-spin" />
                        Checking versions folder…
                      </div>
                    ) : visibleLocalVersions.length > 0 ? (
                      <div className="space-y-1">
                        {visibleLocalVersions.map((versionId) => (
                          <button
                            key={versionId}
                            type="button"
                            data-popover-item="true"
                            onClick={() => handleSelectVersion(versionId)}
                            className={`w-full rounded-lg p-3 text-left transition-colors ${
                              selectedVersionId === versionId
                                ? 'border border-primary/30 bg-primary/10'
                                : 'hover:bg-surface-elevated'
                            }`}
                          >
                            <div className="flex items-center justify-between gap-3">
                              <div className="min-w-0">
                                <span className="badge-primary">Installed profile</span>
                                <span className="ml-2 break-all font-mono text-body">{versionId}</span>
                              </div>
                              {selectedVersionId === versionId && <CheckCircle className="h-5 w-5 shrink-0 text-primary" />}
                            </div>
                          </button>
                        ))}
                      </div>
                    ) : (
                      <p className="py-2 text-caption text-text-subtle">
                        No compatible Fabric profiles are installed. Use the recommended profile above to set up Minecraft 1.21.11.
                      </p>
                    )}
                </div>
              </>
            </AnchoredPopover>

            <button
                type="button"
                id="play-version-selector"
                ref={versionSelectorRef}
                onClick={() => {
                  handleToggleVersionMenu();
                }}
                aria-expanded={showVersionMenu}
                aria-controls="play-version-menu"
                aria-label={selectedVersionId ? 'Change selected Minecraft version' : 'Click to select version'}
                className={`w-full text-left flex items-center gap-3 rounded-md px-3 py-3 transition-all duration-fast hover:-translate-y-px focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                selectedVersionId ? 'bg-surface-elevated' : 'bg-warning-muted'
              }`}>
                <div className="flex h-9 w-9 items-center justify-center rounded-md bg-primary-muted text-primary">
                  <Cube className="h-4 w-4" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-medium break-words">
                    {selectedMinecraftVersion
                      ? `Minecraft ${selectedMinecraftVersion}`
                      : 'No version selected'}
                  </p>
                  <p className="text-caption text-text-muted">
                    {selectedVersionId ? 'Fabric Loader profile' : 'Click to select a Fabric profile'}
                  </p>
                </div>
                <ChevronDown className="h-4 w-4 shrink-0 text-text-muted" aria-hidden="true" />
              </button>
          </div>

            </div>
          </div>
          <div className="glass-surface relative min-w-0 rounded-lg p-4">
            <div className="min-w-0">
              <div className="min-w-0">
            <h2 className="play-section-label">Profile</h2>

            <AnchoredPopover
              id="play-profile-menu"
              label="Choose a profile"
              anchor={profileSelectorRef.current}
              open={showProfileMenu}
              onClose={() => closeSelectors()}
              width={360}
              align="right"
              className="overflow-y-auto p-4"
            >
              <>
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-medium">Choose a profile</h3>
                  <button type="button" className="btn-ghost btn-icon" onClick={() => closeSelectors()} aria-label="Close profile selector">
                    <X className="h-4 w-4" />
                  </button>
                </div>
                <div className="space-y-4">
                  {profiles.map((profile) => (
                    <button
                      key={profile.id}
                      data-popover-item="true"
                      onClick={() => {
                        setActiveProfile(profile.id);
                        setSelectedVersion(profile.versionId);
                        setLaunchError(null);
                        closeSelectors();
                      }}
                      className={`w-full text-left rounded-md border border-transparent p-3 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                        profile.id === activeProfileId ? 'bg-primary/10 border border-primary/30' : 'hover:bg-surface-elevated'
                      }`}
                    >
                      <div className="flex items-center justify-between">
                        <div className="min-w-0">
                          <p className="truncate font-medium" title={profile.name}>
                            {profile.name} {profile.isDefault && <span className="badge-primary text-xs ml-2">Default</span>}
                          </p>
                          <p className="text-caption text-text-muted">{profile.memory.max}MB max RAM</p>
                        </div>
                        {profile.id === activeProfileId && <CheckCircle className="h-5 w-5 text-primary" />}
                      </div>
                    </button>
                  ))}
                  <button
                    data-popover-item="true"
                    onClick={() => {
                      const profile = createProfile({
                        name: `Profile ${profiles.length + 1}`,
                        versionId: 'latest-release',
                        gameDir: '',
                        javaArgs: '',
                        memory: settings.game.defaultMemory,
                        resourcePacks: [],
                        isDefault: false,
                      });
                      setActiveProfile(profile.id);
                      closeSelectors();
                    }}
                    className="btn-secondary w-full justify-center"
                  >
                    <Plus className="h-4 w-4 mr-1" />
                    Create New Profile
                  </button>
                </div>
              </>
            </AnchoredPopover>

            {activeProfile && (
              <button
                type="button"
                id="play-profile-selector"
                ref={profileSelectorRef}
                onClick={() => {
                  const shouldOpen = !showProfileMenu;
                  closeSelectors();
                  setActivePopover(shouldOpen ? 'play-profile' : null);
                }}
                aria-expanded={showProfileMenu}
                aria-controls="play-profile-menu"
                aria-label={`Change profile. Current profile: ${activeProfile.name}`}
                className="flex w-full items-center gap-3 rounded-md bg-surface-elevated px-3 py-2 text-left transition-colors hover:bg-border focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
              >
                <div className="flex h-9 w-9 items-center justify-center rounded-md bg-primary-muted text-primary">
                  <Cube className="h-4 w-4" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-medium truncate">{activeProfile.name}</p>
                  <p className="text-caption text-text-muted">{activeProfile.memory.max}MB max RAM</p>
                </div>
                <ChevronDown className="h-4 w-4 shrink-0 text-text-muted" aria-hidden="true" />
              </button>
            )}

            {!activeProfile && (
              <button
                type="button"
                id="play-profile-selector"
                ref={profileSelectorRef}
                onClick={() => {
                  const shouldOpen = !showProfileMenu;
                  closeSelectors();
                  setActivePopover(shouldOpen ? 'play-profile' : null);
                }}
                aria-expanded={showProfileMenu}
                aria-controls="play-profile-menu"
                className="flex w-full items-center gap-3 rounded-md bg-warning-muted px-3 py-3 text-left transition-all duration-fast hover:-translate-y-px focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
              >
                <div className="flex h-9 w-9 items-center justify-center rounded-md bg-surface text-warning">
                  <AlertCircle className="h-6 w-6" />
                </div>
                <div>
                  <p className="font-medium">No profile selected</p>
                  <p className="text-caption text-text-muted">Click to create or select a profile</p>
                </div>
                <ChevronDown className="ml-auto h-4 w-4 shrink-0 text-text-muted" aria-hidden="true" />
              </button>
            )}
          </div>
              </div>
            </div>

          </div>

          <section className="glass-surface space-y-3 rounded-lg p-4" aria-label="Launch controls">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="flex items-center gap-2 text-caption text-text-muted" role="status" aria-live="polite">
                <span className={`h-2 w-2 rounded-full ${canLaunch && !isLaunching ? 'bg-success' : 'bg-text-subtle'}`} aria-hidden="true" />
                {isLaunching
                  ? launchProgress?.stage || 'Launching...'
                  : isGameRunning
                    ? 'Minecraft is running'
                    : canLaunch
                    ? 'Ready to launch'
                    : !activeAccount
                      ? 'Add an account to play'
                      : !selectedVersionId
                        ? 'Select a version to play'
                        : 'Preparing the selected version'}
              </p>
              <div className="flex w-full gap-2 sm:w-auto sm:flex-1">
                <button
                  type="button"
                  onClick={handleLaunch}
                  disabled={isLaunching || isGameRunning || !canLaunch}
                  data-launch-game
                  className={[
                    'btn-primary launch-button min-h-12 flex-1 justify-center gap-2 rounded-xl px-6 py-3 text-body',
                    isLaunching ? 'launch-button--active' : '',
                    launchProgress?.stage === 'Game started!' ? 'launch-button--success' : '',
                  ].filter(Boolean).join(' ')}
                >
                  {launchProgress?.stage === 'Game started!' ? (
                    <CheckCircle className="h-5 w-5" />
                  ) : isLaunching ? (
                    <Loader2 className="h-5 w-5 animate-spin" />
                  ) : isGameRunning ? (
                    <CheckCircle className="h-5 w-5" />
                  ) : (
                    <Play className="h-5 w-5" />
                  )}
                  <span>{isLaunching ? 'Launching...' : isGameRunning ? 'Running' : 'Play'}</span>
                </button>
                {isGameRunning && !isLaunching && (
                  <button
                    type="button"
                    onClick={() => void handleStopGame()}
                    disabled={isStoppingGame}
                    className="btn-secondary h-12 shrink-0 text-danger"
                    aria-label="Stop Minecraft"
                  >
                    {isStoppingGame ? <Loader2 className="h-4 w-4 animate-spin" /> : <X className="h-4 w-4" />}
                    <span className="ml-2">{isStoppingGame ? 'Stopping…' : 'Stop'}</span>
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => setActiveTab('settings')}
                  className="btn-secondary btn-icon h-12 w-12 shrink-0"
                  aria-label="Open launch settings"
                  title="Launch settings"
                >
                  <SettingsIcon className="h-5 w-5" />
                </button>
                {isLaunching && launchProgress?.stage !== 'Game started!' && (
                  <button
                    type="button"
                    onClick={() => void handleCancelLaunch()}
                    disabled={launchProgress?.stage === 'Cancelling launch...'}
                    className="btn-secondary btn-icon h-12 w-12 shrink-0 text-danger hover:bg-danger-muted"
                    aria-label="Cancel game launch"
                    title="Cancel game launch"
                  >
                    {launchProgress?.stage === 'Cancelling launch...'
                      ? <Loader2 className="h-5 w-5 animate-spin" />
                      : <X className="h-5 w-5" />}
                  </button>
                )}
              </div>
            </div>
            {launchProgress && (
              <div className="launch-progress space-y-2" role="status" aria-live="polite">
                <div className="flex items-center justify-between text-small">
                  <span>{launchProgress.stage}</span>
                  <span>{launchProgress.progress}%</span>
                </div>
                <div
                  className="launch-progress-track h-2 overflow-hidden rounded-full"
                  role="progressbar"
                  aria-label="Game launch progress"
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-valuenow={launchProgress.progress}
                >
                  <div className="launch-progress-fill h-full" style={{ width: `${launchProgress.progress}%` }} />
                </div>
              </div>
            )}
            {launchError && (
              <div className="rounded-md border border-danger/50 bg-danger-muted p-3" role="alert">
                <div className="flex items-start gap-3">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-danger" aria-hidden="true" />
                  <div className="min-w-0 flex-1">
                    <p className="font-medium text-text">Launch failed</p>
                    <p className="mt-1 break-words text-caption text-text-muted">{launchError}</p>
                  </div>
                </div>
                <div className="mt-3 flex flex-wrap gap-2">
                  <button type="button" className="btn-secondary px-3 py-1.5 text-caption" onClick={() => setLaunchLogExpanded(true)}>
                    View logs
                  </button>
                  <button type="button" className="btn-secondary px-3 py-1.5 text-caption" onClick={() => void handleCopyFailureDiagnostics()}>
                    Copy diagnostics
                  </button>
                  <button type="button" className="btn-secondary px-3 py-1.5 text-caption" onClick={() => void handleLaunch()}>
                    Retry
                  </button>
                  {skippableLaunchMod && activeProfile && (
                    <button
                      type="button"
                      className="btn-secondary px-3 py-1.5 text-caption"
                      onClick={() => {
                        updateProfile(activeProfile.id, {
                          performancePack: {
                            ...getPerformancePackSettings(activeProfile),
                            mods: {
                              ...getPerformancePackSettings(activeProfile).mods,
                              [skippableLaunchMod.key]: false,
                            },
                          },
                        });
                        setSkippableLaunchMod(null);
                        setLaunchError(null);
                        void handleLaunch();
                      }}
                    >
                      Skip {skippableLaunchMod.name} and continue
                    </button>
                  )}
                  <button type="button" className="btn-ghost px-3 py-1.5 text-caption" onClick={() => setLaunchError(null)}>
                    Close
                  </button>
                </div>
              </div>
            )}
          </section>

          <div className="flex flex-wrap gap-2" aria-label="Game troubleshooting shortcuts">
            <button
              type="button"
              onClick={() => void handleOpenGameFolder()}
              disabled={!selectedVersionId || isQuickActionBusy}
              className="btn-secondary text-caption"
            >
              <FolderOpen className="mr-2 h-4 w-4" />
              Open game folder
            </button>
            <button
              type="button"
              onClick={() => void handleOpenLatestLog()}
              disabled={!selectedVersionId || isQuickActionBusy}
              className="btn-secondary text-caption"
            >
              <FileText className="mr-2 h-4 w-4" />
              View latest log
            </button>
            <button
              type="button"
              onClick={() => void handleCopyCrashReport()}
              disabled={!selectedVersionId || isQuickActionBusy}
              className="btn-secondary text-caption"
            >
              <Copy className="mr-2 h-4 w-4" />
              Copy crash report
            </button>
          </div>

          {enabledPacks.length > 0 && (
            <div className="glass-surface rounded-lg p-4">
              <h2 className="text-title font-semibold mb-3">Active texture packs</h2>
              <div className="flex flex-wrap gap-2">
                {enabledPacks.map((pack) => (
                  <div key={pack.id} className="flex max-w-full items-center gap-2 rounded-md border border-border px-2.5 py-1 text-small text-text-muted">
                    <Image className="h-3.5 w-3.5" />
                    <span className="truncate">{pack.name}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>


      </div>


    </div>
  );
}