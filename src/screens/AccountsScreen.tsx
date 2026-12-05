import { useEffect, useRef, useState } from 'react';
import { useAccountStore, useAppStore } from '../stores/appStore';
import { authenticateMicrosoft, authenticateOffline, showMessage } from '../tauri-commands';
import { UserPlus, Trash2, RefreshCw, CheckCircle, Loader2, User, AlertTriangle, X } from 'lucide-react';
import { MicrosoftMark } from '../components/MicrosoftMark';
import { MinecraftSkinHead } from '../components/MinecraftSkinHead';
import { trapTabFocus } from '../lib/focus';
import type { Account } from '../types';

export function AccountsScreen({ embedded = false }: { embedded?: boolean }) {
  const { accounts, activeAccountId, addAccount, removeAccount, setActiveAccount, refreshAccount: refreshAccountStore } = useAccountStore();
  const { addAccountDialogRequested, clearAddAccountDialogRequest } = useAppStore();

  const [showAddModal, setShowAddModal] = useState(false);
  const [addType, setAddType] = useState<'microsoft' | 'offline'>('microsoft');
  const [microsoftLoading, setMicrosoftLoading] = useState(false);
  const [offlineLoading, setOfflineLoading] = useState(false);
  const [offlineUsername, setOfflineUsername] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [refreshing, setRefreshing] = useState<string | null>(null);
  const addAccountButtonRef = useRef<HTMLButtonElement>(null);
  const firstDialogTabRef = useRef<HTMLButtonElement>(null);
  const authenticationBusyRef = useRef(false);
  const wasDialogOpenRef = useRef(false);
  authenticationBusyRef.current = microsoftLoading || offlineLoading;

  const openAddAccount = () => {
    setAddType('microsoft');
    setErrors({});
    setShowAddModal(true);
  };

  // [FIX] Keep account-dialog sign-in on the same native PKCE flow as onboarding.
  useEffect(() => {
    if (!addAccountDialogRequested) return;
    setAddType('microsoft');
    setErrors({});
    setShowAddModal(true);
    clearAddAccountDialogRequest();
  }, [addAccountDialogRequested, clearAddAccountDialogRequest]);

  useEffect(() => {
    if (!showAddModal) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !authenticationBusyRef.current) {
        setShowAddModal(false);
        setErrors({});
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    requestAnimationFrame(() => firstDialogTabRef.current?.focus());
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [showAddModal]);

  useEffect(() => {
    if (showAddModal) {
      wasDialogOpenRef.current = true;
    } else if (wasDialogOpenRef.current) {
      wasDialogOpenRef.current = false;
      addAccountButtonRef.current?.focus();
    }
  }, [showAddModal]);

  const handleMicrosoftAuth = async () => {
    setMicrosoftLoading(true);
    setErrors({});
    try {
      const account = await authenticateMicrosoft();
      addAccount(account);
      setActiveAccount(account.id);
      setShowAddModal(false);
    } catch (error) {
      setErrors({ microsoft: error instanceof Error ? error.message : String(error) });
    } finally {
      setMicrosoftLoading(false);
    }
  };

  const handleOfflineAuth = async () => {
    if (!offlineUsername.trim()) {
      setErrors({ offline: 'Please enter a username' });
      return;
    }
    setOfflineLoading(true);
    setErrors({});
    try {
      const account = await authenticateOffline(offlineUsername.trim());
      addAccount(account);
      setActiveAccount(account.id);
      setOfflineUsername('');
      setShowAddModal(false);
    } catch (error) {
      setErrors({ offline: error instanceof Error ? error.message : 'Offline authentication failed' });
    } finally {
      setOfflineLoading(false);
    }
  };

  const handleRefresh = async (account: Account) => {
    setRefreshing(account.id);
    try {
      await refreshAccountStore(account.id);
    } catch (error) {
      showMessage({ title: 'Refresh Failed', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    } finally {
      setRefreshing(null);
    }
  };

  const handleRemove = (id: string) => {
    const account = accounts.find(a => a.id === id);
    if (account && window.confirm(`Remove account "${account.username}"?`)) {
      removeAccount(id);
    }
  };

  return (
    <div className={`${embedded ? 'space-y-6' : 'max-w-4xl mx-auto space-y-6'} animate-in`}>
      <div className="flex items-center justify-between">
        <div>
          <h2 className={embedded ? 'text-title font-semibold' : 'text-heading font-semibold'}>Accounts</h2>
          <p className="text-body text-text-muted">Manage your Minecraft accounts</p>
        </div>
        <button ref={addAccountButtonRef} type="button" onClick={openAddAccount} className="btn-primary flex items-center gap-2">
          <UserPlus className="h-4 w-4" />
          Add Account
        </button>
      </div>

      {accounts.length === 0 ? (
        <div className="rounded-lg border border-dashed border-border-strong p-10 text-center">
          <User className="mx-auto mb-4 h-10 w-10 text-text-subtle" />
          <h2 className="text-title font-semibold mb-2">No accounts added</h2>
          <p className="text-body text-text-muted mb-6">Add an account to start playing Minecraft</p>
          <div className="flex justify-center gap-3">
            <button onClick={openAddAccount} className="btn-primary flex items-center gap-2">
              <MicrosoftMark className="h-5 w-5" />
              Microsoft
            </button>
            <button onClick={() => { setAddType('offline'); setShowAddModal(true); }} className="btn-secondary flex items-center gap-2">
              <User className="h-4 w-4" />
              Offline
            </button>
          </div>
        </div>
      ) : (
        <ul className="divide-y divide-border overflow-hidden rounded-lg border border-border bg-surface">
          {accounts.map((account) => (
            <li
              key={account.id}
              className={`p-4 transition-colors ${
                account.id === activeAccountId ? 'border-l-2 border-l-primary bg-primary/5' : ''
              }`}
            >
              <div className="flex flex-wrap items-center gap-3 sm:flex-nowrap sm:gap-4">
                <MinecraftSkinHead account={account} size={32} />

                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <h3 className="truncate font-semibold" title={account.username}>{account.username}</h3>
                    {account.type === 'microsoft' ? (
                      <MicrosoftMark className="h-4 w-4" />
                    ) : (
                      <span className={`badge ${account.type === 'mojang' ? 'badge' : 'badge-warning'}`}>
                        {account.type}
                      </span>
                    )}
                    {account.id === activeAccountId && <CheckCircle className="h-5 w-5 text-primary" />}
                  </div>
                  {account.uuid && <p className="truncate font-mono text-caption text-text-subtle" title={account.uuid}>{account.uuid}</p>}
                  {account.type === 'offline' && (
                    <p className="mt-1 text-caption text-warning">Local-only account; online authentication is unavailable.</p>
                  )}
                  {account.expiresAt && (
                    <p className={`text-caption ${account.expiresAt <= Date.now() ? 'text-danger' : 'text-text-subtle'}`}>
                      {account.expiresAt <= Date.now() ? 'Token expired' : `Token expires ${new Date(account.expiresAt).toLocaleString()}`}
                      {account.expiresAt > Date.now() && account.expiresAt < Date.now() + 3600000 && (
                        <AlertTriangle className="ml-1 inline h-3.5 w-3.5 text-warning" aria-label="Expiring soon" />
                      )}
                    </p>
                  )}
                </div>

                <div className="flex w-full shrink-0 items-center justify-end gap-2 sm:w-auto">
                  {account.type === 'microsoft' && (
                    <button
                      type="button"
                      onClick={() => handleRefresh(account)}
                      disabled={refreshing === account.id}
                      className="btn-secondary btn-icon"
                      aria-label={`Refresh ${account.username} token`}
                      title="Refresh account token"
                    >
                      {refreshing === account.id ? (
                        <Loader2 className="h-4 w-4 animate-spin" />
                      ) : (
                        <RefreshCw className="h-4 w-4" />
                      )}
                    </button>
                  )}

                  <button
                    type="button"
                    onClick={() => setActiveAccount(account.id)}
                    disabled={account.id === activeAccountId}
                    className={`btn ${account.id === activeAccountId ? 'btn-primary' : 'btn-secondary'}`}
                  >
                    {account.id === activeAccountId ? 'Active' : 'Use'}
                  </button>

                  <button
                    type="button"
                    onClick={() => handleRemove(account.id)}
                    className="btn-secondary btn-icon text-danger hover:bg-danger/10"
                    aria-label={`Remove ${account.username}`}
                    title="Remove account"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              </div>
            </li>
          ))}
        </ul>
      )}

      {/* Microsoft sign-in opens the native PKCE browser flow. */}
      {showAddModal && (
        <div
          className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !microsoftLoading && !offlineLoading) {
              setShowAddModal(false);
              setErrors({});
            }
          }}
        >
          <div
            className="w-full max-w-md overflow-hidden rounded-lg border border-border bg-surface shadow-elevated animate-in"
            role="dialog"
            aria-modal="true"
            aria-labelledby="accounts-dialog-title"
            onKeyDown={trapTabFocus}
          >
            <div className="border-b border-border p-4 flex items-center justify-between">
              <h2 id="accounts-dialog-title" className="text-title font-semibold">Add account</h2>
              <button type="button" onClick={() => { setShowAddModal(false); setErrors({}); }} className="btn-icon" aria-label="Close dialog" disabled={microsoftLoading || offlineLoading}>
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="p-4 space-y-3">
              <div
                className="flex gap-2 border-b border-border pb-3"
                role="tablist"
                aria-label="Account type"
                onKeyDown={(event) => {
                  if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
                  event.preventDefault();
                  const nextType = addType === 'microsoft' ? 'offline' : 'microsoft';
                  setAddType(nextType);
                  document.getElementById(`${nextType}-account-tab`)?.focus();
                }}
              >
                {(['microsoft', 'offline'] as const).map((type) => (
                  <button
                    key={type}
                    type="button"
                    id={`${type}-account-tab`}
                    role="tab"
                    aria-selected={addType === type}
                    aria-controls={`${type}-account-panel`}
                    tabIndex={addType === type ? 0 : -1}
                    ref={type === 'microsoft' ? firstDialogTabRef : undefined}
                    onClick={() => { setAddType(type); setErrors({}); }}
                    className={`flex-1 py-2 px-3 rounded-lg text-small font-medium transition-colors ${
                      addType === type ? 'bg-primary text-bg' : 'hover:bg-surface-elevated text-text-muted'
                    }`}
                  >
                    {type.charAt(0).toUpperCase() + type.slice(1)}
                  </button>
                ))}
              </div>

              {addType === 'microsoft' && (
                <div id="microsoft-account-panel" className="space-y-4 text-center" role="tabpanel" aria-labelledby="microsoft-account-tab">
                  <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-2xl bg-surface-elevated">
                    <MicrosoftMark className="h-8 w-8" />
                  </div>
                  <p className="text-body text-text-muted">Sign in with your Microsoft account to access Minecraft, Realms, and multiplayer.</p>
                  {errors.microsoft && <p role="alert" className="text-caption text-danger">{errors.microsoft}</p>}
                  <button
                    onClick={handleMicrosoftAuth}
                    disabled={microsoftLoading}
                    className="btn-primary w-full justify-center gap-2 py-3 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    {microsoftLoading && <Loader2 className="h-4 w-4 animate-spin" />}
                    {microsoftLoading ? 'Waiting for Microsoft sign-in...' : 'Continue with Microsoft'}
                  </button>
                </div>
              )}

              {addType === 'offline' && (
                <div id="offline-account-panel" className="space-y-4 text-center" role="tabpanel" aria-labelledby="offline-account-tab">
                  <User className="mx-auto h-16 w-16 text-text-subtle" />
                  {/* [CHANGED] Offline identities are local-only and cannot authenticate with online services. */}
                  <p className="text-body text-text-muted">
                    Create a local offline profile. It does not authenticate with Minecraft online services; use Microsoft sign-in for online play.
                  </p>
                  {errors.offline && <p role="alert" className="text-caption text-danger">{errors.offline}</p>}
                  <div className="space-y-2 text-left">
                    <label htmlFor="offline-account-username" className="label">Username</label>
                    <input
                      id="offline-account-username"
                      type="text"
                      value={offlineUsername}
                      onChange={(e) => { setOfflineUsername(e.target.value); setErrors({}); }}
                      placeholder="Enter your username"
                      className="input"
                      onKeyDown={(e) => e.key === 'Enter' && handleOfflineAuth()}
                    />
                  </div>
                  <button
                    onClick={handleOfflineAuth}
                    disabled={offlineLoading || !offlineUsername.trim()}
                    className="btn-primary w-full justify-center"
                  >
                    {offlineLoading ? 'Adding...' : 'Play Offline'}
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}