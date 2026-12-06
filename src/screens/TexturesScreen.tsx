import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Download, ExternalLink, FolderOpen, Image, Loader2, RefreshCw } from 'lucide-react';
import { isTauri } from '@tauri-apps/api/core';
import { getCurrentWebview } from '@tauri-apps/api/webview';
import { useAppStore, useProfileStore } from '../stores/appStore';
import { getMinecraftVersion, getVersionedGameDirectory } from '../lib/htrVersions';
import {
  copyTexturePackToGameDir,
  downloadTexturePackFromUrl,
  getMinecraftDirectory,
  listResourcePacks,
  selectDirectory,
  selectFile,
  setResourcePackEnabled,
  openExternal,
  showMessage,
  validateTexturePack,
  type InstalledResourcePack,
} from '../tauri-commands';

export function TexturesScreen({ embedded = false }: { embedded?: boolean }) {
  const { settings, addLog, updateSettings } = useAppStore();
  const { profiles, activeProfileId, updateProfile } = useProfileStore();
  const activeProfile = profiles.find((profile) => profile.id === activeProfileId);
  const [gameDir, setGameDir] = useState('');
  const [packs, setPacks] = useState<InstalledResourcePack[]>([]);
  const [isLoading, setIsLoading] = useState(false);
  const [isDraggingOver, setIsDraggingOver] = useState(false);
  const dropZoneRef = useRef<HTMLDivElement>(null);
  const [url, setUrl] = useState('');
  const orderedPacks = useMemo(
    () => [...packs].sort((left, right) => Number(right.enabled) - Number(left.enabled) || left.name.localeCompare(right.name)),
    [packs],
  );

  const refreshPacks = useCallback(async (directory: string) => {
    setIsLoading(true);
    try {
      setPacks(await listResourcePacks(directory));
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to load installed resource packs', context: { error } });
      showMessage({ title: 'Resource Packs', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    } finally {
      setIsLoading(false);
    }
  }, [addLog]);

  useEffect(() => {
    let cancelled = false;
    const resolveDirectory = async () => {
      try {
        const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
        const directory = activeProfile
          ? getVersionedGameDirectory(baseDirectory, getMinecraftVersion(activeProfile.versionId))
          : baseDirectory;
        if (cancelled) return;
        setGameDir(directory);
        await refreshPacks(directory);
      } catch (error) {
        if (!cancelled) {
          addLog({ level: 'error', message: 'Failed to locate the Minecraft directory', context: { error } });
          showMessage({ title: 'Minecraft Directory', message: error instanceof Error ? error.message : String(error), kind: 'error' });
        }
      }
    };
    void resolveDirectory();
    return () => { cancelled = true; };
  }, [activeProfile?.gameDir, settings.game.gameDirectory, addLog, refreshPacks]);

  const installDroppedPacks = useCallback(async (paths: string[]) => {
    if (!gameDir) return;
    let installed = 0;
    for (const source of paths) {
      try {
        const validation = await validateTexturePack(source);
        if (!validation.isValid) continue;
        await copyTexturePackToGameDir(source, gameDir);
        installed += 1;
      } catch (error) {
        addLog({ level: 'error', message: `Failed to install dropped resource pack "${source}"`, context: { error } });
      }
    }
    await refreshPacks(gameDir);
    if (installed > 0) {
      showMessage({
        title: 'Resource Packs Added',
        message: `Added ${installed} resource pack${installed === 1 ? '' : 's'} to this profile.`,
        kind: 'info',
      });
    }
  }, [addLog, gameDir, refreshPacks]);

  const isPositionOverDropZone = useCallback((position: { x: number; y: number }) => {
    const bounds = dropZoneRef.current?.getBoundingClientRect();
    if (!bounds) return false;
    const scale = window.devicePixelRatio || 1;
    const x = position.x / scale;
    const y = position.y / scale;
    return x >= bounds.left && x <= bounds.right && y >= bounds.top && y <= bounds.bottom;
  }, []);

  useEffect(() => {
    if (!isTauri()) return;
    let unlisten: (() => void) | undefined;
    let disposed = false;
    void getCurrentWebview().onDragDropEvent((event) => {
      const payload = event.payload;
      if (payload.type === 'enter' || payload.type === 'over') {
        setIsDraggingOver(isPositionOverDropZone(payload.position));
      } else if (payload.type === 'leave') {
        setIsDraggingOver(false);
      } else {
        const droppedOnZone = isPositionOverDropZone(payload.position);
        setIsDraggingOver(false);
        if (droppedOnZone) void installDroppedPacks(payload.paths);
      }
    }).then((dispose) => {
      if (disposed) dispose();
      else unlisten = dispose;
    }).catch((error) => {
      addLog({ level: 'error', message: 'Could not enable texture pack drag and drop', context: { error } });
    });
    return () => {
      disposed = true;
      unlisten?.();
    };
  }, [addLog, installDroppedPacks, isPositionOverDropZone]);

  const installLocalPack = async (directory: boolean) => {
    try {
      const source = await selectFile({
        title: directory ? 'Select Resource Pack Folder' : 'Select Resource Pack ZIP',
        filters: directory ? [] : [{ name: 'Resource Packs', extensions: ['zip'] }],
        directory,
      });
      if (!source) return;
      const validation = await validateTexturePack(source);
      if (!validation.isValid) {
        showMessage({ title: 'Invalid Resource Pack', message: 'The selected file or folder does not contain a valid pack.mcmeta.', kind: 'warning' });
        return;
      }
      await copyTexturePackToGameDir(source, gameDir);
      addLog({ level: 'info', message: `Installed resource pack "${validation.name}"` });
      await refreshPacks(gameDir);
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to install resource pack', context: { error } });
      showMessage({ title: 'Install Failed', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    }
  };

  const installFromUrl = async () => {
    try {
      const parsed = new URL(url.trim());
      if (parsed.protocol !== 'https:') throw new Error('Resource pack downloads must use HTTPS.');
      await downloadTexturePackFromUrl(gameDir, parsed.toString());
      setUrl('');
      await refreshPacks(gameDir);
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to download resource pack', context: { error } });
      showMessage({ title: 'Download Failed', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    }
  };

  const chooseGameDirectory = async () => {
    try {
      const directory = await selectDirectory('Select Minecraft Game Directory');
      if (!directory) return;
      setGameDir(directory);
      // [FIXED] Keep the chosen instance directory consistent across Play, Mods, and Textures.
      if (activeProfile) {
        updateProfile(activeProfile.id, { gameDir: directory });
      } else {
        updateSettings({ game: { ...settings.game, gameDirectory: directory } });
      }
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to select a game directory', context: { error } });
      showMessage({ title: 'Game Directory', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    }
  };

  const browsePacks = async () => {
    try {
      await openExternal('https://packsmc.com');
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not open PacksMC', context: { error: message } });
      showMessage({ title: 'Could Not Open PacksMC', message, kind: 'error' });
    }
  };

  const togglePack = async (pack: InstalledResourcePack) => {
    try {
      await setResourcePackEnabled(gameDir, pack.name, !pack.enabled);
      await refreshPacks(gameDir);
    } catch (error) {
      addLog({ level: 'error', message: `Failed to update resource pack "${pack.name}"`, context: { error } });
      showMessage({ title: 'Resource Pack', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    }
  };

  // [ADDED] Pack files and enabled state are kept in the selected Minecraft instance.
  return (
    <div className={embedded ? 'space-y-4' : 'max-w-5xl mx-auto space-y-6 animate-in'}>
      {!embedded && (
        <div className="flex items-center justify-between gap-4">
          <div>
            <h1 className="text-heading font-semibold">Textures</h1>
            <p className="text-body text-text-muted">Install and enable Minecraft resource packs.</p>
          </div>
          <button onClick={() => void refreshPacks(gameDir)} disabled={!gameDir || isLoading} className="btn-secondary btn-icon" aria-label="Refresh resource packs">
            {isLoading ? <Loader2 className="h-4 w-4 animate-spin" /> : <RefreshCw className="h-4 w-4" />}
          </button>
        </div>
      )}

      <section className="card-elevated p-6 space-y-4">
        <div className="flex items-center justify-between gap-3">
          <div className="min-w-0">
            <h2 className="text-title font-semibold">Game Directory</h2>
            <p className="truncate text-caption text-text-muted">{gameDir || 'Locating Minecraft directory…'}</p>
          </div>
          <div className="flex shrink-0 flex-wrap gap-2">
            <button type="button" onClick={() => void chooseGameDirectory()} className="btn-secondary">
              <FolderOpen className="mr-2 h-4 w-4" /> Change
            </button>
            <button type="button" onClick={() => void browsePacks()} className="btn-secondary">
              <ExternalLink className="mr-2 h-4 w-4" /> Browse packs
            </button>
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <button onClick={() => void installLocalPack(false)} disabled={!gameDir} className="btn-primary">
            <Image className="mr-2 h-4 w-4" /> Add ZIP
          </button>
          <button onClick={() => void installLocalPack(true)} disabled={!gameDir} className="btn-secondary">
            <FolderOpen className="mr-2 h-4 w-4" /> Add Folder
          </button>
        </div>
        <div
          ref={dropZoneRef}
          role="region"
          aria-label="Drag a ZIP file or folder here to add a texture pack"
          className={`rounded-lg border border-dashed p-5 text-center transition-colors ${
            isDraggingOver ? 'border-primary bg-primary/10' : 'border-border bg-surface'
          }`}
        >
          <Image className="mx-auto h-6 w-6 text-text-muted" />
          <p className="mt-2 font-medium">{isDraggingOver ? 'Drop to add texture pack' : 'Drag a ZIP here'}</p>
          <p className="mt-1 text-caption text-text-muted">Or drag a resource-pack folder into this area.</p>
        </div>
        <div className="flex flex-col gap-2 sm:flex-row">
          <input
            type="url"
            value={url}
            onChange={(event) => setUrl(event.target.value)}
            placeholder="https://example.com/resource-pack.zip"
            className="input flex-1"
            aria-label="Resource pack download URL"
          />
          <button onClick={() => void installFromUrl()} disabled={!gameDir || !url.trim()} className="btn-secondary">
            <Download className="mr-2 h-4 w-4" /> Download URL
          </button>
        </div>
      </section>

      <section className="card-elevated p-6 space-y-4">
        <h2 className="text-title font-semibold">Installed Resource Packs</h2>
        {packs.length === 0 ? (
          <p className="text-body text-text-muted">{isLoading ? 'Loading packs…' : 'No packs installed in this game directory.'}</p>
        ) : (
          <ul className="space-y-2">
            {orderedPacks.map((pack) => (
              <li key={pack.name} className="flex items-center justify-between gap-4 rounded-lg border border-border p-3">
                <span className="min-w-0 truncate font-medium">{pack.name}</span>
                <label className="flex shrink-0 items-center gap-2 text-small text-text-muted">
                  <input
                    type="checkbox"
                    checked={pack.enabled}
                    onChange={() => void togglePack(pack)}
                    aria-label={`${pack.enabled ? 'Disable' : 'Enable'} ${pack.name}`}
                    className="h-4 w-4 accent-primary"
                  />
                  {pack.enabled ? 'Enabled' : 'Disabled'}
                </label>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
