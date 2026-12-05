import { useEffect, useState } from 'react';
import { AlertCircle, ArrowUpRight, Loader2, Newspaper, RefreshCw } from 'lucide-react';
import { useAppStore } from '../stores/appStore';
import { openExternal, showMessage } from '../tauri-commands';

interface LauncherNewsItem {
  title: string;
  description: string;
  imageUrl: string;
  url?: string;
  publishedAt?: string;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function requireHttpsUrl(value: unknown, field: string, index: number): string {
  if (typeof value !== 'string') {
    throw new Error(`Announcement ${index + 1} is missing ${field}.`);
  }
  let url: URL;
  try {
    url = new URL(value);
  } catch {
    throw new Error(`Announcement ${index + 1} has an invalid ${field} URL.`);
  }
  if (url.protocol !== 'https:' || url.username || url.password) {
    throw new Error(`Announcement ${index + 1} must use a credential-free HTTPS ${field} URL.`);
  }
  return url.href;
}

function parseFeed(payload: unknown): LauncherNewsItem[] {
  if (!isRecord(payload) || !Array.isArray(payload.items)) {
    throw new Error('The feed must be a JSON object with an "items" array.');
  }
  if (payload.items.length > 50) {
    throw new Error('The feed contains too many announcements (maximum 50).');
  }

  return payload.items.map((item, index) => {
    if (!isRecord(item) || typeof item.title !== 'string' || !item.title.trim() ||
      typeof item.description !== 'string' || !item.description.trim()) {
      throw new Error(`Announcement ${index + 1} needs a title and description.`);
    }
    const imageUrl = requireHttpsUrl(item.imageUrl, 'image', index);
    const url = item.url === undefined || item.url === ''
      ? undefined
      : requireHttpsUrl(item.url, 'link', index);
    const publishedAt = item.publishedAt;
    if (publishedAt !== undefined && (
      typeof publishedAt !== 'string' || !Number.isFinite(Date.parse(publishedAt))
    )) {
      throw new Error(`Announcement ${index + 1} has an invalid publishedAt date.`);
    }

    return {
      title: item.title.trim(),
      description: item.description.trim(),
      imageUrl,
      url,
      publishedAt,
    };
  });
}

function NewsCard({ item }: { item: LauncherNewsItem }) {
  const [imageFailed, setImageFailed] = useState(false);
  const publishedAt = item.publishedAt
    ? new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' }).format(new Date(item.publishedAt))
    : null;
  const itemUrl = item.url;

  return (
    <article className="news-card glass-surface overflow-hidden rounded-lg">
      <div className="relative aspect-[16/9] bg-surface-elevated">
        {imageFailed ? (
          <div className="flex h-full items-center justify-center text-text-subtle" aria-label="Announcement image unavailable">
            <Newspaper className="h-8 w-8" aria-hidden="true" />
          </div>
        ) : (
          <img
            src={item.imageUrl}
            alt=""
            className="h-full w-full object-cover"
            loading="lazy"
            onError={() => setImageFailed(true)}
          />
        )}
      </div>
      <div className="space-y-2 p-4">
        <div className="flex items-start justify-between gap-3">
          <h3 className="line-clamp-2 font-semibold leading-snug" title={item.title}>{item.title}</h3>
          {publishedAt && <time className="shrink-0 text-caption text-text-subtle">{publishedAt}</time>}
        </div>
        <p className="line-clamp-3 text-caption text-text-muted">{item.description}</p>
        {itemUrl && (
          <button
            type="button"
            onClick={() => void openExternal(itemUrl).catch(async (error: unknown) => {
              await showMessage({
                title: 'Could Not Open Announcement',
                message: error instanceof Error ? error.message : String(error),
                kind: 'error',
              });
            })}
            className="inline-flex items-center gap-1 text-small font-medium text-primary hover:text-primary-hover focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
          >
            Read more <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
          </button>
        )}
      </div>
    </article>
  );
}

export function LauncherNews({ feedUrl, maxItems = 3 }: { feedUrl?: string; maxItems?: number }) {
  const { addLog, setActiveTab } = useAppStore();
  const [items, setItems] = useState<LauncherNewsItem[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const normalizedUrl = feedUrl?.trim() || '';

  useEffect(() => {
    if (!normalizedUrl) {
      setItems([]);
      setError(null);
      setIsLoading(false);
      return;
    }

    let url: URL;
    try {
      url = new URL(normalizedUrl);
      if (url.protocol !== 'https:' || url.username || url.password) {
        throw new Error('The announcements feed must be a credential-free HTTPS URL.');
      }
    } catch (cause) {
      const message = cause instanceof Error ? cause.message : 'Enter a valid HTTPS feed URL.';
      setItems([]);
      setError(message);
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    let timedOut = false;
    const timeout = window.setTimeout(() => {
      timedOut = true;
      controller.abort();
    }, 10000);
    setIsLoading(true);
    setError(null);

    void (async () => {
      try {
        const response = await fetch(url.href, {
          headers: { Accept: 'application/json' },
          credentials: 'omit',
          signal: controller.signal,
        });
        if (!response.ok) throw new Error(`The announcements feed returned HTTP ${response.status}.`);
        const body = await response.text();
        if (body.length > 500_000) throw new Error('The announcements feed is larger than 500 KB.');
        const parsedItems = parseFeed(JSON.parse(body) as unknown);
        setItems(parsedItems);
      } catch (cause) {
        if (controller.signal.aborted && !timedOut) return;
        const message = timedOut
          ? 'The announcements feed timed out.'
          : cause instanceof Error
            ? cause.message
            : 'Could not load the announcements feed.';
        setItems([]);
        setError(message);
        addLog({ level: 'warn', message: 'Could not load launcher announcements', context: { error: message } });
      } finally {
        window.clearTimeout(timeout);
        if (!controller.signal.aborted || timedOut) setIsLoading(false);
      }
    })();

    return () => {
      window.clearTimeout(timeout);
      controller.abort();
    };
  }, [addLog, normalizedUrl, reloadKey]);

  return (
    <section className="space-y-3" aria-labelledby="launcher-news-title">
      <div className="flex items-center justify-between gap-3">
        <div>
          <h2 id="launcher-news-title" className="text-title font-semibold">Latest</h2>
          <p className="text-caption text-text-muted">Announcements from your configured feed.</p>
        </div>
        {normalizedUrl && (
          <button
            type="button"
            onClick={() => setReloadKey((key) => key + 1)}
            disabled={isLoading}
            className="btn-secondary btn-icon"
            aria-label="Refresh announcements"
            title="Refresh announcements"
          >
            {isLoading ? <Loader2 className="h-4 w-4 animate-spin" /> : <RefreshCw className="h-4 w-4" />}
          </button>
        )}
      </div>

      {isLoading ? (
        <div className="grid gap-3 md:grid-cols-3" role="status" aria-label="Loading announcements">
          {[0, 1, 2].map((item) => (
            <div key={item} className="news-card glass-surface overflow-hidden rounded-lg">
              <div className="aspect-[16/9] animate-pulse bg-surface-elevated" />
              <div className="space-y-3 p-4">
                <div className="h-4 w-2/3 animate-pulse rounded bg-surface-elevated" />
                <div className="h-3 w-full animate-pulse rounded bg-surface-elevated" />
                <div className="h-3 w-4/5 animate-pulse rounded bg-surface-elevated" />
              </div>
            </div>
          ))}
        </div>
      ) : error ? (
        <div className="flex items-start gap-3 rounded-lg border border-danger/40 bg-danger-muted p-4" role="alert">
          <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-danger" aria-hidden="true" />
          <div className="min-w-0 flex-1">
            <p className="font-medium">Announcements unavailable</p>
            <p className="mt-1 break-words text-caption text-text-muted">{error}</p>
          </div>
          <button type="button" className="btn-secondary shrink-0" onClick={() => setReloadKey((key) => key + 1)}>
            Retry
          </button>
        </div>
      ) : items.length > 0 ? (
        <div className="grid gap-3 md:grid-cols-3">
          {items.slice(0, maxItems).map((item, index) => (
            <NewsCard key={`${item.url || item.imageUrl}-${index}`} item={item} />
          ))}
        </div>
      ) : normalizedUrl ? (
        <div className="news-card glass-surface rounded-lg px-5 py-6 text-center">
          <Newspaper className="mx-auto mb-2 h-6 w-6 text-text-subtle" aria-hidden="true" />
          <p className="text-small text-text-muted">No announcements right now.</p>
        </div>
      ) : (
        <div className="news-card glass-surface flex flex-col items-center gap-3 rounded-lg border-dashed border-border-strong px-5 py-6 text-center sm:flex-row sm:justify-between sm:text-left">
          <div>
            <p className="font-medium">No announcements feed configured</p>
            <p className="text-caption text-text-muted">Add an HTTPS JSON feed in Settings to show launcher news here.</p>
          </div>
          <button type="button" className="btn-secondary shrink-0" onClick={() => setActiveTab('settings')}>
            Open settings
          </button>
        </div>
      )}
    </section>
  );
}
