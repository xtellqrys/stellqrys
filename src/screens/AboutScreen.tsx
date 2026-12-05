import { ExternalLink, Play, Copy } from 'lucide-react';
import { useAppStore } from '../stores/appStore';
import { openExternal, showMessage } from '../tauri-commands';
import packageJson from '../../package.json';
import { themeOptions } from '../lib/themes';

export function AboutScreen() {
  const { settings, addLog } = useAppStore();

  const openMinecraftDownload = async () => {
    try {
      await openExternal('https://www.minecraft.net/download');
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to open Minecraft download page', context: { error } });
    }
  };

  const copyToClipboard = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      showMessage({ title: 'Copied', message: 'Configuration data copied to the clipboard.', kind: 'info' });
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to copy configuration data', context: { error } });
      showMessage({ title: 'Copy Failed', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    }
  };

  // [FIXED] Export actual localStorage key/value data instead of serializing the Storage object.
  const storeData = Object.fromEntries(
    Array.from({ length: localStorage.length }, (_, index) => localStorage.key(index))
      .filter((key): key is string => key !== null)
      .map((key) => [key, localStorage.getItem(key)]),
  );

  return (
    <div className="max-w-6xl mx-auto space-y-6 animate-in">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-heading font-semibold">About</h1>
          <p className="text-body text-text-muted">Information about .gg/htrdx</p>
        </div>
        {/* [FIXED] Link to a stable official download page instead of a placeholder repository. */}
        <button onClick={() => void openMinecraftDownload()} className="btn-secondary btn-icon" aria-label="Open Minecraft download page">
          <ExternalLink className="h-4 w-4" />
        </button>
      </div>

      {/* [CHANGED] Describe only the currently supported launcher features and integrations. */}
      <section className="card-elevated p-6 space-y-4">
        <div className="flex items-center gap-4">
          <div className="flex h-16 w-16 items-center justify-center rounded-xl bg-primary/20 text-primary">
            <Play className="h-8 w-8" />
          </div>
          <div>
            <h2 className="text-title font-semibold">.gg/htrdx</h2>
            <p className="text-caption text-text-muted">Version {packageJson.version}</p>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-6 md:grid-cols-3">
          <div className="space-y-3">
            <div>
              <p className="text-caption text-text-muted">Author</p>
              <p className="font-medium">Tan</p>
            </div>
            <div>
              <p className="text-caption text-text-muted">License</p>
              <p className="font-medium">Not selected</p>
            </div>
            <div>
              <p className="text-caption text-text-muted">Platform</p>
              <p className="font-medium">Windows desktop</p>
            </div>
          </div>

          <div className="space-y-3">
            <div>
              <p className="text-caption text-text-muted">Built with</p>
              <ul className="space-y-1 text-caption text-text-muted">
                <li>Tauri 2.x</li>
                <li>React 18</li>
                <li>TypeScript</li>
                <li>Vite</li>
                <li>Zustand</li>
                <li>Tailwind CSS</li>
                <li>lucide-react</li>
              </ul>
            </div>
            <div>
              <p className="text-caption text-text-muted">Key Features</p>
              <ul className="space-y-1 text-caption text-text-muted">
                <li>Microsoft authentication and local offline profiles</li>
                <li>Minecraft version selection via Mojang API</li>
                <li>Custom texture pack support</li>
                <li>Modrinth mod search and Fabric loader setup</li>
                <li>Verified 1.21.11 HTR Client bundled optimizations and optional extras</li>
                <li>Theme customization ({themeOptions.map((theme) => theme.label).join(', ')})</li>
                <li>Profile management</li>
                <li>Live launch logging</li>
                <li>Diagnostics export</li>
              </ul>
            </div>
          </div>
        </div>
      </section>

      <section className="card-elevated p-6 space-y-4">
        <h2 className="text-title font-semibold mb-4">Configuration Files</h2>

        <div className="space-y-3">
          <div className="flex items-center justify-between text-caption text-text-muted">
            <span>App config</span>
            <button onClick={() => void copyToClipboard(JSON.stringify(settings, null, 2))} className="btn-secondary btn-icon hover:text-primary" aria-label="Copy config">
              <Copy className="h-4 w-4" />
            </button>
          </div>
          <div className="flex gap-2">
            <span className="break-all rounded bg-surface/50 px-2 py-1 font-mono text-xs" title={Object.keys(settings).join(', ')}>
              {Object.keys(settings).join(', ')}
            </span>
          </div>
        </div>

        <div className="flex items-center justify-between text-caption text-text-muted">
          <span>Store data</span>
          <button onClick={() => void copyToClipboard(JSON.stringify(storeData, null, 2))} className="btn-secondary btn-icon hover:text-primary" aria-label="Copy localStorage">
            <Copy className="h-4 w-4" />
          </button>
        </div>
        <div className="flex gap-2">
          <span className="font-mono text-xs bg-surface/50 px-2 py-1 rounded">{localStorage.length} items</span>
        </div>
      </section>

      <section className="card-elevated p-6 space-y-4">
        <h2 className="text-title font-semibold mb-4">Technical Details</h2>

        <div className="grid grid-cols-2 gap-4">
          <div>
            <p className="text-caption text-text-muted">Node.js</p>
            <p className="font-mono text-xs bg-surface/50 px-2 py-1 rounded">LTS</p>
          </div>
          <div>
            <p className="text-caption text-text-muted">Tauri</p>
            <p className="font-mono text-xs bg-surface/50 px-2 py-1 rounded">2.x</p>
          </div>
          <div>
            <p className="text-caption text-text-muted">Minecraft</p>
            <p className="font-mono text-xs bg-surface/50 px-2 py-1 rounded">Java Edition • PistonMeta</p>
          </div>
          <div>
            <p className="text-caption text-text-muted">Mod platform</p>
            <p className="font-mono text-xs bg-surface/50 px-2 py-1 rounded">Modrinth • Fabric</p>
          </div>
        </div>

        <div className="mt-6 pt-6 border-t border-border">
          <p className="text-caption text-text-muted">Minecraft authentication</p>
          <p className="font-mono text-xs bg-surface/50 px-2 py-1 rounded">Microsoft account required for online play</p>
        </div>
      </section>
    </div>
  );
}