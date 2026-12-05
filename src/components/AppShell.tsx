import { lazy, Suspense, useEffect, useState, useSyncExternalStore } from 'react';
import { useAppStore } from '../stores/appStore';
import { Sidebar } from './Sidebar';
import { TopBar } from './TopBar';
import { LaunchLog } from './LaunchLog';
import { MusicPlayer } from './MusicPlayer';
import { AnimatedBackground } from './AnimatedBackground';
import { UpdatePrompt } from './UpdatePrompt';
import { UpdateBanner } from './UpdateBanner';
import { OnboardingOverlay } from './OnboardingOverlay';
import { isTauri } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { getCurrentWindow } from '@tauri-apps/api/window';
import { DESIGN_TOKENS, themeOptions } from '../lib/themes';
import { StartupSplash } from './StartupSplash';
import { getStartupReadiness, subscribeStartupReadiness } from '../lib/startupReadiness';
import { setDiscordPresenceEnabled } from '../tauri-commands';

function isHexColor(value: string | undefined): value is string {
  return typeof value === 'string' && /^#[0-9a-f]{6}$/i.test(value);
}

function relativeLuminance(color: string) {
  const channels = color.slice(1).match(/.{2}/g)?.map((channel) => {
    const value = Number.parseInt(channel, 16) / 255;
    return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  });
  if (!channels) return 0;
  return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722;
}

function getAccentTextColor(colors: string[]) {
  const luminances = colors.map(relativeLuminance);
  const whiteContrast = Math.min(...luminances.map((luminance) => 1.05 / (luminance + 0.05)));
  const darkContrast = Math.min(...luminances.map((luminance) => (luminance + 0.05) / 0.0058));
  return whiteContrast >= darkContrast ? '#FFFFFF' : '#111318';
}

const screens = {
  play: lazy(() => import('../screens/PlayScreen').then((module) => ({ default: module.PlayScreen }))),
  profiles: lazy(() => import('../screens/ProfilesScreen').then((module) => ({ default: module.ProfilesScreen }))),
  settings: lazy(() => import('../screens/SettingsScreen').then((module) => ({ default: module.SettingsScreen }))),
  accounts: lazy(() => import('../screens/ProfilesScreen').then((module) => ({ default: module.ProfilesScreen }))),
  textures: lazy(() => import('../screens/TexturesScreen').then((module) => ({ default: module.TexturesScreen }))),
  mods: lazy(() => import('../screens/ModsScreen').then((module) => ({ default: module.ModsScreen }))),
  'find-mods': lazy(() => import('../screens/ModsScreen').then((module) => ({ default: module.FindModsScreen }))),
  stats: lazy(() => import('../screens/StatsScreen').then((module) => ({ default: module.StatsScreen }))),
  skins: lazy(() => import('../screens/SkinsScreen').then((module) => ({ default: module.SkinsScreen }))),
  news: lazy(() => import('../screens/NewsScreen').then((module) => ({ default: module.NewsScreen }))),
  about: lazy(() => import('../screens/AboutScreen').then((module) => ({ default: module.AboutScreen }))),
} as const;

