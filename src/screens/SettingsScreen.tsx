import { useCallback, useEffect, useState } from 'react';
import { useAppStore } from '../stores/appStore';
import { useProfileStore } from '../stores/appStore';
import { useVersionStore } from '../stores/appStore';
import { detectJava21, getMinecraftDirectory, getSystemInfo, regenerateLauncherThemePack, selectDirectory, showMessage, saveFile, selectFile, readFileText, writeFileText } from '../tauri-commands';
import { Save, Loader2, FolderOpen, Trash2, RefreshCw, Download, Upload, CheckCircle, Copy } from 'lucide-react';
import type { AppSettings } from '../types';
import { normalizeTheme, themeOptions } from '../lib/themes';
import { isTauri } from '@tauri-apps/api/core';
import type { SystemInfo } from '../tauri-commands';
import { AnchoredSelect } from '../components/AnchoredSelect';
import { createHtrThemeConfig } from '../lib/themes';

const isAppSettings = (value: unknown): value is AppSettings => {
  if (!value || typeof value !== 'object') return false;
  const settings = value as Record<string, unknown>;
  const game = settings.game as Record<string, unknown> | undefined;
  const music = settings.music as Record<string, unknown> | undefined;
  const window = settings.window as Record<string, unknown> | undefined;
  const background = settings.background as Record<string, unknown> | undefined;
  const memory = game?.defaultMemory as Record<string, unknown> | undefined;
  const isHexColor = (color: unknown): color is string =>
    typeof color === 'string' && /^#[0-9a-f]{6}$/i.test(color);
  return (
    normalizeTheme(settings.theme) !== null &&
    (settings.reduceMotion === undefined || typeof settings.reduceMotion === 'boolean') &&
    (settings.uiScale === undefined ||
      (typeof settings.uiScale === 'number' && settings.uiScale >= 90 && settings.uiScale <= 125)) &&
    (settings.density === undefined ||
      settings.density === 'comfortable' || settings.density === 'compact') &&
    (settings.glassIntensity === undefined ||
      settings.glassIntensity === 'low' ||
      settings.glassIntensity === 'medium' ||
      settings.glassIntensity === 'high') &&
    (settings.solidMode === undefined || typeof settings.solidMode === 'boolean') &&
    (settings.animatedBackground === undefined || typeof settings.animatedBackground === 'boolean') &&
    (settings.backgroundIntensity === undefined ||
      (typeof settings.backgroundIntensity === 'number' && settings.backgroundIntensity >= 0 && settings.backgroundIntensity <= 100)) &&
    (settings.backgroundSpeed === undefined ||
      (typeof settings.backgroundSpeed === 'number' && settings.backgroundSpeed >= 0 && settings.backgroundSpeed <= 100)) &&
    (settings.lowPowerMode === undefined || typeof settings.lowPowerMode === 'boolean') &&
    (settings.showStartupAnimation === undefined || typeof settings.showStartupAnimation === 'boolean') &&
    (settings.discordRichPresenceEnabled === undefined || typeof settings.discordRichPresenceEnabled === 'boolean') &&
    (settings.newsFeedUrl === undefined || typeof settings.newsFeedUrl === 'string') &&
    !!background && ['theme', 'image', 'black', 'custom'].includes(String(background.type)) &&
    typeof background.value === 'string' &&
    (background.type !== 'custom' || (isHexColor(background.startColor) && isHexColor(background.endColor))) &&
    (background.middleColor === undefined || isHexColor(background.middleColor)) &&
    (background.angle === undefined ||
      (typeof background.angle === 'number' && background.angle >= 0 && background.angle <= 360)) &&
    !!music && typeof music.enabled === 'boolean' && typeof music.volume === 'number' &&
    (music.showPlayer === undefined || typeof music.showPlayer === 'boolean') &&
    typeof music.trackId === 'string' && typeof music.autoPauseOnLaunch === 'boolean' &&
    typeof music.autoPauseOnHidden === 'boolean' &&
    !!game && typeof game.javaPath === 'string' && typeof game.customJvmArgs === 'string' &&
    typeof game.gameDirectory === 'string' && !!memory &&
    typeof memory.min === 'number' && typeof memory.max === 'number' &&
    (game.performanceProfile === undefined ||
      game.performanceProfile === 'balanced' ||
      game.performanceProfile === 'max-fps' ||
      game.performanceProfile === 'low-end') &&
    (game.applyLauncherTheme === undefined || typeof game.applyLauncherTheme === 'boolean') &&
    !!window && typeof window.width === 'number' && typeof window.height === 'number' &&
    typeof window.isMaximized === 'boolean' &&
    (window.afterLaunch === undefined ||
      window.afterLaunch === 'stay' ||
      window.afterLaunch === 'minimize' ||
      window.afterLaunch === 'tray' ||
      window.afterLaunch === 'close') &&
    (window.reopenOnGameExit === undefined || typeof window.reopenOnGameExit === 'boolean')
  );
};

