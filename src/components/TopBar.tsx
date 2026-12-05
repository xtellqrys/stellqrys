import React from 'react';
import { useAppStore } from '../stores/appStore';
import { useAccountStore } from '../stores/appStore';
import { useProfileStore } from '../stores/appStore';
import { AnchoredPopover } from './AnchoredPopover';
import { MicrosoftMark } from './MicrosoftMark';
import { MinecraftSkinHead } from './MinecraftSkinHead';
import { DownloadsPopover } from './DownloadsPopover';
import { BarChart3, Boxes, Check, ChevronDown, Compass, Copy, Home, Maximize, Minus, MoreHorizontal, Settings, User, X } from 'lucide-react';
import { getCurrentWindow, LogicalSize } from '@tauri-apps/api/window';
import { isTauri } from '@tauri-apps/api/core';
import { showMessage } from '../tauri-commands';

export function TopBar() {
  const {
    activeTab,
    addLog,
    isLaunching,
    updateSettings,
    setActiveTab,
    activePopoverId,
    setActivePopover,
    requestAddAccountDialog,
  } = useAppStore();
  const { accounts, activeAccountId, setActiveAccount, removeAccount, refreshAccount } = useAccountStore();
  const { profiles, activeProfileId, updateProfile } = useProfileStore();
  const [isOnline, setIsOnline] = React.useState(navigator.onLine);
  const [isMaximized, setIsMaximized] = React.useState(false);
  const accountButtonRef = React.useRef<HTMLButtonElement>(null);
  const accountMenuOpen = activePopoverId === 'top-account';
  const primaryNavigation = [
    { id: 'play' as const, label: 'Home', icon: Home },
    { id: 'profiles' as const, label: 'Versions', icon: Boxes },
    { id: 'find-mods' as const, label: 'Browse', icon: Compass },
    { id: 'stats' as const, label: 'Stats', icon: BarChart3 },
  ];
  const [expandedAccountActionsId, setExpandedAccountActionsId] = React.useState<string | null>(null);
  const [pendingRemoveAccountId, setPendingRemoveAccountId] = React.useState<string | null>(null);
  // [FIXED] Use Tauri's window API instead of unregistered invoke commands.
  const currentWindow = React.useMemo(() => isTauri() ? getCurrentWindow() : null, []);
  const windowRestoreAttempted = React.useRef(false);
  const activeAccount = accounts.find((account) => account.id === activeAccountId);
  const statusLabel = !isOnline
    ? 'Offline'
    : !activeAccount
      ? 'No account selected'
      : activeAccount.type === 'offline'
        ? 'Local profile'
        : activeAccount.type === 'mojang'
          ? 'Legacy account'
          : activeAccount.accessToken && (!activeAccount.expiresAt || activeAccount.expiresAt > Date.now())
            ? 'Authenticated'
            : activeAccount.expiresAt && activeAccount.expiresAt <= Date.now()
              ? 'Microsoft token needs refresh'
              : 'Saved Microsoft account';

  const selectAccount = (accountId: string) => {
    setActiveAccount(accountId);
    const activeProfile = profiles.find((profile) => profile.id === activeProfileId);
    if (activeProfile?.accountId) updateProfile(activeProfile.id, { accountId: null });
    setActivePopover(null);
    accountButtonRef.current?.focus();
  };

  const refreshSavedAccount = async (accountId: string) => {
    selectAccount(accountId);
    try {
      await refreshAccount(accountId);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({
        level: 'warn',
        message: 'Saved Microsoft account refresh failed',
        context: { accountId, error: message },
      });
      await showMessage({
        title: 'Account Refresh Failed',
        message: `${message} Sign in again to restore this account.`,
        kind: 'warning',
      });
      requestAddAccountDialog();
    }
    setActiveTab('accounts');
  };

  const confirmRemoveAccount = (accountId: string) => {
    const activeProfile = profiles.find((profile) => profile.id === activeProfileId);
    if (activeProfile?.accountId === accountId) updateProfile(activeProfile.id, { accountId: null });
    removeAccount(accountId);
    setExpandedAccountActionsId(null);
    setPendingRemoveAccountId(null);
  };

  const openAccounts = (addAccount = false) => {
    setActivePopover(null);
    if (addAccount) requestAddAccountDialog();
    setActiveTab('accounts');
  };

  React.useEffect(() => {
    document.documentElement.setAttribute('data-window-maximized', String(isMaximized));
    return () => document.documentElement.removeAttribute('data-window-maximized');
  }, [isMaximized]);

  React.useEffect(() => {
    if (!currentWindow) return;
    let unlistenResize: (() => void) | undefined;
    let resizeTimeout: number | undefined;
    let active = true;
    const restoreWindow = async () => {
      if (windowRestoreAttempted.current) return;
      windowRestoreAttempted.current = true;
      try {
        const savedWindow = useAppStore.getState().settings.window;
        if (savedWindow.isMaximized) {
          await currentWindow.maximize();
        } else {
          await currentWindow.setSize(new LogicalSize(
            Math.max(900, savedWindow.width),
            Math.max(600, savedWindow.height),
          ));
        }
        setIsMaximized(await currentWindow.isMaximized());
      } catch (error) {
        addLog({ level: 'error', message: 'Failed to restore launcher window size', context: { error } });
      }
    };
    const persistWindowSize = async () => {
      try {
        const [maximized, physicalSize, scaleFactor] = await Promise.all([
          currentWindow.isMaximized(),
          currentWindow.innerSize(),
          currentWindow.scaleFactor(),
        ]);
        if (!active) return;
        const logicalSize = physicalSize.toLogical(scaleFactor);
        const savedWindow = useAppStore.getState().settings.window;
        const width = maximized ? savedWindow.width : Math.max(900, Math.round(logicalSize.width));
        const height = maximized ? savedWindow.height : Math.max(600, Math.round(logicalSize.height));
        setIsMaximized(maximized);
        if (
          savedWindow.width !== width ||
          savedWindow.height !== height ||
          savedWindow.isMaximized !== maximized
        ) {
          updateSettings({
            window: { ...savedWindow, width, height, isMaximized: maximized },
          });
        }
      } catch (error) {
        addLog({ level: 'error', message: 'Failed to persist launcher window size', context: { error } });
      }
    };
    void restoreWindow();
    void currentWindow.onResized(() => {
      if (resizeTimeout !== undefined) window.clearTimeout(resizeTimeout);
      resizeTimeout = window.setTimeout(() => void persistWindowSize(), 300);
    }).then((unlisten) => {
      if (active) unlistenResize = unlisten;
      else unlisten();
    }).catch((error) => addLog({ level: 'error', message: 'Failed to subscribe to window resize', context: { error } }));
    return () => {
      active = false;
      if (resizeTimeout !== undefined) window.clearTimeout(resizeTimeout);
      unlistenResize?.();
    };
  }, [
    addLog,
    currentWindow,
    updateSettings,
    windowRestoreAttempted,
  ]);

  React.useEffect(() => {
    const handleOnline = () => setIsOnline(true);
    const handleOffline = () => setIsOnline(false);
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  const handleMinimize = async () => {
    if (!currentWindow) return;
    try {
      await currentWindow.minimize();
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to minimize window', context: { error } });
    }
  };

  const handleMaximize = async () => {
    if (!currentWindow) return;
    try {
      await currentWindow.toggleMaximize();
      setIsMaximized(await currentWindow.isMaximized());
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to maximize window', context: { error } });
    }
  };

  const handleClose = async () => {
    if (!currentWindow) return;
    try {
      await currentWindow.close();
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to close window', context: { error } });
    }
  };

  return (
    <header
      className="launcher-topbar drag-region glass-surface sticky top-0 z-[var(--z-sticky)] items-center gap-4 px-4"
      role="banner"
    >
      <button
        type="button"
        className="topbar-wordmark drag-region no-drag"
        aria-label="HTR Launcher Home"
        title="Home"
        onClick={() => setActiveTab('play')}
      >
        <span>.gg/htrdx</span>
      </button>
      <nav className="topbar-primary-nav drag-region no-drag" aria-label="Launcher">
        {primaryNavigation.map(({ id, label, icon: Icon }) => {
          const selected = activeTab === id
            || (id === 'profiles' && activeTab === 'accounts')
            || (id === 'find-mods' && activeTab === 'mods');
          return (
            <button
              type="button"
              key={id}
              className={`topbar-primary-nav__item ${selected ? 'topbar-primary-nav__item--active' : ''}`}
              onClick={() => setActiveTab(id)}
              aria-label={label}
              title={label}
              aria-current={selected ? 'page' : undefined}
            >
              <Icon className="h-4 w-4" />
              <span>{label}</span>
            </button>
          );
        })}
      </nav>
      <div className="topbar-actions drag-region no-drag flex min-w-0 items-center gap-2">
        <DownloadsPopover />
        <button
          type="button"
          className="btn-icon h-9 w-9"
          aria-label="Settings"
          title="Settings"
          onClick={() => setActiveTab('settings')}
        >
          <Settings className="h-4 w-4" />
        </button>
        <button
          type="button"
          ref={accountButtonRef}
          onClick={() => setActivePopover(accountMenuOpen ? null : 'top-account')}
          className="topbar-account-chip glass-surface flex min-w-0 max-w-44 items-center gap-2 rounded-pill px-2.5 py-1 text-left transition-transform duration-fast hover:-translate-y-px active:scale-[0.97] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
          aria-label={`Choose account. ${activeAccount ? `Current account: ${activeAccount.username}` : 'No account selected'}`}
          aria-expanded={accountMenuOpen}
          aria-controls="top-account-popover"
          title={statusLabel}
        >
          {activeAccount ? (
            <MinecraftSkinHead account={activeAccount} size={32} />
          ) : (
            <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md bg-primary-muted text-primary">
              <User className="h-4 w-4" aria-hidden="true" />
            </span>
          )}
          <span className="topbar-account-label min-w-0">
            <span className="block truncate text-small font-medium text-text">
              {activeAccount?.username || 'Add account'}
            </span>
            <span className="hidden truncate text-small text-text-subtle sm:block">{statusLabel}</span>
          </span>
          <ChevronDown className={`topbar-account-chevron h-3.5 w-3.5 shrink-0 text-text-subtle transition-transform duration-fast ${accountMenuOpen ? 'rotate-180' : ''}`} aria-hidden="true" />
        </button>
        <AnchoredPopover
          id="top-account-popover"
          label="Saved accounts"
          anchor={accountButtonRef.current}
          open={accountMenuOpen}
          onClose={() => setActivePopover(null)}
          width={340}
          align="right"
          className="p-2"
        >
          <div className="mb-3 rounded-lg border border-border bg-surface-elevated p-3">
            <p className="text-caption font-medium text-text-muted">Current account</p>
            <div className="mt-2 flex min-w-0 items-center gap-3">
              {activeAccount && <MinecraftSkinHead account={activeAccount} size={36} />}
              <span className="min-w-0 flex-1">
                <span className="block truncate text-body font-medium text-text">
                  {activeAccount?.username || 'No account selected'}
                </span>
                <span className="block truncate text-caption text-text-subtle">{statusLabel}</span>
              </span>
              {activeAccount && <Check className="h-4 w-4 shrink-0 text-primary" aria-hidden="true" />}
            </div>
          </div>
          <div className="max-h-64 space-y-1 overflow-y-auto">
            {accounts.map((account) => {
              const selected = account.id === activeAccountId;
              const needsRefresh = account.type === 'microsoft'
                && (!account.accessToken || Boolean(account.expiresAt && account.expiresAt <= Date.now()));
              return (
                <div key={account.id} className="space-y-1">
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      data-popover-item="true"
                      onClick={() => selectAccount(account.id)}
                      className={`flex min-w-0 flex-1 items-center gap-3 rounded-md px-3 py-2 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                        selected ? 'bg-primary/10 text-text' : 'text-text hover:bg-surface-elevated'
                      }`}
                    >
                      <MinecraftSkinHead account={account} size={32} />
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-body font-medium" title={account.username}>{account.username}</span>
                        <span className="flex flex-wrap items-center gap-2">
                          {account.type === 'microsoft' ? (
                            <span className="inline-flex h-6 items-center rounded-full border border-border px-1.5" aria-label="Microsoft account" title="Microsoft account">
                              <MicrosoftMark className="h-4 w-4" />
                            </span>
                          ) : (
                            <span className={`badge ${account.type === 'offline' ? 'badge-warning' : 'badge-primary'} capitalize`}>
                              {account.type}
                            </span>
                          )}
                          {needsRefresh && <span className="text-small text-warning">Refresh required</span>}
                        </span>
                      </span>
                      {selected && <Check className="h-4 w-4 shrink-0 text-primary" aria-label="Active account" />}
                    </button>
                    {needsRefresh && (
                      <button
                        type="button"
                        className="btn-ghost px-2 py-1 text-small"
                        onClick={() => void refreshSavedAccount(account.id)}
                      >
                        Refresh
                      </button>
                    )}
                    <button
                      type="button"
                      className="btn-icon h-8 w-8 shrink-0"
                      aria-label={`More actions for ${account.username}`}
                      aria-expanded={expandedAccountActionsId === account.id}
                      onClick={() => {
                        setPendingRemoveAccountId(null);
                        setExpandedAccountActionsId(expandedAccountActionsId === account.id ? null : account.id);
                      }}
                    >
                      <MoreHorizontal className="h-4 w-4" />
                    </button>
                  </div>
                  {expandedAccountActionsId === account.id && (
                    <div className="ml-12 rounded-md bg-surface-elevated p-3">
                      {pendingRemoveAccountId === account.id ? (
                        <>
                          <p className="text-caption text-text-muted">Remove {account.username} from this launcher?</p>
                          <div className="mt-2 flex justify-end gap-2">
                            <button type="button" className="btn-ghost px-2 py-1 text-small" onClick={() => setPendingRemoveAccountId(null)}>
                              Cancel
                            </button>
                            <button type="button" className="btn-danger px-2 py-1 text-small" onClick={() => confirmRemoveAccount(account.id)}>
                              Remove account
                            </button>
                          </div>
                        </>
                      ) : (
                        <button
                          type="button"
                          className="btn-ghost justify-start px-2 py-1 text-small text-danger hover:bg-danger-muted"
                          onClick={() => setPendingRemoveAccountId(account.id)}
                        >
                          Remove account
                        </button>
                      )}
                    </div>
                  )}
                </div>
              );
            })}
            {accounts.length === 0 && (
              <p className="px-3 py-4 text-center text-caption text-text-muted">No saved accounts yet.</p>
            )}
          </div>
          <div className="mt-2 grid grid-cols-2 gap-2 border-t border-border pt-2">
            <button type="button" className="btn-secondary justify-center text-caption" onClick={() => openAccounts(true)}>
              Add account
            </button>
            <button type="button" className="btn-ghost justify-center text-caption" onClick={() => openAccounts()}>
              Manage accounts
            </button>
            <button type="button" className="btn-ghost col-span-2 justify-center text-caption" onClick={() => setActiveTab('skins')}>
              Skins
            </button>
          </div>
        </AnchoredPopover>

        {isLaunching && (
          <div className="flex items-center gap-1.5 rounded-pill bg-primary-muted px-3 py-1 text-primary" role="status" aria-live="polite">
            <div className="h-3.5 w-3.5 animate-spin-slow border-2 border-primary border-t-transparent rounded-full" />
            <span className="text-caption">Launching…</span>
          </div>
        )}
      </div>

      {currentWindow && <div className="topbar-window-controls drag-region no-drag flex items-center gap-1">
        <button
          type="button"
          onClick={handleMinimize}
          className="btn-icon drag-region no-drag h-8 w-8 p-1"
          aria-label="Minimize"
          title="Minimize"
        >
          <Minus className="h-4 w-4" />
        </button>
        <button
          type="button"
          onClick={handleMaximize}
          className="btn-icon drag-region no-drag h-8 w-8 p-1"
          aria-label={isMaximized ? 'Restore' : 'Maximize'}
          title={isMaximized ? 'Restore' : 'Maximize'}
        >
          {isMaximized ? <Copy className="h-4 w-4" /> : <Maximize className="h-4 w-4" />}
        </button>
        <button
          type="button"
          onClick={handleClose}
          className="btn-icon drag-region no-drag h-8 w-8 p-1 hover:text-danger"
          aria-label="Close"
          title="Close"
        >
          <X className="h-4 w-4" />
        </button>
      </div>}
    </header>
  );
}