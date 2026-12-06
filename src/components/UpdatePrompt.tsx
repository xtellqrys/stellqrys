import { useEffect, useRef, useState } from 'react';
import { Download, Loader2, X } from 'lucide-react';
import { isTauri } from '@tauri-apps/api/core';
import { check, type DownloadEvent, type Update } from '@tauri-apps/plugin-updater';
import { useAppStore } from '../stores/appStore';
import { markStartupTask } from '../lib/startupReadiness';

interface DownloadProgress {
  downloaded: number;
  total: number | null;
}

export function isMissingReleaseMetadataError(error: unknown): boolean {
  const message = error instanceof Error ? error.message : String(error);
  const normalized = message.toLowerCase();
  return normalized.includes('404')
    || normalized.includes('latest.json')
    || normalized.includes('valid release json')
    || normalized.includes('release not found');
}

export function UpdatePrompt({ showPrompt = true }: { showPrompt?: boolean }) {
  const { addLog } = useAppStore();
  const updateRef = useRef<Update | null>(null);
  const [update, setUpdate] = useState<Update | null>(null);
  const [isInstalling, setIsInstalling] = useState(false);
  const [progress, setProgress] = useState<DownloadProgress | null>(null);
  const [installError, setInstallError] = useState<string | null>(null);

  useEffect(() => {
    if (!isTauri() || import.meta.env.DEV) {
      markStartupTask('updates', 'ready');
      return;
    }
    let active = true;
    let startupError: string | undefined;

    void check().then((availableUpdate) => {
      if (!active) {
        if (availableUpdate) {
          void availableUpdate.close().catch((error: unknown) => {
            addLog({
              level: 'warn',
              message: 'Could not release the update check result',
              context: { error: error instanceof Error ? error.message : String(error) },
            });
          });
        }
        return;
      }
      if (availableUpdate) {
        updateRef.current = availableUpdate;
        setUpdate(availableUpdate);
        addLog({
          level: 'info',
          message: 'A launcher update is available',
          context: { version: availableUpdate.version },
        });
      }
    }).catch((error: unknown) => {
      startupError = error instanceof Error ? error.message : String(error);
      if (isMissingReleaseMetadataError(error)) {
        startupError = undefined;
      } else {
        addLog({
          level: 'warn',
          message: 'Could not check for launcher updates',
          context: { error: startupError },
        });
      }
    }).finally(() => {
      markStartupTask(
        'updates',
        startupError ? 'failed' : 'ready',
        startupError ? `Could not check for launcher updates: ${startupError}` : undefined,
      );
    });

    return () => {
      active = false;
      const pendingUpdate = updateRef.current;
      updateRef.current = null;
      if (pendingUpdate) {
        void pendingUpdate.close().catch((error: unknown) => {
          addLog({
            level: 'warn',
            message: 'Could not release the pending update check',
            context: { error: error instanceof Error ? error.message : String(error) },
          });
        });
      }
    };
  }, [addLog]);

  const handleDismiss = async () => {
    const pendingUpdate = updateRef.current;
    updateRef.current = null;
    setUpdate(null);
    if (pendingUpdate) {
      try {
        await pendingUpdate.close();
      } catch (error) {
        addLog({
          level: 'warn',
          message: 'Could not release the dismissed update',
          context: { error: error instanceof Error ? error.message : String(error) },
        });
      }
    }
  };

  const handleInstall = async () => {
    const pendingUpdate = updateRef.current;
    if (!pendingUpdate) return;
    setIsInstalling(true);
    setInstallError(null);
    setProgress({ downloaded: 0, total: null });
    let downloaded = 0;
    let total: number | null = null;

    try {
      await pendingUpdate.downloadAndInstall((event: DownloadEvent) => {
        if (event.event === 'Started') {
          total = event.data.contentLength ?? null;
          setProgress({ downloaded, total });
        } else if (event.event === 'Progress') {
          downloaded += event.data.chunkLength;
          setProgress({ downloaded, total });
        } else {
          setProgress((current) => current ? { ...current, total: current.total ?? current.downloaded } : null);
        }
      }, { restartAfterInstall: true });

      updateRef.current = null;
      setUpdate(null);
      setProgress(null);
      try {
        await pendingUpdate.close();
      } catch (error) {
        addLog({
          level: 'warn',
          message: 'Update installed, but the update session could not be released',
          context: { error: error instanceof Error ? error.message : String(error) },
        });
      }
      addLog({ level: 'info', message: 'Launcher update installed successfully' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setInstallError(message);
      addLog({ level: 'error', message: 'Could not install launcher update', context: { error: message } });
    } finally {
      setIsInstalling(false);
    }
  };

  if (!update || !showPrompt) return null;

  const progressPercent = progress?.total
    ? Math.min(100, Math.round((progress.downloaded / progress.total) * 100))
    : null;

  return (
    <div className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm">
      <section
        className="w-full max-w-lg rounded-xl border border-border-strong bg-surface p-6 shadow-elevated animate-in"
        role="dialog"
        aria-modal="true"
        aria-labelledby="update-title"
        aria-describedby="update-description"
      >
        <div className="flex items-start justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <Download className="h-5 w-5" aria-hidden="true" />
            </div>
            <div>
              <h2 id="update-title" className="text-title font-semibold">.gg/htrdx update</h2>
              <p className="text-caption text-text-muted">Version {update.version} is ready to install.</p>
            </div>
          </div>
          {!isInstalling && (
            <button type="button" onClick={() => void handleDismiss()} className="btn-ghost btn-icon" aria-label="Later">
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        <div id="update-description" className="mt-4 max-h-40 overflow-y-auto whitespace-pre-wrap text-caption text-text-muted">
          {update.body || 'Install the latest .gg/htrdx improvements and fixes.'}
        </div>

        {isInstalling && progress && (
          <div className="mt-5 space-y-2" role="status" aria-live="polite">
            <div className="flex justify-between text-caption">
              <span>{progressPercent === null ? 'Downloading update…' : `Downloading update: ${progressPercent}%`}</span>
              {progressPercent !== null && <span>{progressPercent}%</span>}
            </div>
            <div
              className="h-2 overflow-hidden rounded-full bg-surface-elevated"
              role="progressbar"
              aria-label="Update download progress"
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={progressPercent ?? 0}
            >
              <div
                className="h-full bg-primary transition-[width] duration-normal"
                style={{ width: `${progressPercent ?? 35}%` }}
              />
            </div>
          </div>
        )}

        {installError && <p className="mt-4 text-caption text-danger" role="alert">{installError}</p>}

        <div className="mt-6 flex justify-end gap-3">
          <button type="button" onClick={() => void handleDismiss()} className="btn-secondary" disabled={isInstalling}>
            Later
          </button>
          <button type="button" onClick={() => void handleInstall()} className="btn-primary" disabled={isInstalling}>
            {isInstalling ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4" />}
            {isInstalling ? 'Installing…' : 'Download and install'}
          </button>
        </div>
      </section>
    </div>
  );
}
