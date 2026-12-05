import { useEffect, useMemo, useRef, useState } from 'react';
import { listen } from '@tauri-apps/api/event';
import { isTauri } from '@tauri-apps/api/core';
import { AlertCircle, CheckCircle2, Download, Pause, Play, RotateCcw, Trash2, X } from 'lucide-react';
import { AnchoredPopover } from './AnchoredPopover';
import { useAppStore } from '../stores/appStore';
import type { DownloadItem } from '../types';
import { cancelDownload, clearFinishedDownloads, listDownloads, pauseDownload, resumeDownload, retryDownload } from '../tauri-commands';

function formatBytes(bytes: number | null | undefined): string {
  if (!bytes || bytes < 0) return '—';
  const units = ['B', 'KB', 'MB', 'GB'];
  let value = bytes;
  let unitIndex = 0;
  while (value >= 1024 && unitIndex < units.length - 1) {
    value /= 1024;
    unitIndex += 1;
  }
  return `${value < 10 && unitIndex > 0 ? value.toFixed(1) : Math.round(value)} ${units[unitIndex]}`;
}

function statusLabel(status: DownloadItem['status']): string {
  return status === 'queued' ? 'Queued'
    : status === 'downloading' ? 'Downloading'
      : status === 'paused' ? 'Paused'
        : status === 'completed' ? 'Completed'
          : status === 'cancelled' ? 'Cancelled'
            : 'Failed';
}