export function AppShell() {
  const {
    activeTab,
    setActiveTab,
    requestTrayPlay,
    settings,
    onboarding,
    addLog,
    isGameRunning,
    setIsGameRunning,
  } = useAppStore();
  const ScreenComponent = screens[activeTab];
  const startupReadiness = useSyncExternalStore(
    subscribeStartupReadiness,
    getStartupReadiness,
    getStartupReadiness,
  );
  const [startupComplete, setStartupComplete] = useState(!settings.showStartupAnimation);
  const [startupToast, setStartupToast] = useState<string[] | null>(null);
  const showStartupSplash = settings.showStartupAnimation && !startupComplete;
  const startupTasksSettled = Object.values(startupReadiness.tasks).every((status) => status !== 'pending');
  const contentEntranceClass = !settings.showStartupAnimation
    ? 'startup-content--plain'
    : showStartupSplash
      ? 'startup-content--covered'
      : 'startup-content--entered';

  const completeStartup = (errors: string[]) => {
    setStartupComplete(true);
    if (errors.length > 0) setStartupToast(errors);
  };

  useEffect(() => {
    const errors = Object.values(startupReadiness.errors);
    if (!settings.showStartupAnimation && startupTasksSettled && errors.length > 0) {
      setStartupToast(errors);
    }
  }, [settings.showStartupAnimation, startupTasksSettled, startupReadiness.errors]);

  useEffect(() => {
    if (!isTauri()) return;
    void setDiscordPresenceEnabled(settings.discordRichPresenceEnabled).catch((error: unknown) => {
      addLog({
        level: 'warn',
        message: 'Could not update Discord Rich Presence settings',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    });
  }, [settings.discordRichPresenceEnabled, addLog]);

  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen<number>('htr-game-exited', async () => {
      if (!active) return;
      setIsGameRunning(false);
      if (settings.window.reopenOnGameExit) {
        const window = getCurrentWindow();
        await window.show();
        await window.setFocus();
      }
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      addLog({
        level: 'error',
        message: 'Could not observe Minecraft process exit',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog, setIsGameRunning, settings.window.reopenOnGameExit]);

  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen('htr-tray-play', () => {
      setActiveTab('play');
      requestTrayPlay();
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      addLog({
        level: 'error',
        message: 'Could not register the tray Play action',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog, requestTrayPlay, setActiveTab]);

  useEffect(() => {
    const handleShortcut = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key === ',') {
        event.preventDefault();
        setActiveTab('settings');
        return;
      }
      if (
        event.key !== 'Enter' ||
        event.repeat ||
        event.ctrlKey ||
        event.metaKey ||
        event.altKey ||
        activeTab !== 'play'
      ) return;
      const target = event.target instanceof HTMLElement ? event.target : null;
      if (target?.closest('input, textarea, select, button, [role="button"], [contenteditable="true"]')) return;
      const playButton = document.querySelector<HTMLButtonElement>('[data-launch-game]');
      if (playButton && !playButton.disabled) {
        event.preventDefault();
        playButton.click();
      }
    };
    window.addEventListener('keydown', handleShortcut);
    return () => window.removeEventListener('keydown', handleShortcut);
  }, [activeTab, setActiveTab]);

  useEffect(() => {
    if (!startupToast) return;
    const timeout = window.setTimeout(() => setStartupToast(null), 6500);
    return () => window.clearTimeout(timeout);
  }, [startupToast]);

  const startupElements = (
    <>
      <UpdateBanner />
      <UpdatePrompt showPrompt={onboarding.step === 'complete'} />
      {showStartupSplash && <StartupSplash onComplete={completeStartup} />}
      {startupToast && (
        <div className="startup-error-toast" role="alert" aria-live="assertive">
          <div className="startup-error-toast__heading">
            <span>Launcher started with a warning</span>
            <button type="button" onClick={() => setStartupToast(null)} aria-label="Dismiss startup warning">×</button>
          </div>
          <ul>
            {startupToast.map((error) => <li key={error}>{error}</li>)}
          </ul>
        </div>
      )}
    </>
  );

  useEffect(() => {
    try {
      localStorage.removeItem('tans-launcher-spotify');
    } catch (error) {
      addLog({
        level: 'warn',
        message: 'Could not remove an obsolete media preference',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    }
  }, [addLog]);

  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen<{ stream: string; message: string }>('htr-game-output', ({ payload }) => {
      if (!payload.message.trim()) return;
      addLog({
        level: payload.stream === 'system' ? 'warn' : payload.stream === 'stderr' ? 'info' : 'debug',
        message: payload.message,
        context: { source: `Minecraft ${payload.stream}` },
      });
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not receive Minecraft log output', context: { error: message } });
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog]);

  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute('data-theme', settings.theme);
    root.classList.toggle('dark', settings.theme !== 'light');
    root.setAttribute('data-reduce-motion', String(settings.reduceMotion));
    root.setAttribute('data-glass-intensity', settings.glassIntensity);
    root.setAttribute('data-solid-mode', String(settings.solidMode));
    root.setAttribute('data-density', settings.density);
    root.style.setProperty('--ui-scale', String(settings.uiScale / 100));
    root.style.setProperty('--page-gutter', settings.density === 'compact' ? '16px' : '24px');

    const selectedTheme = themeOptions.find((theme) => theme.id === settings.theme) ?? themeOptions[0];
    const customGradient = settings.background.type === 'custom';
    const accent = customGradient && isHexColor(settings.background.startColor)
      ? settings.background.startColor
      : selectedTheme.primaryColor;
    const accentEnd = customGradient && isHexColor(settings.background.endColor)
      ? settings.background.endColor
      : selectedTheme.accentColor;
    const accentMiddle = customGradient && isHexColor(settings.background.middleColor)
      ? settings.background.middleColor
      : accentEnd;
    const gradientAngle = Number.isFinite(settings.background.angle)
      ? Math.min(360, Math.max(0, settings.background.angle ?? 135))
      : 135;
    const accentGradient = customGradient
      ? `linear-gradient(${gradientAngle}deg, ${accent}, ${accentMiddle} 50%, ${accentEnd})`
      : `linear-gradient(135deg, ${accent}, ${accentEnd})`;
    root.style.setProperty('--accent', accent);
    root.style.setProperty('--accent-2', accentEnd);
    root.style.setProperty('--accent-contrast', getAccentTextColor([accent, accentMiddle, accentEnd]));
    root.style.setProperty('--gradient', accentGradient);
    root.style.setProperty('--color-primary', 'var(--accent)');
    root.style.setProperty('--color-primary-hover', 'color-mix(in srgb, var(--accent) 78%, white)');
    root.style.setProperty('--color-primary-muted', 'color-mix(in srgb, var(--accent) 17%, transparent)');
    root.style.setProperty('--color-accent', 'var(--accent-2)');
    root.style.setProperty('--color-accent-hover', 'color-mix(in srgb, var(--accent-2) 78%, white)');
    root.style.setProperty('--bg', 'var(--color-bg)');
    root.style.setProperty('--panel', 'var(--glass-bg)');
    root.style.setProperty('--border', 'var(--glass-border)');
    root.style.setProperty('--text', 'var(--color-text)');
    root.style.setProperty('--muted', 'var(--color-text-muted)');

    const tokens = DESIGN_TOKENS;
    Object.values(tokens.spacing).forEach((value, index) => {
      root.style.setProperty(`--space-${index + 1}`, `${value}px`);
    });
    Object.entries(tokens.typography.sizes).forEach(([name, value]) => {
      const cssName = name.replace(/[A-Z]/g, (letter) => `-${letter.toLowerCase()}`);
      root.style.setProperty(`--font-size-${cssName}`, `calc(${value}px * var(--ui-scale))`);
    });
    Object.entries(tokens.typography.lineHeights).forEach(([name, value]) => {
      const cssName = name.replace(/[A-Z]/g, (letter) => `-${letter.toLowerCase()}`);
      root.style.setProperty(`--line-height-${cssName}`, `${value}px`);
    });
    Object.entries(tokens.radii).forEach(([name, value]) => {
      root.style.setProperty(`--radius-${name}`, `${value}px`);
    });
    root.style.setProperty('--radius-xl', `${tokens.radii.panel}px`);
    root.style.setProperty('--radius-2xl', `${tokens.radii.panel}px`);
    Object.entries(tokens.motion).forEach(([name, value]) => {
      root.style.setProperty(`--motion-${name}`, `${value}ms`);
    });

    const glass = settings.solidMode
      ? { surfaceOpacity: 100, strongSurfaceOpacity: 100, subtleSurfaceOpacity: 100, blurRadius: 0 }
      : settings.glassIntensity === 'low'
        ? { surfaceOpacity: 72, strongSurfaceOpacity: 88, subtleSurfaceOpacity: 52, blurRadius: 12 }
        : settings.glassIntensity === 'high'
          ? { surfaceOpacity: 92, strongSurfaceOpacity: 97, subtleSurfaceOpacity: 78, blurRadius: 24 }
          : tokens.glass;
    root.style.setProperty('--glass-surface-opacity', `${glass.surfaceOpacity}%`);
    root.style.setProperty('--glass-surface-opacity-strong', `${glass.strongSurfaceOpacity}%`);
    root.style.setProperty('--glass-surface-opacity-subtle', `${glass.subtleSurfaceOpacity}%`);
    root.style.setProperty('--glass-blur', `${glass.blurRadius}px`);
    root.style.setProperty('--glass-border-opacity', `${tokens.glass.borderOpacity}%`);
    root.style.setProperty('--glass-highlight-opacity', `${tokens.glass.highlightOpacity}%`);
    root.style.setProperty('--glass-shadow', `0 14px ${tokens.glass.shadowBlur}px -20px rgb(0 0 0 / ${tokens.glass.shadowOpacity / 100})`);
    root.style.setProperty('--shadow-soft', `0 1px 2px rgb(0 0 0 / ${tokens.glass.shadowOpacity / 200})`);
    root.style.setProperty('--shadow-elevated', `0 12px ${tokens.glass.shadowBlur}px -18px rgb(0 0 0 / ${tokens.glass.shadowOpacity / 100})`);

    if (settings.background.type === 'image') {
      // [CHANGED] Keep legacy custom-image settings on the supported theme background.
      useAppStore.getState().updateSettings({ background: { type: 'theme', value: settings.theme } });
    }
  }, [
    settings.theme,
    settings.reduceMotion,
    settings.glassIntensity,
    settings.solidMode,
    settings.theme,
    settings.background.type,
    settings.background.startColor,
    settings.background.middleColor,
    settings.background.endColor,
    settings.background.angle,
    settings.density,
    settings.uiScale,
  ]);

  return (
    <div className={`app-window-frame relative flex h-full w-full overflow-hidden ${onboarding.step !== 'complete' ? 'bg-bg' : ''}`} data-maximized="false">
      <AnimatedBackground />
      <div className={`startup-content ${contentEntranceClass}`} aria-hidden={showStartupSplash}>
        {onboarding.step !== 'complete' ? (
          <OnboardingOverlay />
        ) : (
          <div className="relative z-[var(--z-content)] flex h-full w-full overflow-hidden">
            <Sidebar />
            <div className="flex flex-1 flex-col overflow-hidden">
              <TopBar />
              <div className="relative flex min-h-0 flex-1 flex-col overflow-hidden">
                <main id="app-page-scroll" className="app-page-scroll min-h-0 w-full flex-1 overflow-y-auto" role="main">
                  <div key={activeTab} className="min-h-full page-transition">
                    <Suspense fallback={<div className="grid min-h-full place-items-center text-caption text-text-muted" role="status">Loading page…</div>}>
                      <ScreenComponent />
                    </Suspense>
                  </div>
                </main>
                <LaunchLog />
              </div>
              {settings.music.showPlayer && !isGameRunning && (
                <div className="shrink-0">
                  <MusicPlayer />
                </div>
              )}
            </div>
          </div>
        )}
      </div>
      {startupElements}
    </div>
  );
}