const normalizeJavaPath = (path: string) => {
  const withoutExtendedPrefix = path.replace(/^\\\\\?\\/, '');
  return /^[a-z]:[\\/]/i.test(withoutExtendedPrefix)
    ? withoutExtendedPrefix.replace(/\//g, '\\').toLowerCase()
    : withoutExtendedPrefix;
};

export function SettingsScreen() {
  const {
    settings,
    updateSettings,
    addLog,
    logs,
    clearLogs,
    pendingSettingsSection,
    setPendingSettingsSection,
    setOnboardingStep,
  } = useAppStore();
  const { profiles, activeProfileId, updateProfile } = useProfileStore();
  const { selectedVersionId } = useVersionStore();
  const activeProfile = profiles.find((profile) => profile.id === activeProfileId);
  const [javaPaths, setJavaPaths] = useState<string[]>([]);
  const [isDetectingJava, setIsDetectingJava] = useState(false);
  const [javaDetectionError, setJavaDetectionError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);
  const [settingsSaved, setSettingsSaved] = useState(false);
  const [systemInfo, setSystemInfo] = useState<SystemInfo | null>(null);
  const [systemInfoError, setSystemInfoError] = useState<string | null>(null);
  const [isLoadingSystemInfo, setIsLoadingSystemInfo] = useState(false);
  const [isRegeneratingThemePack, setIsRegeneratingThemePack] = useState(false);
  const [newsFeedUrlDraft, setNewsFeedUrlDraft] = useState(settings.newsFeedUrl || '');
  const selectedTheme = themeOptions.find((theme) => theme.id === settings.theme) ?? themeOptions[0];
  const backgroundStart = settings.background.startColor && /^#[0-9a-f]{6}$/i.test(settings.background.startColor)
    ? settings.background.startColor
    : selectedTheme.primaryColor;
  const backgroundEnd = settings.background.endColor && /^#[0-9a-f]{6}$/i.test(settings.background.endColor)
    ? settings.background.endColor
    : selectedTheme.accentColor;
  const backgroundMiddle = settings.background.middleColor && /^#[0-9a-f]{6}$/i.test(settings.background.middleColor)
    ? settings.background.middleColor
    : selectedTheme.accentColor;

  const updateCustomGradient = (color: 'startColor' | 'middleColor' | 'endColor', value: string) => {
    updateSettings({
      background: {
        ...settings.background,
        type: 'custom',
        value: 'custom',
        startColor: backgroundStart,
        middleColor: backgroundMiddle,
        endColor: backgroundEnd,
        angle: settings.background.angle ?? 135,
        [color]: value,
      },
    });
  };

  useEffect(() => {
    if (!settingsSaved) return;
    const timeout = window.setTimeout(() => setSettingsSaved(false), 2500);
    return () => window.clearTimeout(timeout);
  }, [settingsSaved]);

  useEffect(() => {
    setNewsFeedUrlDraft(settings.newsFeedUrl || '');
  }, [settings.newsFeedUrl]);

  useEffect(() => {
    if (!pendingSettingsSection) return;
    requestAnimationFrame(() => {
      document.getElementById(pendingSettingsSection)?.scrollIntoView({
        behavior: settings.reduceMotion ? 'auto' : 'smooth',
        block: 'start',
      });
      setPendingSettingsSection(null);
    });
  }, [pendingSettingsSection, setPendingSettingsSection, settings.reduceMotion]);

  const loadSystemInfo = useCallback(async () => {
    if (!isTauri()) return;
    setIsLoadingSystemInfo(true);
    setSystemInfoError(null);
    try {
      setSystemInfo(await getSystemInfo());
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setSystemInfoError(message);
      addLog({ level: 'error', message: 'Could not detect system resources', context: { error: message } });
    } finally {
      setIsLoadingSystemInfo(false);
    }
  }, [addLog]);

  useEffect(() => {
    void loadSystemInfo();
  }, [loadSystemInfo]);

  const handleSaveNewsFeed = async () => {
    const url = newsFeedUrlDraft.trim();
    if (url) {
      try {
        const parsed = new URL(url);
        if (parsed.protocol !== 'https:' || parsed.username || parsed.password) {
          throw new Error('Use a credential-free HTTPS URL for the announcements feed.');
        }
      } catch (error) {
        await showMessage({
          title: 'Invalid Announcements URL',
          message: error instanceof Error ? error.message : 'Enter a valid HTTPS URL.',
          kind: 'warning',
        });
        return;
      }
    }

    updateSettings({ newsFeedUrl: url });
    addLog({ level: 'info', message: url ? 'Announcements feed saved' : 'Announcements feed cleared' });
    setSettingsSaved(true);
  };

  const handleDetectJava = useCallback(async (showNotFound: boolean) => {
    setIsDetectingJava(true);
    setJavaDetectionError(null);
    try {
      const paths = await detectJava21();
      setJavaPaths(paths);
      const currentPath = useAppStore.getState().settings.game.javaPath;
      const matchingPath = paths.find((path) =>
        normalizeJavaPath(path) === normalizeJavaPath(currentPath),
      );
      if (matchingPath && matchingPath !== currentPath) {
        updateSettings({ game: { ...useAppStore.getState().settings.game, javaPath: matchingPath } });
      } else if (!currentPath && paths.length > 0) {
        updateSettings({ game: { ...useAppStore.getState().settings.game, javaPath: paths[0] } });
      } else if (paths.length === 0 && showNotFound) {
        await showMessage({
          title: 'Java Not Found',
          message: 'No installed Java runtime was detected. The launcher can install the required runtime automatically when you launch a supported profile.',
          kind: 'warning',
        });
      }
      addLog({ level: 'info', message: `Detected ${paths.length} Java installation(s)` });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setJavaDetectionError(message);
      addLog({ level: 'error', message: 'Failed to detect Java', context: { error } });
      if (showNotFound) {
        await showMessage({
          title: 'Java Detection Failed',
          message,
          kind: 'error',
        });
      }
    } finally {
      setIsDetectingJava(false);
    }
  }, [addLog, updateSettings]);

  useEffect(() => {
    void handleDetectJava(false);
  }, [handleDetectJava]);

  const handleSelectGameDir = async () => {
    try {
      const dir = await selectDirectory('Select Minecraft Game Directory');
      if (dir) {
        updateSettings({ game: { ...settings.game, gameDirectory: dir } });
      }
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to select the game directory', context: { error } });
      showMessage({ title: 'Game Directory', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    }
  };

  const handleSave = async () => {
    setIsSaving(true);
    try {
      updateSettings({
        game: { ...settings.game },
      });
      addLog({ level: 'info', message: 'Game settings saved' });
      setSettingsSaved(true);
    } catch (error) {
      setSettingsSaved(false);
      addLog({ level: 'error', message: 'Failed to save settings', context: { error } });
      showMessage({ title: 'Save Failed', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    } finally {
      setIsSaving(false);
    }
  };

  const handleRegenerateThemePack = async () => {
    if (isRegeneratingThemePack) return;
    setIsRegeneratingThemePack(true);
    try {
      if (!isTauri()) throw new Error('Minecraft theme packs are available in the desktop launcher.');
      const versionId = selectedVersionId || activeProfile?.versionId;
      if (!versionId || !/^1\.21\.\d+(?:[-+].*)?$/.test(versionId)) {
        throw new Error('Select an installed Minecraft 1.21.x version before regenerating its theme pack.');
      }
      const gameDir = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const theme = createHtrThemeConfig(
        settings.theme,
        settings.background,
        settings.glassIntensity,
        settings.solidMode,
        settings.reduceMotion,
      );
      await regenerateLauncherThemePack(gameDir, versionId, theme, settings.game.applyLauncherTheme);
      addLog({ level: 'info', message: `Regenerated Minecraft theme pack for ${versionId}` });
      setSettingsSaved(true);
      await showMessage({
        title: 'Theme Pack Updated',
        message: settings.game.applyLauncherTheme
          ? 'The launcher theme pack was regenerated and enabled. It will apply the next time Minecraft launches.'
          : 'The launcher theme pack was regenerated and left disabled because the setting is off.',
        kind: 'info',
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not regenerate Minecraft theme pack', context: { error: message } });
      await showMessage({ title: 'Theme Pack Update Failed', message, kind: 'error' });
    } finally {
      setIsRegeneratingThemePack(false);
    }
  };

  // [FIXED] Reset from one canonical settings value after explicit confirmation.
  const handleResetSettings = () => {
    if (window.confirm('Reset all settings to defaults? This cannot be undone.')) {
      updateSettings({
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
        music: { enabled: true, showPlayer: true, volume: 0.5, trackId: 'default', autoPauseOnLaunch: true, autoPauseOnHidden: true },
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
      });
      addLog({ level: 'info', message: 'Settings reset to defaults' });
    }
  };

  // [FIXED] Export/import use native file dialogs and validate the JSON shape.
  const handleExportConfig = async () => {
    try {
      const path = await saveFile({
        title: 'Export Launcher Settings',
        filters: [{ name: 'JSON', extensions: ['json'] }],
        defaultPath: 'htr-launcher-settings.json',
      });
      if (!path) return;
      await writeFileText(path, JSON.stringify(settings, null, 2));
      addLog({ level: 'info', message: 'Settings exported', context: { path } });
      showMessage({ title: 'Exported', message: 'Launcher settings were exported.', kind: 'info' });
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to export settings', context: { error } });
      showMessage({ title: 'Export Failed', message: String(error), kind: 'error' });
    }
  };

  const handleImportConfig = async () => {
    try {
      const path = await selectFile({
        title: 'Import Launcher Settings',
        filters: [{ name: 'JSON', extensions: ['json'] }],
      });
      if (!path) return;
      const config: unknown = JSON.parse(await readFileText(path));
      if (!isAppSettings(config)) {
        throw new Error('The selected file is not a valid .gg/htrdx settings export.');
      }
      updateSettings({
        ...config,
        theme: normalizeTheme(config.theme) ?? 'midnight',
        reduceMotion: config.reduceMotion ?? false,
        uiScale: config.uiScale ?? 100,
        density: config.density ?? 'comfortable',
        glassIntensity: config.glassIntensity ?? 'medium',
        solidMode: config.solidMode ?? false,
        animatedBackground: config.animatedBackground ?? true,
        backgroundIntensity: config.backgroundIntensity ?? 36,
        backgroundSpeed: config.backgroundSpeed ?? 45,
        lowPowerMode: config.lowPowerMode ?? false,
        showStartupAnimation: config.showStartupAnimation ?? true,
        music: {
          ...config.music,
          showPlayer: config.music.showPlayer ?? true,
        },
        background: {
          ...config.background,
          middleColor: config.background.middleColor ?? backgroundMiddle,
          angle: config.background.angle ?? 135,
        },
        game: {
          ...config.game,
          performanceProfile: config.game.performanceProfile ?? 'balanced',
        },
        window: {
          width: config.window.width,
          height: config.window.height,
          isMaximized: config.window.isMaximized,
          afterLaunch: config.window.afterLaunch ?? 'stay',
          reopenOnGameExit: config.window.reopenOnGameExit ?? false,
        },
      });
      addLog({ level: 'info', message: 'Settings imported', context: { path } });
      showMessage({ title: 'Imported', message: 'Launcher settings were imported.', kind: 'info' });
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to import settings', context: { error } });
      showMessage({ title: 'Import Failed', message: String(error), kind: 'error' });
    }
  };

  return (
    <div className="max-w-4xl mx-auto space-y-6 animate-in">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-heading font-semibold">Settings</h1>
          <p className="text-caption text-text-muted">Appearance, audio, Java, and game configuration.</p>
        </div>
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => setOnboardingStep('welcome')}
            className="btn-secondary text-caption"
          >
            Run setup again
          </button>
          <button onClick={handleResetSettings} className="btn-secondary btn-icon" aria-label="Reset settings to defaults" title="Reset settings">
            <RefreshCw className="h-4 w-4" />
          </button>
          <button onClick={handleExportConfig} className="btn-secondary btn-icon" aria-label="Export settings" title="Export settings">
            <Download className="h-4 w-4" />
          </button>
          <button onClick={handleImportConfig} className="btn-secondary btn-icon" aria-label="Import settings" title="Import settings">
            <Upload className="h-4 w-4" />
          </button>
        </div>
      </div>

      <div className="space-y-6">
        <section id="settings-appearance" className="scroll-mt-6 space-y-5 border-b border-border pb-7 last:border-0 last:pb-0">
          <h2 className="text-title font-semibold">Appearance</h2>

          <div className="space-y-2">
            <label className="label">Theme</label>
            <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5">
              {themeOptions.map((theme) => (
                <button
                  key={theme.id}
                  onClick={() => updateSettings({ theme: theme.id })}
                  type="button"
                  aria-pressed={settings.theme === theme.id}
                  aria-label={`${theme.label} theme`}
                  className={`glass-surface relative rounded-md p-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                    settings.theme === theme.id ? 'border-primary bg-primary/5' : 'border-border hover:border-border-strong'
                  }`}
                >
                  {settings.theme === theme.id && (
                    <div className="absolute top-2 right-2">
                      <CheckCircle className="h-5 w-5 text-primary" />
                    </div>
                  )}
                  <div className="h-20 rounded-lg" style={{ backgroundImage: theme.preview }} />
                  <span className="mt-2 block text-center">{theme.label}</span>
                </button>
              ))}
            </div>
          </div>

          <div className="grid gap-4 md:grid-cols-2">
            <label className="space-y-2">
              <span className="label">Interface scale: {settings.uiScale}%</span>
              <input
                type="range"
                min={90}
                max={125}
                step={5}
                value={settings.uiScale}
                onChange={(event) => updateSettings({ uiScale: Number(event.target.value) })}
                className="w-full accent-primary"
                aria-label="Interface scale"
              />
              <span className="flex justify-between text-small text-text-subtle"><span>90%</span><span>125%</span></span>
            </label>
            <fieldset className="space-y-2">
              <legend className="label">Layout density</legend>
              <div className="flex gap-2">
                {(['comfortable', 'compact'] as const).map((density) => (
                  <button
                    key={density}
                    type="button"
                    aria-pressed={settings.density === density}
                    onClick={() => updateSettings({ density })}
                    className={settings.density === density ? 'btn-primary flex-1 capitalize' : 'btn-secondary flex-1 capitalize'}
                  >
                    {density}
                  </button>
                ))}
              </div>
              <p className="text-caption text-text-muted">Choose more breathing room or fit more controls on screen.</p>
            </fieldset>
          </div>

          <label className="flex cursor-pointer items-start gap-3">
            <input
              type="checkbox"
              checked={settings.reduceMotion}
              onChange={(event) => updateSettings({ reduceMotion: event.target.checked })}
              className="mt-1 h-4 w-4 rounded accent-primary"
            />
            <span>
              <span className="block font-medium">Reduce animations</span>
              <span className="text-caption text-text-muted">Shorten transitions and disable decorative motion.</span>
            </span>
          </label>

          <label className="flex cursor-pointer items-start gap-3">
            <input
              type="checkbox"
              checked={settings.showStartupAnimation}
              onChange={(event) => updateSettings({ showStartupAnimation: event.target.checked })}
              className="mt-1 h-4 w-4 rounded accent-primary"
            />
            <span>
              <span className="block font-medium">Show startup animation</span>
              <span className="text-caption text-text-muted">Play the animated .gg/htrdx wordmark while launcher startup checks finish.</span>
            </span>
          </label>

          <div className="glass-surface grid gap-4 rounded-lg p-4 md:grid-cols-2">
            <label className="space-y-2">
              <span className="label">Glass intensity: {settings.glassIntensity}</span>
              <input
                type="range"
                min={1}
                max={3}
                step={1}
                value={settings.glassIntensity === 'low' ? 1 : settings.glassIntensity === 'high' ? 3 : 2}
                onChange={(event) => updateSettings({
                  glassIntensity: event.target.value === '1' ? 'low' : event.target.value === '3' ? 'high' : 'medium',
                })}
                className="w-full accent-primary"
                aria-label="Glass intensity"
              />
              <span className="flex justify-between text-small text-text-subtle"><span>Low</span><span>Medium</span><span>High</span></span>
            </label>
            <label className="flex cursor-pointer items-start gap-3">
              <input
                type="checkbox"
                checked={settings.solidMode}
                onChange={(event) => updateSettings({ solidMode: event.target.checked })}
                className="mt-1 h-4 w-4 rounded accent-primary"
              />
              <span>
                <span className="block font-medium">Solid mode</span>
                <span className="text-caption text-text-muted">Disable blur for lower-end PCs.</span>
              </span>
            </label>
          </div>

          <div className="glass-surface space-y-4 rounded-lg p-4">
            <label className="flex cursor-pointer items-start gap-3">
              <input
                type="checkbox"
                checked={settings.animatedBackground}
                onChange={(event) => updateSettings({ animatedBackground: event.target.checked })}
                className="mt-1 h-4 w-4 rounded accent-primary"
              />
              <span>
                <span className="block font-medium">Animated background</span>
                <span className="text-caption text-text-muted">Pause automatically while the launcher is inactive.</span>
              </span>
            </label>
            <div className="grid gap-4 md:grid-cols-2">
              <label className="space-y-2">
                <span className="label">Background intensity: {settings.backgroundIntensity}%</span>
                <input
                  type="range"
                  min={0}
                  max={100}
                  step={1}
                  value={settings.backgroundIntensity}
                  onChange={(event) => updateSettings({ backgroundIntensity: Number(event.target.value) })}
                  className="w-full accent-primary"
                  aria-label="Background intensity"
                  disabled={!settings.animatedBackground}
                />
              </label>
              <label className="space-y-2">
                <span className="label">Background speed: {settings.backgroundSpeed}%</span>
                <input
                  type="range"
                  min={0}
                  max={100}
                  step={1}
                  value={settings.backgroundSpeed}
                  onChange={(event) => updateSettings({ backgroundSpeed: Number(event.target.value) })}
                  className="w-full accent-primary"
                  aria-label="Background speed"
                  disabled={!settings.animatedBackground}
                />
              </label>
            </div>
            <label className="flex cursor-pointer items-start gap-3">
              <input
                type="checkbox"
                checked={settings.lowPowerMode}
                onChange={(event) => updateSettings({ lowPowerMode: event.target.checked })}
                className="mt-1 h-4 w-4 rounded accent-primary"
              />
              <span>
                <span className="block font-medium">Low power</span>
                <span className="text-caption text-text-muted">Use a static theme gradient and minimize visual effects.</span>
              </span>
            </label>
          </div>

          <div className="space-y-2">
            <label className="label">Background</label>
            <div className="grid gap-3 md:grid-cols-3">
              <button
                type="button"
                onClick={() => updateSettings({ background: { ...settings.background, type: 'theme', value: settings.theme } })}
                aria-pressed={settings.background.type === 'theme'}
                className={`card p-3 text-left ${settings.background.type === 'theme' ? 'border-primary' : ''}`}
              >
                <div className="h-16 rounded-lg bg-gradient-to-br from-[var(--color-bg)] to-[var(--color-surface-elevated)]" />
                <span className="mt-2 block text-small font-medium">Theme gradient</span>
              </button>
              <button
                type="button"
                onClick={() => updateSettings({ background: { ...settings.background, type: 'black', value: 'black' } })}
                aria-pressed={settings.background.type === 'black'}
                className={`card p-3 text-left ${settings.background.type === 'black' ? 'border-primary' : ''}`}
              >
                <div className="h-16 rounded-lg bg-gradient-to-br from-black to-[#202020]" />
                <span className="mt-2 block text-small font-medium">Black gradient</span>
              </button>
              <div className={`card p-3 ${settings.background.type === 'custom' ? 'border-primary' : ''}`}>
                <div
                  className="h-16 rounded-lg"
                  style={{
                    backgroundImage: `linear-gradient(${settings.background.angle ?? 135}deg, ${backgroundStart}, ${backgroundMiddle}, ${backgroundEnd})`,
                  }}
                />
                <button
                  type="button"
                  onClick={() => updateSettings({
                    background: {
                      ...settings.background,
                      type: 'custom',
                      value: 'custom',
                      startColor: backgroundStart,
                      endColor: backgroundEnd,
                    },
                  })}
                  aria-pressed={settings.background.type === 'custom'}
                  className="mt-2 block text-small font-medium hover:text-primary"
                >
                  Custom gradient
                </button>
                <div className="mt-2 flex items-center gap-3">
                  <label className="flex items-center gap-2 text-caption text-text-muted">
                    Start
                    <input
                      type="color"
                      value={backgroundStart}
                      onChange={(event) => updateCustomGradient('startColor', event.target.value)}
                      aria-label="Custom gradient start color"
                      className="h-7 w-9 cursor-pointer rounded border-0 bg-transparent p-0"
                    />
                  </label>
                  <label className="flex items-center gap-2 text-caption text-text-muted">
                    Middle
                    <input
                      type="color"
                      value={backgroundMiddle}
                      onChange={(event) => updateCustomGradient('middleColor', event.target.value)}
                      aria-label="Custom gradient middle color"
                      className="h-7 w-9 cursor-pointer rounded border-0 bg-transparent p-0"
                    />
                  </label>
                  <label className="flex items-center gap-2 text-caption text-text-muted">
                    End
                    <input
                      type="color"
                      value={backgroundEnd}
                      onChange={(event) => updateCustomGradient('endColor', event.target.value)}
                      aria-label="Custom gradient end color"
                      className="h-7 w-9 cursor-pointer rounded border-0 bg-transparent p-0"
                    />
                  </label>
                </div>
                <label className="mt-3 block space-y-1 text-caption text-text-muted">
                  Gradient angle: {settings.background.angle ?? 135}°
                  <input
                    type="range"
                    min={0}
                    max={360}
                    step={15}
                    value={settings.background.angle ?? 135}
                    onChange={(event) => updateSettings({
                      background: { ...settings.background, type: 'custom', angle: Number(event.target.value) },
                    })}
                    className="w-full accent-primary"
                    aria-label="Custom gradient angle"
                  />
                </label>
              </div>
            </div>
          </div>
        </section>

        <section className="scroll-mt-6 space-y-3 border-b border-border pb-7 last:border-0 last:pb-0">
          <div>
            <h2 className="text-title font-semibold">Play page announcements</h2>
            <p className="text-caption text-text-muted">
              Connect a JSON feed you control. Leave blank to hide announcements.
            </p>
          </div>
          <div className="space-y-2">
            <label htmlFor="news-feed-url" className="label">HTTPS feed URL</label>
            <input
              id="news-feed-url"
              type="url"
              value={newsFeedUrlDraft}
              onChange={(event) => setNewsFeedUrlDraft(event.target.value)}
              placeholder="https://example.com/launcher-news.json"
              className="input"
              spellCheck={false}
            />
            <p className="text-caption text-text-subtle">
              Provide an object with an <code>items</code> array. Each item needs <code>title</code>, <code>description</code>, and an HTTPS <code>imageUrl</code>; <code>url</code> and <code>publishedAt</code> are optional.
            </p>
            <p className="text-caption text-text-subtle">The feed host must allow CORS requests from the launcher.</p>
            <button
              type="button"
              onClick={() => void handleSaveNewsFeed()}
              disabled={newsFeedUrlDraft.trim() === (settings.newsFeedUrl || '')}
              className="btn-secondary"
            >
              <Save className="h-4 w-4" />
              Save feed
            </button>
          </div>
        </section>

        <section className="scroll-mt-6 space-y-4 border-b border-border pb-7 last:border-0 last:pb-0">
          <div>
            <h2 className="text-title font-semibold">Discord Rich Presence</h2>
            <p className="text-caption text-text-muted">
              Show your HTR Client game status and elapsed play time in Discord.
            </p>
          </div>
          <label className="flex cursor-pointer items-start gap-3">
            <input
              type="checkbox"
              checked={settings.discordRichPresenceEnabled}
              onChange={(event) => updateSettings({ discordRichPresenceEnabled: event.target.checked })}
              className="mt-1 h-4 w-4 rounded accent-primary"
            />
            <span>
              <span className="block font-medium">Enable Discord Rich Presence</span>
              <span className="text-caption text-text-muted">
                Discord presence stops without background polling when Discord is unavailable.
                Start Discord and toggle this setting or open the game to retry.
              </span>
            </span>
          </label>
        </section>

        <section id="settings-audio" className="scroll-mt-6 space-y-5 border-b border-border pb-7 last:border-0 last:pb-0">
          <h2 className="text-title font-semibold">Music</h2>

          <div className="space-y-2">
            <label className="flex items-center gap-3 cursor-pointer">
              <input
                type="checkbox"
                checked={settings.music.showPlayer}
                onChange={(event) => updateSettings({ music: { ...settings.music, showPlayer: event.target.checked } })}
                className="h-4 w-4 accent-primary rounded"
              />
              <span>Show media player</span>
            </label>
          </div>

          <div className="space-y-2">
            <label className="flex items-center gap-3 cursor-pointer">
              <input
                type="checkbox"
                checked={settings.music.enabled}
                onChange={(e) => updateSettings({ music: { ...settings.music, enabled: e.target.checked } })}
                className="h-4 w-4 accent-primary rounded"
              />
              <span>Enable background music</span>
            </label>
          </div>

          <div className="space-y-2">
            <label className="flex items-center gap-3 cursor-pointer">
              <input
                type="checkbox"
                checked={settings.music.autoPauseOnLaunch}
                onChange={(e) => updateSettings({ music: { ...settings.music, autoPauseOnLaunch: e.target.checked } })}
                className="h-4 w-4 accent-primary rounded"
              />
              <span>Auto-pause on game launch</span>
            </label>
          </div>

          <div className="space-y-2">
            <label className="flex items-center gap-3 cursor-pointer">
              <input
                type="checkbox"
                checked={settings.music.autoPauseOnHidden}
                onChange={(e) => updateSettings({ music: { ...settings.music, autoPauseOnHidden: e.target.checked } })}
                className="h-4 w-4 accent-primary rounded"
              />
              <span>Auto-pause when app is hidden</span>
            </label>
          </div>

          <div className="space-y-2">
            <label htmlFor="default-music-volume" className="label">Default volume: {Math.round(settings.music.volume * 100)}%</label>
            <input
              id="default-music-volume"
              type="range"
              min={0}
              max={1}
              step={0.05}
              value={settings.music.volume}
              onChange={(e) => updateSettings({ music: { ...settings.music, volume: parseFloat(e.target.value) } })}
              className="w-full h-1 appearance-none bg-border rounded-full accent-primary"
            />
          </div>
        </section>

        <section className="scroll-mt-6 space-y-3 border-b border-border pb-7 last:border-0 last:pb-0">
          <div>
            <h2 className="text-title font-semibold">After launch</h2>
            <p className="text-caption text-text-muted">
              Choose what the launcher does after Minecraft starts successfully.
            </p>
          </div>
          <label htmlFor="after-launch-behavior" className="label">Launcher window</label>
          <AnchoredSelect
            id="after-launch-behavior"
            label="Launcher window"
            value={settings.window.afterLaunch}
            onChange={(value) => updateSettings({
              window: {
                ...settings.window,
                 afterLaunch: value === 'minimize' || value === 'tray' || value === 'close'
                 ? value
                 : 'stay',
              },
            })}
            options={[
              { value: 'stay', label: 'Keep .gg/htrdx open' },
              { value: 'minimize', label: 'Minimize .gg/htrdx' },
              { value: 'tray', label: 'Hide to system tray' },
              { value: 'close', label: 'Close window to system tray' },
            ]}
          />
          <label className="flex items-center gap-3 rounded-lg border border-border p-3 text-small">
            <input
              type="checkbox"
              checked={settings.window.reopenOnGameExit}
              onChange={(event) => updateSettings({
                window: { ...settings.window, reopenOnGameExit: event.target.checked },
              })}
            />
            <span>Reopen the launcher when Minecraft exits</span>
          </label>
        </section>

        <section id="settings-game-java" className="scroll-mt-6 space-y-5 border-b border-border pb-7 last:border-0 last:pb-0">
          <div>
            <h2 className="text-title font-semibold">Launch Options</h2>
            <p className="text-caption text-text-muted">
              {activeProfile ? `Applies to the ${activeProfile.name} profile` : 'Configure the default launch settings'}
            </p>
          </div>

          <label className="flex cursor-pointer items-start gap-3 rounded-lg border border-border p-3">
            <input
              type="checkbox"
              checked={settings.game.automaticMemory}
              onChange={(event) => updateSettings({
                game: { ...settings.game, automaticMemory: event.target.checked },
              })}
              className="mt-1 h-4 w-4 rounded accent-primary"
            />
            <span>
              <span className="block font-medium">Automatic memory allocation</span>
              <span className="text-caption text-text-muted">
                Use a system recommendation on launch. Turn this off for advanced manual control.
              </span>
            </span>
          </label>

          <div className="glass-surface space-y-3 rounded-lg p-4">
            <label className="flex cursor-pointer items-start gap-3">
              <input
                type="checkbox"
                checked={settings.game.applyLauncherTheme}
                onChange={(event) => updateSettings({
                  game: { ...settings.game, applyLauncherTheme: event.target.checked },
                })}
                className="mt-1 h-4 w-4 rounded accent-primary"
              />
              <span>
                <span className="block font-medium">Apply launcher theme in Minecraft</span>
                <span className="text-caption text-text-muted">
                  Enable the generated color-only resource pack on the next launch. Supports Minecraft 1.21.x.
                </span>
              </span>
            </label>
            <button
              type="button"
              onClick={() => void handleRegenerateThemePack()}
              disabled={isRegeneratingThemePack || !isTauri()}
              className="btn-secondary justify-center gap-2"
            >
              {isRegeneratingThemePack ? <Loader2 className="h-4 w-4 animate-spin" /> : <RefreshCw className="h-4 w-4" />}
              Regenerate theme pack
            </button>
          </div>

          <div className="space-y-2">
            <label htmlFor="performance-profile" className="label">Performance profile</label>
            <AnchoredSelect
              id="performance-profile"
              label="Performance profile"
              value={settings.game.performanceProfile}
              onChange={(value) => {
                const profile = value === 'max-fps' || value === 'low-end'
                  ? value
                  : 'balanced';
                updateSettings({ game: { ...settings.game, performanceProfile: profile } });
              }}
              options={[
                { value: 'balanced', label: 'Balanced (recommended)' },
                { value: 'max-fps', label: 'Max FPS (shorter GC pauses)' },
                { value: 'low-end', label: 'Low-end PC (lower CPU pressure)' },
              ]}
            />
            <p className="text-caption text-text-muted">
              Applies conservative G1GC settings. This tunes garbage collection only; it does not change graphics or install mods.
            </p>
          </div>

          <div className="space-y-2">
            <label htmlFor="java-executable" className="label">Java executable</label>
            <div className="flex items-center gap-2">
              <AnchoredSelect
                id="java-executable"
                label="Java executable"
                value={settings.game.javaPath}
                onChange={(javaPath) => updateSettings({ game: { ...settings.game, javaPath } })}
                className="min-w-0 flex-1"
                disabled={isDetectingJava}
                options={[
                  ...(javaPaths.length > 0
                    ? javaPaths.map((path) => ({ value: path, label: path }))
                    : [{ value: '', label: isDetectingJava ? 'Searching for Java installations...' : 'No installed Java detected' }]),
                  ...(settings.game.javaPath && !javaPaths.includes(settings.game.javaPath)
                    ? [{ value: settings.game.javaPath, label: `${settings.game.javaPath} (custom)` }]
                    : []),
                ]}
              />
              <button
                type="button"
                onClick={() => void handleDetectJava(true)}
                disabled={isDetectingJava}
                className="btn-icon p-1"
                aria-label="Detect Java installations"
              >
                {isDetectingJava ? <Loader2 className="h-4 w-4 animate-spin" /> : <RefreshCw className="h-4 w-4" />}
              </button>
            </div>
            <p className={javaDetectionError ? 'text-caption text-danger' : 'text-caption text-text-muted'}>
              {javaDetectionError
                ? `Java detection failed: ${javaDetectionError}`
                : 'Java is detected automatically. If a supported profile needs a different version, the launcher installs it on first launch.'}
            </p>
          </div>

          <div className="space-y-2">
            <label htmlFor="jvm-arguments" className="label">JVM arguments</label>
            <input
              id="jvm-arguments"
              type="text"
              value={activeProfile?.javaArgs || settings.game.customJvmArgs}
              onChange={(e) => {
                if (activeProfile) {
                  updateProfile(activeProfile.id, { javaArgs: e.target.value });
                } else {
                  updateSettings({ game: { ...settings.game, customJvmArgs: e.target.value } });
                }
              }}
              placeholder="-Xms512M -Xmx4G -XX:+UseG1GC"
              className="input font-mono text-small"
            />
          </div>

          <div className="card space-y-3 p-4">
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="font-medium">Memory recommendation</p>
                {systemInfo ? (
                  <p className="text-caption text-text-muted">
                    {`${(systemInfo.totalMemoryMb / 1024).toFixed(1)} GB RAM · ${systemInfo.logicalCores} logical CPU cores · recommended maximum ${systemInfo.recommendedMemoryMb} MB`}
                  </p>
                ) : systemInfoError ? (
                  <p className="text-caption text-danger">{systemInfoError}</p>
                ) : (
                  <p className="text-caption text-text-muted">Detecting system resources…</p>
                )}
              </div>
              {systemInfo && (activeProfile?.memory.max ?? settings.game.defaultMemory.max) >
                systemInfo.recommendedMemoryMb && (
                <p className="text-caption text-warning" role="alert">
                  This allocation exceeds the automatic recommendation. Keep at least half your RAM
                  available for Windows and background applications.
                </p>
              )}
              {systemInfo && (
                <button
                  type="button"
                  onClick={() => {
                    const memory = {
                      min: Math.min(activeProfile?.memory.min ?? settings.game.defaultMemory.min, systemInfo.recommendedMemoryMb),
                      max: systemInfo.recommendedMemoryMb,
                    };
                    if (activeProfile) {
                      updateProfile(activeProfile.id, { memory });
                    } else {
                      updateSettings({ game: { ...settings.game, defaultMemory: memory } });
                    }
                  }}
                  className="btn-secondary shrink-0"
                >
                  Use recommendation
                </button>
              )}
              {systemInfoError && (
                <button
                  type="button"
                  onClick={() => void loadSystemInfo()}
                  disabled={isLoadingSystemInfo}
                  className="btn-secondary shrink-0"
                >
                  {isLoadingSystemInfo ? <Loader2 className="h-4 w-4 animate-spin" /> : <RefreshCw className="h-4 w-4" />}
                  Retry
                </button>
              )}
            </div>
            {systemInfo && (
              <p className="text-caption text-text-subtle">
                System-based profile suggestion: {systemInfo.totalMemoryMb <= 8192 || systemInfo.logicalCores <= 4 ? 'Low-end PC' : 'Balanced'}.
                The recommendation leaves memory for Windows and background apps.
              </p>
            )}
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div className="space-y-2">
              <label htmlFor="min-memory" className="label">Minimum memory (MB)</label>
              <input
                id="min-memory"
                type="number"
                value={activeProfile?.memory.min ?? settings.game.defaultMemory.min}
                onChange={(e) => {
                  const min = parseInt(e.target.value) || 512;
                  if (activeProfile) {
                    updateProfile(activeProfile.id, { memory: { ...activeProfile.memory, min } });
                  } else {
                    updateSettings({ game: { ...settings.game, defaultMemory: { ...settings.game.defaultMemory, min } } });
                  }
                }}
                min={256}
                max={activeProfile?.memory.max ?? settings.game.defaultMemory.max}
                className="input"
                disabled={settings.game.automaticMemory}
              />
            </div>
            <div className="space-y-2">
              <label htmlFor="max-memory" className="label">Maximum memory (MB)</label>
              <input
                id="max-memory"
                type="number"
                value={activeProfile?.memory.max ?? settings.game.defaultMemory.max}
                onChange={(e) => {
                  const max = parseInt(e.target.value) || 2048;
                  if (activeProfile) {
                    updateProfile(activeProfile.id, { memory: { ...activeProfile.memory, max } });
                  } else {
                    updateSettings({ game: { ...settings.game, defaultMemory: { ...settings.game.defaultMemory, max } } });
                  }
                }}
                min={activeProfile?.memory.min ?? settings.game.defaultMemory.min}
                max={16384}
                className="input"
                disabled={settings.game.automaticMemory}
              />
            </div>
          </div>
        </section>

        <section id="settings-game-directory" className="scroll-mt-6 space-y-5 border-b border-border pb-7 last:border-0 last:pb-0">
          <h2 className="text-title font-semibold">Game Directory</h2>

          <div className="space-y-2">
            <label htmlFor="minecraft-directory" className="label">Minecraft directory</label>
            <div className="flex gap-2">
              <input
                id="minecraft-directory"
                type="text"
                value={settings.game.gameDirectory}
                onChange={(e) => updateSettings({ game: { ...settings.game, gameDirectory: e.target.value } })}
                placeholder="Leave empty for default (~/.minecraft)"
                className="input flex-1"
              />
              <button
                type="button"
                onClick={handleSelectGameDir}
                className="btn-secondary"
              >
                <FolderOpen className="h-4 w-4 mr-1" />
                Browse
              </button>
            </div>
            <p className="text-caption text-text-muted">Default: {settings.game.gameDirectory || '~/.minecraft (auto-detected)'}</p>
          </div>
        </section>

        <section className="space-y-3 border-b border-border pb-7 last:border-0 last:pb-0">
          <div>
            <h2 className="text-title font-semibold">Software updates</h2>
            <p className="text-caption text-text-muted">
              .gg/htrdx checks for signed updates when it starts. When an update is available, you can review its release notes and choose whether to install it.
            </p>
          </div>
          <p className="text-small text-text-subtle">
            Updates are verified with .gg/htrdx's public signing key before installation.
          </p>
        </section>

        <section id="settings-advanced" className="scroll-mt-6 space-y-5 border-b border-border pb-7 last:border-0 last:pb-0">
          <h2 className="text-title font-semibold">Advanced</h2>

          <div className="flex items-center gap-4">
            <button onClick={handleSave} disabled={isSaving} className="btn-primary">
              {settingsSaved
                ? <CheckCircle className="mr-1 h-4 w-4" />
                : <Save className="mr-1 h-4 w-4" />}
              {isSaving ? 'Saving...' : settingsSaved ? 'Saved' : 'Save Settings'}
              {isSaving && <Loader2 className="h-4 w-4 animate-spin ml-1" />}
            </button>
            <span className={`text-caption ${settingsSaved ? 'text-success' : 'text-text-muted'}`} role="status" aria-live="polite">
              {settingsSaved ? 'Settings saved successfully' : 'Settings auto-save on change'}
            </span>
          </div>

          <div className="pt-4 border-t border-border">
            <h3 className="text-body font-medium mb-3">Diagnostics</h3>
            <div className="flex flex-wrap gap-2">
              <button
                onClick={() => {
                  void navigator.clipboard.writeText(JSON.stringify(logs, null, 2)).catch((error) => {
                    addLog({ level: 'error', message: 'Failed to copy logs', context: { error } });
                    showMessage({ title: 'Copy Failed', message: error instanceof Error ? error.message : String(error), kind: 'error' });
                  });
                }}
                className="btn-secondary btn-icon"
                aria-label="Copy logs"
              >
                <Copy className="h-4 w-4" />
              </button>
              <button onClick={clearLogs} className="btn-secondary btn-icon" aria-label="Clear logs">
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
            <p className="text-caption text-text-muted mt-2">{logs.length} log entries in memory</p>
          </div>
        </section>
      </div>
    </div>
  );
}