export function DownloadsPopover() {
  const { activePopoverId, setActivePopover, addLog } = useAppStore();
  const buttonRef = useRef<HTMLButtonElement>(null);
  const [items, setItems] = useState<DownloadItem[]>([]);
  const open = activePopoverId === 'top-downloads';
  const onClose = () => setActivePopover(null);
  const activeCount = useMemo(
    () => items.filter((item) => item.status === 'queued' || item.status === 'downloading').length,
    [items],
  );
  const clearableCount = items.length - activeCount - items.filter((item) => item.status === 'paused').length;

  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen<DownloadItem>('htr-download-progress', ({ payload }) => {
      if (!active) return;
      setItems((current) => {
        const index = current.findIndex((item) => item.id === payload.id);
        if (index < 0) return [payload, ...current];
        const next = [...current];
        next[index] = payload;
        return next;
      });
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      addLog({
        level: 'warn',
        message: 'Could not receive download progress updates',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    });
    void listDownloads().then((downloads) => {
      if (active) setItems((current) => {
        const byId = new Map(downloads.map((item) => [item.id, item]));
        current.forEach((item) => byId.set(item.id, item));
        return Array.from(byId.values()).reverse();
      });
    }).catch((error: unknown) => {
      if (active) {
        addLog({
          level: 'warn',
          message: 'Could not load the download queue',
          context: { error: error instanceof Error ? error.message : String(error) },
        });
      }
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog]);

  const runAction = async (label: string, action: () => Promise<void>) => {
    try {
      await action();
    } catch (error) {
      addLog({
        level: 'warn',
        message: `Could not ${label}`,
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    }
  };

  const clearFinished = async () => {
    await runAction('clear completed downloads', async () => {
      await clearFinishedDownloads();
      setItems((current) => current.filter(
        (item) => item.status === 'queued' || item.status === 'downloading' || item.status === 'paused',
      ));
    });
  };

  return (
    <>
      <button
        ref={buttonRef}
        type="button"
        className="btn-icon relative h-9 w-9"
        aria-label={activeCount ? `Downloads, ${activeCount} active` : 'Downloads'}
        aria-expanded={open}
        aria-controls="top-downloads-popover"
        onClick={() => setActivePopover(open ? null : 'top-downloads')}
      >
        <Download className="h-4 w-4" aria-hidden="true" />
        {activeCount > 0 && (
          <span className="absolute -right-1 -top-1 grid h-4 min-w-4 place-items-center rounded-full bg-primary px-1 text-[10px] font-semibold" style={{ color: 'var(--accent-contrast)' }} aria-hidden="true">
            {activeCount > 9 ? '9+' : activeCount}
          </span>
        )}
      </button>
      <AnchoredPopover
        id="top-downloads-popover"
        label="Downloads"
        anchor={buttonRef.current}
        open={open}
        onClose={onClose}
        width={420}
        align="right"
        className="p-3"
      >
    <div className="space-y-3">
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-title font-semibold">Downloads</h2>
          <p className="text-caption text-text-muted">
            {activeCount ? `${activeCount} active` : 'No active downloads'}
          </p>
        </div>
        <div className="flex items-center gap-1">
          <button
            type="button"
            className="btn-icon"
            aria-label="Clear recent downloads"
            title="Clear recent downloads"
            disabled={clearableCount <= 0}
            onClick={() => void clearFinished()}
          >
            <Trash2 className="h-4 w-4" />
          </button>
          <button type="button" className="btn-icon" aria-label="Close downloads" onClick={onClose}>
            <X className="h-4 w-4" />
          </button>
        </div>
      </div>
      {items.length === 0 ? (
        <div className="rounded-lg border border-border bg-surface-elevated p-5 text-center">
          <Download className="mx-auto mb-2 h-5 w-5 text-text-subtle" aria-hidden="true" />
          <p className="text-caption text-text-muted">Your downloads will appear here.</p>
        </div>
      ) : (
        <div className="max-h-[55vh] space-y-2 overflow-y-auto">
          {items.map((item) => {
            const progress = item.totalBytes
              ? Math.min(100, Math.round((item.downloadedBytes / item.totalBytes) * 100))
              : 0;
            const canPause = item.status === 'queued' || item.status === 'downloading';
            const canResume = item.status === 'paused';
            const canCancel = canPause || canResume;
            return (
              <article key={item.id} className="rounded-lg border border-border bg-surface-elevated p-3">
                <div className="flex items-start gap-2">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-small font-medium" title={item.name}>{item.name}</p>
                    <p className="mt-0.5 text-caption text-text-muted">
                      {statusLabel(item.status)} · {formatBytes(item.downloadedBytes)}
                      {item.totalBytes ? ` / ${formatBytes(item.totalBytes)}` : ''}
                      {item.status === 'downloading' ? ` · ${formatBytes(item.bytesPerSecond)}/s` : ''}
                    </p>
                  </div>
                  {item.status === 'failed' && <AlertCircle className="h-4 w-4 shrink-0 text-danger" aria-label="Download failed" />}
                  {item.status === 'completed' && <CheckCircle2 className="h-4 w-4 shrink-0 text-success" aria-label="Download completed" />}
                  {canPause && (
                    <button type="button" className="btn-icon" aria-label={`Pause ${item.name}`} onClick={() => void runAction('pause download', () => pauseDownload(item.id))}>
                      <Pause className="h-3.5 w-3.5" />
                    </button>
                  )}
                  {canResume && (
                    <button type="button" className="btn-icon" aria-label={`Resume ${item.name}`} onClick={() => void runAction('resume download', () => resumeDownload(item.id))}>
                      <Play className="h-3.5 w-3.5" />
                    </button>
                  )}
                  {(item.status === 'failed' || item.status === 'cancelled') && (
                    <button type="button" className="btn-icon" aria-label={`Retry ${item.name}`} onClick={() => void runAction('retry download', () => retryDownload(item.id))}>
                      <RotateCcw className="h-3.5 w-3.5" />
                    </button>
                  )}
                  {canCancel && (
                    <button type="button" className="btn-icon text-danger" aria-label={`Cancel ${item.name}`} onClick={() => void runAction('cancel download', () => cancelDownload(item.id))}>
                      <X className="h-3.5 w-3.5" />
                    </button>
                  )}
                </div>
                <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-border" role="progressbar" aria-valuenow={progress} aria-valuemin={0} aria-valuemax={100} aria-label={`${item.name} progress`}>
                  <div
                    className={`h-full rounded-full transition-[width] duration-200 ${item.status === 'failed' ? 'bg-danger' : 'bg-primary'}`}
                    style={{ width: item.status === 'completed' ? '100%' : `${progress}%` }}
                  />
                </div>
                {item.error && <p className="mt-2 break-words text-caption text-danger">{item.error}</p>}
              </article>
            );
          })}
        </div>
      )}
    </div>
      </AnchoredPopover>
    </>
  );
}
