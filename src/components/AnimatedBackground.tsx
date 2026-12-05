import { useEffect, useState } from 'react';
import { useAppStore } from '../stores/appStore';
import { isTauri } from '@tauri-apps/api/core';
import { isMinecraftRunning } from '../tauri-commands';

export function AnimatedBackground() {
  const { settings, isLaunching, addLog } = useAppStore();
  const [isWindowActive, setIsWindowActive] = useState(() => document.hasFocus());
  const [isGameRunning, setIsGameRunning] = useState(false);
  const isAnimated = settings.animatedBackground && !settings.reduceMotion && !settings.lowPowerMode;
  const shouldCheckGame = isAnimated && isWindowActive && !isLaunching;
  const isRunning = shouldCheckGame && !isGameRunning;
  const backgroundStyle = settings.background.type === 'black'
    ? { backgroundImage: `linear-gradient(${settings.background.angle ?? 135}deg, #000000, #202020)` }
    : settings.background.type === 'custom'
      ? {
          backgroundImage: `linear-gradient(${settings.background.angle ?? 135}deg, ${settings.background.startColor || 'var(--color-bg)'}, ${settings.background.middleColor || 'var(--accent)'}, ${settings.background.endColor || 'var(--color-surface-elevated)'})`,
        }
      : { backgroundImage: `linear-gradient(${settings.background.angle ?? 135}deg, var(--color-bg), var(--color-surface-elevated))` };

  useEffect(() => {
    const updateWindowActive = () => setIsWindowActive(document.hasFocus() && !document.hidden);
    document.addEventListener('visibilitychange', updateWindowActive);
    window.addEventListener('focus', updateWindowActive);
    window.addEventListener('blur', updateWindowActive);
    updateWindowActive();
    return () => {
      document.removeEventListener('visibilitychange', updateWindowActive);
      window.removeEventListener('focus', updateWindowActive);
      window.removeEventListener('blur', updateWindowActive);
    };
  }, []);

  useEffect(() => {
    if (!isTauri() || !shouldCheckGame) {
      setIsGameRunning(false);
      return;
    }
    let active = true;
    let errorLogged = false;

    const updateGameStatus = async () => {
      try {
        const running = await isMinecraftRunning();
        if (!active) return;
        setIsGameRunning(running);
        errorLogged = false;
      } catch (error) {
        if (!active || errorLogged) return;
        errorLogged = true;
        addLog({
          level: 'error',
          message: 'Could not check whether Minecraft is running',
          context: { error: error instanceof Error ? error.message : String(error) },
        });
      }
    };

    void updateGameStatus();
    const interval = window.setInterval(() => void updateGameStatus(), 2000);
    return () => {
      active = false;
      window.clearInterval(interval);
    };
  }, [addLog, shouldCheckGame]);

  return (
    <div
      className="animated-background"
      data-running={isRunning}
      data-speed={settings.backgroundSpeed < 34 ? 'slow' : settings.backgroundSpeed > 66 ? 'fast' : 'medium'}
      aria-hidden="true"
    >
      <div className="animated-background-base" style={backgroundStyle} />
      <div
        className="animated-background-orbs"
        data-active={isAnimated}
        style={{ opacity: settings.backgroundIntensity / 100 }}
      >
        <span className="animated-background-orb animated-background-orb-primary" />
        <span className="animated-background-orb animated-background-orb-accent" />
        <span className="animated-background-orb animated-background-orb-secondary" />
      </div>
    </div>
  );
}
