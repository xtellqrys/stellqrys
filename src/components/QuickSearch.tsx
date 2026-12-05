import { useEffect, useMemo, useRef, useState } from 'react';
import {
  Box,
  CircleUserRound,
  Compass,
  Image,
  Newspaper,
  Play,
  Puzzle,
  Search,
  Settings,
  Shirt,
  UserRound,
  X,
  type LucideIcon,
} from 'lucide-react';
import { useAppStore, useAccountStore, useProfileStore } from '../stores/appStore';
import { trapTabFocus } from '../lib/focus';
import type { TabId } from '../types';

interface SearchItem {
  id: string;
  title: string;
  description: string;
  group: string;
  icon: LucideIcon;
  select: () => void;
}

export function QuickSearch() {
  const [isOpen, setIsOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [selectedIndex, setSelectedIndex] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);
  const setActiveTab = useAppStore((state) => state.setActiveTab);
  const setPendingSettingsSection = useAppStore((state) => state.setPendingSettingsSection);
  const { accounts, setActiveAccount } = useAccountStore();
  const { profiles, setActiveProfile } = useProfileStore();

  const items = useMemo<SearchItem[]>(() => {
    const destinations: Array<{
      id: string;
      title: string;
      description: string;
      icon: LucideIcon;
      tab: TabId;
      section?: string;
    }> = [
      { id: 'play', title: 'Play', description: 'Launch Minecraft', icon: Play, tab: 'play' },
      { id: 'profiles', title: 'Profiles', description: 'Manage game profiles', icon: Box, tab: 'profiles' },
      { id: 'mods', title: 'Mods', description: 'Find and manage mods', icon: Puzzle, tab: 'mods' },
      { id: 'find-mods', title: 'Find Mods', description: 'Browse and install compatible mods', icon: Compass, tab: 'find-mods' },
      { id: 'textures', title: 'Textures', description: 'Manage resource packs', icon: Image, tab: 'textures' },
      { id: 'skins', title: 'Skins', description: 'Manage account skins', icon: Shirt, tab: 'skins' },
      { id: 'news', title: 'News', description: 'Updates and announcements', icon: Newspaper, tab: 'news' },
      { id: 'settings', title: 'Settings', description: 'Search launcher preferences', icon: Settings, tab: 'settings' },
      { id: 'settings-appearance', title: 'Appearance settings', description: 'Theme, scale, and layout density', icon: Settings, tab: 'settings', section: 'settings-appearance' },
      { id: 'settings-audio', title: 'Audio settings', description: 'Media player and playback', icon: Settings, tab: 'settings', section: 'settings-audio' },
      { id: 'settings-game-java', title: 'Game and Java settings', description: 'Memory, Java, and game folder', icon: Settings, tab: 'settings', section: 'settings-game-java' },
      { id: 'settings-advanced', title: 'Advanced settings', description: 'Diagnostics and launcher options', icon: Settings, tab: 'settings', section: 'settings-advanced' },
      { id: 'about', title: 'About', description: 'Version, files, and diagnostics', icon: UserRound, tab: 'about' },
    ];
    const pageItems = destinations.map((destination) => ({
      ...destination,
      group: destination.section ? 'Settings' : 'Pages',
      select: () => {
        setPendingSettingsSection(destination.section ?? null);
        setActiveTab(destination.tab);
      },
    }));
    const profileItems = profiles.map((profile) => ({
      id: `profile-${profile.id}`,
      title: profile.name,
      description: `${profile.versionId} · ${profile.memory.max} MB RAM`,
      group: 'Profiles',
      icon: Box,
      select: () => {
        setActiveProfile(profile.id);
        setActiveTab('play');
      },
    }));
    const accountItems = accounts.map((account) => ({
      id: `account-${account.id}`,
      title: account.username,
      description: `${account.type} account`,
      group: 'Accounts',
      icon: CircleUserRound,
      select: () => {
        setActiveAccount(account.id);
        setActiveTab('accounts');
      },
    }));
    return [...pageItems, ...profileItems, ...accountItems];
  }, [accounts, profiles, setActiveAccount, setActiveProfile, setActiveTab, setPendingSettingsSection]);

  const results = useMemo(() => {
    const normalized = query.trim().toLocaleLowerCase();
    return items
      .filter((item) => !normalized ||
        `${item.title} ${item.description} ${item.group}`.toLocaleLowerCase().includes(normalized))
      .slice(0, 10);
  }, [items, query]);

  useEffect(() => {
    const handleKeyDown = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault();
        setIsOpen(true);
      } else if (event.altKey && event.key === 'ArrowLeft') {
        event.preventDefault();
        useAppStore.getState().goBack();
      } else if (event.altKey && event.key === 'ArrowRight') {
        event.preventDefault();
        useAppStore.getState().goForward();
      } else if (event.key === 'Escape') {
        setIsOpen(false);
      }
    };
    const handleMouseDown = (event: MouseEvent) => {
      if (event.button === 3) {
        event.preventDefault();
        useAppStore.getState().goBack();
      } else if (event.button === 4) {
        event.preventDefault();
        useAppStore.getState().goForward();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    window.addEventListener('mousedown', handleMouseDown);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      window.removeEventListener('mousedown', handleMouseDown);
    };
  }, []);

  useEffect(() => {
    if (!isOpen) return;
    setQuery('');
    setSelectedIndex(0);
    requestAnimationFrame(() => inputRef.current?.focus());
  }, [isOpen]);

  useEffect(() => {
    setSelectedIndex((index) => Math.min(index, Math.max(0, results.length - 1)));
  }, [results.length]);

  const selectResult = (item: SearchItem | undefined) => {
    if (!item) return;
    item.select();
    setIsOpen(false);
  };

  return (
    <>
      <button
        type="button"
        onClick={() => setIsOpen(true)}
        className="quick-search-trigger btn-secondary flex h-9 min-w-0 items-center gap-2 px-3 text-caption"
        aria-haspopup="dialog"
        aria-expanded={isOpen}
        aria-label="Search pages, settings, profiles, and accounts"
      >
        <Search className="h-4 w-4 shrink-0" aria-hidden="true" />
        <span className="truncate">Search or jump to...</span>
        <kbd className="ml-auto hidden shrink-0 sm:inline"><span>Ctrl</span> + <span>K</span></kbd>
      </button>

      {isOpen && (
        <div
          className="quick-search-backdrop fixed inset-0 z-[var(--z-modal)] flex items-start justify-center p-4 pt-[12vh]"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setIsOpen(false);
          }}
        >
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="quick-search-title"
            className="quick-search-dialog w-full max-w-xl overflow-hidden rounded-xl border border-border"
            onKeyDown={(event) => {
              trapTabFocus(event);
              if (event.key === 'ArrowDown') {
                event.preventDefault();
                setSelectedIndex((index) => Math.min(index + 1, results.length - 1));
              } else if (event.key === 'ArrowUp') {
                event.preventDefault();
                setSelectedIndex((index) => Math.max(0, index - 1));
              } else if (event.key === 'Enter') {
                event.preventDefault();
                selectResult(results[selectedIndex]);
              }
            }}
          >
            <h2 id="quick-search-title" className="sr-only">Quick search</h2>
            <div className="flex items-center gap-3 border-b border-border px-4">
              <Search className="h-5 w-5 shrink-0 text-primary" aria-hidden="true" />
              <input
                ref={inputRef}
                type="search"
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                placeholder="Find a page, setting, profile, or account"
                aria-label="Search launcher"
                aria-controls="quick-search-results"
                className="quick-search-input min-w-0 flex-1 bg-transparent py-4 text-body outline-none placeholder:text-text-subtle"
              />
              <button type="button" className="btn-icon h-8 w-8 p-1" onClick={() => setIsOpen(false)} aria-label="Close search">
                <X className="h-4 w-4" />
              </button>
            </div>
            <div id="quick-search-results" role="listbox" aria-label="Search results" className="max-h-[55vh] overflow-y-auto p-2">
              {results.length ? results.map((item, index) => {
                const Icon = item.icon;
                return (
                  <button
                    key={item.id}
                    type="button"
                    role="option"
                    aria-selected={selectedIndex === index}
                    onMouseEnter={() => setSelectedIndex(index)}
                    onClick={() => selectResult(item)}
                    className={`flex w-full items-center gap-3 rounded-md px-3 py-2.5 text-left ${
                      selectedIndex === index ? 'bg-primary-muted text-text' : 'text-text-muted hover:bg-surface-elevated'
                    }`}
                  >
                    <Icon className="h-4 w-4 shrink-0 text-primary" aria-hidden="true" />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-body font-medium">{item.title}</span>
                      <span className="block truncate text-caption text-text-subtle">{item.description}</span>
                    </span>
                    <span className="shrink-0 text-small text-text-subtle">{item.group}</span>
                  </button>
                );
              }) : (
                <p className="px-3 py-6 text-center text-caption text-text-muted">
                  No matches. Try a page, setting, profile, or account name.
                </p>
              )}
            </div>
            <div className="flex items-center justify-between border-t border-border px-4 py-2 text-small text-text-subtle">
              <span>↑↓ to navigate · Enter to open</span>
              <span>Esc to close</span>
            </div>
          </section>
        </div>
      )}
    </>
  );
}
