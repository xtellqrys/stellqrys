import { useEffect, useState } from 'react';
import { useAppStore } from '../stores/appStore';

export function AnimatedBackground() {
  const { settings, isLaunching, isGameRunning } = useAppStore();
  const [isWindowActive, setIsWindowActive] = useState(() => document.hasFocus());
  const isAnimated = settings.animatedBackground && !settings.reduceMotion && !settings.lowPowerMode;
  const isRunning = isAnimated && isWindowActive && !isLaunching && !isGameRunning;
  const backgroundStyle = settings.background.type === 'black'
    ? { backgroundImage: `linear-gradient(${settings.background.angle ?? 135}deg, #000000, #202020)` }
    : settings.background.type === 'custom'
      ? {
          backgroundImage: `linear-gradient(${settings.background.angle ?? 135}deg, ${settings.background.startColor || 'var(--color-bg)'}, ${settings.background.middleColor || 'var(--accent)'}, ${settings.background.endColor || 'var(--color-surface-elevated)'})`,
        }
      : { backgroundImage: `linear-gradient(${settings.background.angle ?? 135}deg, var(--color-bg), var(--color-surface-elevated))` };

  useEffect(() => {
    const updateWindowActive = () => {
      const active = document.hasFocus() && !document.hidden;
      document.documentElement.classList.toggle('app-window-inactive', !active);
      setIsWindowActive(active);
    };
    document.addEventListener('visibilitychange', updateWindowActive);
    window.addEventListener('focus', updateWindowActive);
    window.addEventListener('blur', updateWindowActive);
    updateWindowActive();
    return () => {
      document.documentElement.classList.remove('app-window-inactive');
      document.removeEventListener('visibilitychange', updateWindowActive);
      window.removeEventListener('focus', updateWindowActive);
      window.removeEventListener('blur', updateWindowActive);
    };
  }, []);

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
