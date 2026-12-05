import { useEffect, useState } from 'react';

export const WORDMARK = '.gg/htrdx';

const LETTER_INTERVAL_MS = 125;
const ERASE_INTERVAL_MS = 50;
const HOLD_INTERVAL_MS = 600;

export function TypingWordmark({
  className = '',
  reducedMotion = false,
}: {
  className?: string;
  reducedMotion?: boolean;
}) {
  const [visibleCount, setVisibleCount] = useState(reducedMotion ? WORDMARK.length : 0);

  useEffect(() => {
    if (reducedMotion) {
      setVisibleCount(WORDMARK.length);
      return;
    }

    let count = 0;
    let phase: 'typing' | 'holding' | 'erasing' = 'typing';
    let timer: number;

    const schedule = (delay: number, callback: () => void) => {
      timer = window.setTimeout(callback, delay);
    };

    const tick = () => {
      if (phase === 'typing') {
        count += 1;
        setVisibleCount(count);
        if (count === WORDMARK.length) {
          phase = 'holding';
          schedule(HOLD_INTERVAL_MS, tick);
        } else {
          schedule(LETTER_INTERVAL_MS, tick);
        }
        return;
      }

      if (phase === 'holding') {
        phase = 'erasing';
      }
      count = Math.max(0, count - 1);
      setVisibleCount(count);
      if (count === 0) {
        phase = 'typing';
        schedule(LETTER_INTERVAL_MS, tick);
      } else {
        schedule(ERASE_INTERVAL_MS, tick);
      }
    };

    schedule(LETTER_INTERVAL_MS, tick);
    return () => window.clearTimeout(timer);
  }, [reducedMotion]);

  return (
    <div
      className={`launch-typing-wordmark${reducedMotion ? ' launch-typing-wordmark--reduced' : ''} ${className}`}
      role="img"
      aria-label={WORDMARK}
    >
      <span className="launch-typing-wordmark__measure" aria-hidden="true">{WORDMARK}</span>
      <span className="launch-typing-wordmark__letters" aria-hidden="true">
        {WORDMARK.slice(0, visibleCount).split('').map((letter, index) => (
          <span key={`${index}-${letter}`} className="launch-typing-wordmark__letter">{letter}</span>
        ))}
        <span className="launch-typing-wordmark__cursor" />
      </span>
    </div>
  );
}
