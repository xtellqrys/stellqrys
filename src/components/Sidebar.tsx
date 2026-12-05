import { useEffect, useState } from 'react';
import { useAppStore } from '../stores/appStore';
import { Play, SquareUser, Settings, Image, Info, ChevronLeft, ChevronRight, Puzzle, Shirt, Newspaper, Compass } from 'lucide-react';
import { TypingWordmark } from './TypingWordmark';
import appPackage from '../../package.json';
import type { TabId } from '../types';

const primaryTabs: Array<{ id: TabId; label: string; icon: typeof Play }> = [
  { id: 'play', label: 'Play', icon: Play },
  { id: 'profiles', label: 'Profiles', icon: SquareUser },
];
const libraryTabs: Array<{ id: TabId; label: string; icon: typeof Play }> = [
  { id: 'mods', label: 'Mods', icon: Puzzle },
  { id: 'find-mods', label: 'Find Mods', icon: Compass },
  { id: 'textures', label: 'Textures', icon: Image },
  { id: 'skins', label: 'Skins', icon: Shirt },
];
const utilityTabs: Array<{ id: TabId; label: string; icon: typeof Play }> = [
  { id: 'news', label: 'News', icon: Newspaper },
  { id: 'settings', label: 'Settings', icon: Settings },
  { id: 'about', label: 'About', icon: Info },
];

const COLLAPSE_BREAKPOINT = 900;

export function Sidebar() {
  const { activeTab, setActiveTab, isSidebarCollapsed, toggleSidebar, settings } = useAppStore();
  const [isNarrow, setIsNarrow] = useState(() => window.innerWidth <= COLLAPSE_BREAKPOINT);
  const [prefersReducedMotion, setPrefersReducedMotion] = useState(
    () => window.matchMedia('(prefers-reduced-motion: reduce)').matches,
  );

  useEffect(() => {
    const onResize = () => {
      setIsNarrow(window.innerWidth <= COLLAPSE_BREAKPOINT);
    };
    onResize();
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);

  useEffect(() => {
    const mediaQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
    const onPreferenceChange = (event: MediaQueryListEvent) => setPrefersReducedMotion(event.matches);
    mediaQuery.addEventListener('change', onPreferenceChange);
    return () => mediaQuery.removeEventListener('change', onPreferenceChange);
  }, []);

  const collapsed = isSidebarCollapsed || isNarrow;

  const renderTab = ({ id, label, icon: Icon }: { id: TabId; label: string; icon: typeof Play }) => {
    const selected = id === 'profiles'
      ? activeTab === 'profiles' || activeTab === 'accounts'
      : activeTab === id;
    return (
      <button
        key={id}
        onClick={() => setActiveTab(id)}
        className={`w-full ${collapsed ? 'justify-center px-0' : ''} ${
          selected ? 'sidebar-item-active' : 'sidebar-item'
        }`}
        aria-current={selected ? 'page' : undefined}
        aria-label={label}
        title={collapsed ? label : undefined}
      >
        <Icon className="h-5 w-5 shrink-0" aria-hidden="true" />
        {!collapsed && <span className="truncate">{label}</span>}
      </button>
    );
  };

  return (
    <aside
      className={`launcher-sidebar flex shrink-0 flex-col transition-all duration-normal glass-surface ${
        collapsed ? 'w-[72px]' : 'w-56'
      }`}
    >
      <div className={`sidebar-brand flex items-center border-b border-border ${
        collapsed ? 'justify-center gap-1 px-1' : 'justify-between px-4'
      }`}>
        {!collapsed && (
        <div className="min-w-0">
          <TypingWordmark
            className="sidebar-brand-wordmark block truncate"
            reducedMotion={settings.reduceMotion || prefersReducedMotion}
          />
            <span className="sidebar-brand-subtitle block">MINECRAFT LAUNCHER</span>
        </div>
        )}
        <button
          onClick={toggleSidebar}
          className={`btn-icon shrink-0 ${collapsed ? 'h-6 w-6 p-1' : '-ml-1'} ${isNarrow ? 'hidden' : ''}`}
          aria-label={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          aria-expanded={!isSidebarCollapsed}
          title={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
        >
          {isSidebarCollapsed ? <ChevronRight className="h-4 w-4" /> : <ChevronLeft className="h-5 w-5" />}
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto space-y-4 px-2 py-4" aria-label="Main navigation">
        <div className="space-y-1">{primaryTabs.map(renderTab)}</div>
        <div className="space-y-1">
          {!collapsed && <p className="px-3 pb-1 text-small font-semibold uppercase tracking-wide text-text-subtle">Library</p>}
          {libraryTabs.map(renderTab)}
        </div>
        <div className="space-y-1">
          {!collapsed && <p className="px-3 pb-1 text-small font-semibold uppercase tracking-wide text-text-subtle">Discover</p>}
          {renderTab({ id: 'news', label: 'News', icon: Newspaper })}
        </div>
      </nav>

      <div className="sidebar-account-footer px-2 py-3">
        <nav className="space-y-1" aria-label="Utility navigation">
          {utilityTabs.slice(1).map(renderTab)}
        </nav>
        {!collapsed && (
          <div className="sidebar-meta mt-3 flex items-center justify-between gap-2 px-2">
            <span className="sidebar-command-hint">v{appPackage.version}</span>
            <span className="sidebar-command-hint flex items-center gap-1.5" title="Open command palette">
              <span>Command palette</span>
              <kbd>Ctrl</kbd><kbd>K</kbd>
            </span>
          </div>
        )}
      </div>
    </aside>
  );
}