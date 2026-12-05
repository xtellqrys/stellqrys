import { useEffect, useRef, useState, useSyncExternalStore } from 'react';
import { useAppStore } from '../stores/appStore';
import { getStartupReadiness, subscribeStartupReadiness } from '../lib/startupReadiness';
import { WORDMARK } from './TypingWordmark';

const LETTER_INTERVAL_MS = 125;
const ERASE_INTERVAL_MS = 50;

type SplashPhase = 'typing' | 'holding' | 'erasing' | 'exit-hold' | 'exiting';

const taskLabels = [
  ['settings', 'Loading settings...'],
  ['accounts', 'Loading accounts...'],
  ['instances', 'Loading instances...'],
  ['updates', 'Checking for updates...'],
] as const;

export function StartupSplash({ onComplete }: { onComplete: (errors: string[]) => void }) {
  const { settings } = useAppStore();
  const readiness = useSyncExternalStore(
    subscribeStartupReadiness,
    getStartupReadiness,
    getStartupReadiness,
  );
  const [prefersReducedMotion, setPrefersReducedMotion] = useState(
    () => typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches,
  );
  const reducedMotion = settings.reduceMotion || prefersReducedMotion;
  const [visibleCount, setVisibleCount] = useState(reducedMotion ? WORDMARK.length : 0);
  const [phase, setPhase] = useState<SplashPhase>(reducedMotion ? 'holding' : 'typing');
  const timerRef = useRef<number | null>(null);
  const readyRef = useRef(false);
  const errorsRef = useRef<string[]>([]);
  const onCompleteRef = useRef(onComplete);
  const onReadyRef = useRef<() => void>(() => {});

  const taskStates = taskLabels.map(([task]) => readiness.tasks[task]);
  const isReady = taskStates.every((status) => status !== 'pending');
  const progress = Math.round((taskStates.filter((status) => status !== 'pending').length / taskStates.length) * 100);
  const statusText = taskLabels.find(([task]) => readiness.tasks[task] === 'pending')?.[1] || 'Ready';
  const errors = Object.values(readiness.errors);

  useEffect(() => {
    onCompleteRef.current = onComplete;
  }, [onComplete]);

  useEffect(() => {
    const mediaQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
    const handleChange = (event: MediaQueryListEvent) => setPrefersReducedMotion(event.matches);
    mediaQuery.addEventListener('change', handleChange);
    return () => mediaQuery.removeEventListener('change', handleChange);
  }, []);

  useEffect(() => {
    readyRef.current = isReady;
    errorsRef.current = errors;
    onReadyRef.current();
  }, [isReady, readiness.errors]);

  useEffect(() => {
    let stopped = false;
    let count = reducedMotion ? WORDMARK.length : 0;
    let currentPhase: SplashPhase = reducedMotion ? 'holding' : 'typing';

    const setCurrentPhase = (nextPhase: SplashPhase) => {
      currentPhase = nextPhase;
      setPhase(nextPhase);
    };
    const schedule = (delay: number, callback: () => void) => {
      if (timerRef.current !== null) window.clearTimeout(timerRef.current);
      timerRef.current = window.setTimeout(() => {
        timerRef.current = null;
        if (!stopped) callback();
      }, delay);
    };
    const exit = () => {
      if (currentPhase === 'exiting') return;
      setCurrentPhase('exiting');
      schedule(reducedMotion ? 180 : 340, () => onCompleteRef.current(errorsRef.current));
    };

    onReadyRef.current = () => {
      if (!readyRef.current || currentPhase !== 'holding') return;
      setCurrentPhase('exit-hold');
      schedule(400, exit);
    };

    const tick = () => {
      if (currentPhase === 'typing') {
        count = Math.min(WORDMARK.length, count + 1);
        setVisibleCount(count);
        if (count === WORDMARK.length) {
          if (readyRef.current) {
            setCurrentPhase('exit-hold');
            schedule(400, exit);
          } else {
            setCurrentPhase('holding');
            schedule(600, tick);
          }
        } else {
          schedule(LETTER_INTERVAL_MS, tick);
        }
        return;
      }

      if (currentPhase === 'holding') {
        if (readyRef.current) {
          setCurrentPhase('exit-hold');
          schedule(400, exit);
        } else {
          setCurrentPhase('erasing');
          schedule(ERASE_INTERVAL_MS, tick);
        }
        return;
      }

      if (currentPhase === 'erasing') {
        count = Math.max(0, count - 1);
        setVisibleCount(count);
        if (count === 0) setCurrentPhase('typing');
        schedule(ERASE_INTERVAL_MS, tick);
        return;
      }

      if (currentPhase === 'exit-hold') exit();
    };

    setVisibleCount(count);
    setCurrentPhase(currentPhase);
    if (reducedMotion) {
      if (readyRef.current) schedule(400, exit);
    } else {
      schedule(LETTER_INTERVAL_MS, tick);
    }

    return () => {
      stopped = true;
      if (timerRef.current !== null) window.clearTimeout(timerRef.current);
      timerRef.current = null;
      onReadyRef.current = () => {};
    };
  }, [reducedMotion]);

  return (
    <div
      className={`startup-splash${phase === 'exiting' ? ' startup-splash--exiting' : ''}${reducedMotion ? ' startup-splash--reduced' : ''}`}
      role="status"
      aria-live="polite"
      aria-label=".gg/htrdx is starting"
    >
      <div className="startup-splash__particles" aria-hidden="true">
        {Array.from({ length: 10 }, (_, index) => (
          <span key={index} className={`startup-particle startup-particle--${index + 1}`} />
        ))}
      </div>
      <div className="startup-splash__content">
        <div className="startup-splash__glow" aria-hidden="true" />
        <div
          className={`startup-word${phase === 'holding' ? ' startup-word--pulse' : ''}`}
          role="img"
          aria-label={WORDMARK}
        >
          <span className="startup-word__measure" aria-hidden="true">{WORDMARK}</span>
          <span className="startup-word__letters" aria-hidden="true">
            {WORDMARK.slice(0, visibleCount).split('').map((letter, index) => (
              <span key={`${index}-${letter}`} className="startup-letter">{letter}</span>
            ))}
            <span className="startup-cursor" />
          </span>
        </div>
        <p className="startup-splash__subtitle">MINECRAFT LAUNCHER</p>
        <p className="startup-splash__status" role="status" aria-live="polite">{statusText}</p>
        <div
          className="startup-splash__progress"
          role="progressbar"
          aria-label="Launcher startup progress"
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={progress}
        >
          <span style={{ width: `${progress}%` }} />
        </div>
      </div>
    </div>
  );
}
