import { Newspaper } from 'lucide-react';
import { LauncherNews } from '../components/LauncherNews';
import { useAppStore } from '../stores/appStore';

export function NewsScreen() {
  const { settings } = useAppStore();

  return (
    <div className="mx-auto max-w-6xl space-y-6 animate-in">
      <header className="flex items-start gap-4 border-b border-border pb-5">
        <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Newspaper className="h-6 w-6" aria-hidden="true" />
        </div>
        <div>
          <h1 className="text-heading font-semibold">News</h1>
          <p className="mt-1 text-caption text-text-muted">
            Recent launcher and client changes, plus announcements from your configured feed.
          </p>
        </div>
      </header>
      <section className="space-y-3" aria-labelledby="recent-changes-title">
        <div>
          <h2 id="recent-changes-title" className="text-title font-semibold">Recent changes</h2>
          <p className="text-caption text-text-muted">A quick summary of the latest updates.</p>
        </div>
        <ul className="list-disc space-y-2 pl-5 text-small text-text-muted">
          <li>Apply theme-accent buttons across HTR screens, restore the vanilla pause-menu position, and reduce the watermark.</li>
          <li>Closing the launcher window now keeps it running in the system tray, with an explicit tray-menu quit action.</li>
          <li>Recent downloads can be cleared without interrupting active or paused downloads.</li>
          <li>Mod installation dialogs now size their scrollable content to fit the available screen height.</li>
          <li>In-game background images can be uploaded and removed from the image library, and HTR settings keep the game visible behind the theme.</li>
          <li>Module hover rendering avoids per-frame boxed hover-state allocations, and particle overrides are refreshed once per tick.</li>
          <li>Minecraft 26.2 now has its own Fabric client build alongside the preserved 1.21.11 build.</li>
          <li>Profiles use version-specific game folders, so 26.2 mods stay separate from the Default 1.21.11 mods.</li>
          <li>The Mods page follows the active profile and filters Modrinth and CurseForge results for its Minecraft version.</li>
          <li>Updated 26.2 menus, fonts, and loading behavior, and fixed crashes in the Mods and keybind screens.</li>
          <li>Improved both HTR client versions with visible title icons, consistent accent buttons, readable keybind names, and a smaller pause-menu watermark.</li>
        </ul>
      </section>
      <LauncherNews feedUrl={settings.newsFeedUrl} maxItems={12} />
    </div>
  );
}
