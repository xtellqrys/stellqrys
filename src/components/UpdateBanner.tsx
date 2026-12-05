import { useEffect, useRef, useState } from 'react';
import { ArrowUpRight, Download, X } from 'lucide-react';
import { useAppStore } from '../stores/appStore';
import { openExternal } from '../tauri-commands';
import {
  checkForLauncherUpdate,
  UPDATE_CHECK_INTERVAL_MS,
  type LauncherUpdate,
} from '../lib/updater';

const DISMISSED_VERSION_KEY = 'htr-dismissed-update-version';

function getDismissedVersion(): string | null {
  try {
    return window.localStorage.getItem(DISMISSED_VERSION_KEY);
  } catch {
    return null;
  }
}

function getShortNotes(notes: string | null): string {
  if (!notes) return '';
  const firstLine = notes
    .split(/\r?\n/)
    .map((line) => line.trim())
    .find((line) => line && !line.startsWith('##'));
  if (!firstLine) return '';
  const cleaned = firstLine.replace(/^[-*#]\s*/, '');
  return cleaned.length > 150 ? `${cleaned.slice(0, 147).trimEnd()}…` : cleaned;
}

export function UpdateBanner() {
  const { addLog } = useAppStore();
  const [update, setUpdate] = useState<LauncherUpdate | null>(null);
  const dismissedVersionRef = useRef<string | null>(null);

  useEffect(() => {
    let active = true;
    let checking = false;
    let interval: number | undefined;
    dismissedVersionRef.current = getDismissedVersion();

    const check = async () => {
      if (checking) return;
      checking = true;
      try {
        const available = await checkForLauncherUpdate();
        if (!active) return;
        if (!available) return;
        setUpdate(
          available.version !== dismissedVersionRef.current
            ? available
            : null,
        );
      } catch {
        return;
      } finally {
        checking = false;
      }
    };

    const pause = () => {
      if (interval !== undefined) {
        window.clearInterval(interval);
        interval = undefined;
      }
    };
    const resume = () => {
      pause();
      if (!active || document.hidden || !document.hasFocus()) return;
      void check();
      interval = window.setInterval(() => void check(), UPDATE_CHECK_INTERVAL_MS);
    };
    const onVisibility = () => resume();
    resume();
    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('focus', resume);
    window.addEventListener('blur', pause);
    return () => {
      active = false;
      pause();
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('focus', resume);
      window.removeEventListener('blur', pause);
    };
  }, []);

  const dismiss = () => {
    if (!update) return;
    dismissedVersionRef.current = update.version;
    setUpdate(null);
    try {
      window.localStorage.setItem(DISMISSED_VERSION_KEY, update.version);
    } catch {
      // Keep the dismissal for this session if storage is unavailable.
    }
  };

  const openUpdatePage = async () => {
    if (!update) return;
    try {
      await openExternal(update.url);
    } catch (error) {
      addLog({
        level: 'warn',
        message: 'Could not open the launcher update page',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    }
  };

  if (!update) return null;
  const notes = getShortNotes(update.notes);

  return (
    <aside className="update-banner" aria-live="polite" aria-label="Launcher update available">
      <div className="update-banner__icon" aria-hidden="true">
        <Download className="h-4 w-4" />
      </div>
      <div className="update-banner__copy">
        <p className="update-banner__title">Update available — v{update.version}</p>
        {notes && (
          <p className="update-banner__notes">
            <span className="font-medium">What’s new: </span>{notes}
          </p>
        )}
      </div>
      <button type="button" className="btn-primary update-banner__action" onClick={() => void openUpdatePage()}>
        Update now
        <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
      </button>
      <button
        type="button"
        className="btn-icon update-banner__dismiss"
        onClick={dismiss}
        aria-label={`Dismiss update v${update.version}`}
        title="Dismiss this version"
      >
        <X className="h-4 w-4" aria-hidden="true" />
      </button>
    </aside>
  );
}
