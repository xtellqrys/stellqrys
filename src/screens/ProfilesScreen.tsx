import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { useProfileStore } from '../stores/appStore';
import { useVersionStore } from '../stores/appStore';
import { Plus, Trash2, Edit, Copy, Box as Cube, Save, X, Eye } from 'lucide-react';
import { AlertCircle, CheckCircle2, Loader2, ShieldCheck, Wrench } from 'lucide-react';
import { listen } from '@tauri-apps/api/event';
import { isTauri } from '@tauri-apps/api/core';
import { useAccountStore } from '../stores/appStore';
import { useAppStore } from '../stores/appStore';
import { AccountsScreen } from './AccountsScreen';
import type { GameProfile, IntegrityProgress, IntegrityReport } from '../types';
import { trapTabFocus } from '../lib/focus';
import { AnchoredSelect } from '../components/AnchoredSelect';
import { getMinecraftDirectory, repairMinecraftFiles, verifyMinecraftFiles, openLatestLog, openGameFolder, getLatestCrashReport, showMessage, openExternal } from '../tauri-commands';
import {
  getHtrFabricProfileId,
  getMinecraftVersion,
  getVersionedGameDirectory,
  isUnsupportedSavedProfile,
  HTR_CLIENT_VERSIONS,
} from '../lib/htrVersions';
import {
  getPerformancePackSettings,
  PERFORMANCE_PACK_MODS,
} from '../lib/performancePack';

type IntegrityCheckState = {
  versionId: string;
  gameDir: string;
  status: 'scanning' | 'repairing' | 'complete' | 'error';
  progress: number;
  report?: IntegrityReport;
  error?: string;
};

type VersionDetailTab = 'overview' | 'logs' | 'mods' | 'textures' | 'settings';

const HTR_FABRIC_VERSION_OPTIONS = HTR_CLIENT_VERSIONS.flatMap((version) => {
  const versionId = getHtrFabricProfileId(version.minecraftVersion);
  return versionId
    ? [{
        value: versionId,
        label: `Minecraft ${version.minecraftVersion} · Fabric Loader ${version.loaderVersion}`,
      }]
    : [];
});
const DEFAULT_HTR_FABRIC_VERSION = getHtrFabricProfileId('1.21.11') || '';

function formatPlaytime(seconds = 0): string {
  const minutes = Math.floor(seconds / 60);
  const hours = Math.floor(minutes / 60);
  const remainingMinutes = minutes % 60;
  return hours > 0 ? `${hours}h ${remainingMinutes}m` : `${remainingMinutes}m`;
}

export function ProfilesScreen() {
  const {
    activeTab,
    setActiveTab,
    addLog,
    settings,
    requestTrayPlay,
  } = useAppStore();
  const { profiles, activeProfileId, createProfile, updateProfile, deleteProfile, setActiveProfile } = useProfileStore();
  const { manifest } = useVersionStore();
  const { accounts } = useAccountStore();
  const showingAccounts = activeTab === 'accounts';
  const accountNames = new Map(accounts.map((account) => [account.id, account.username]));

  const [editingProfile, setEditingProfile] = useState<GameProfile | null>(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [integrityChecks, setIntegrityChecks] = useState<Record<string, IntegrityCheckState>>({});
  const [detailProfileId, setDetailProfileId] = useState<string | null>(activeProfileId);
  const [detailTab, setDetailTab] = useState<VersionDetailTab>('overview');
  const detailProfile = profiles.find((profile) => profile.id === detailProfileId)
    || profiles.find((profile) => profile.id === activeProfileId)
    || profiles[0];
  const createProfileButtonRef = useRef<HTMLButtonElement>(null);
  const profileNameInputRef = useRef<HTMLInputElement>(null);
  const wasProfileDialogOpenRef = useRef(false);
  const [formData, setFormData] = useState({
    name: '',
    versionId: DEFAULT_HTR_FABRIC_VERSION,
    accountId: null as string | null,
    gameDir: '',
    javaArgs: '',
    minMemory: 512,
    maxMemory: 2048,
    resolutionWidth: 0,
    resolutionHeight: 0,
    resourcePacks: [] as string[],
    performancePack: getPerformancePackSettings(),
    modMenu: false,
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (editingProfile) {
      updateProfile(editingProfile.id, {
        name: formData.name,
        versionId: formData.versionId,
        accountId: formData.accountId,
        gameDir: formData.gameDir,
        javaArgs: formData.javaArgs,
        memory: { min: formData.minMemory, max: formData.maxMemory },
        resolution: formData.resolutionWidth > 0 && formData.resolutionHeight > 0
          ? { width: formData.resolutionWidth, height: formData.resolutionHeight }
          : undefined,
        resourcePacks: formData.resourcePacks,
        performancePack: formData.performancePack,
        modMenu: formData.modMenu,
      });
      setEditingProfile(null);
    } else {
      createProfile({
        name: formData.name,
        versionId: formData.versionId,
        accountId: formData.accountId,
        gameDir: formData.gameDir,
        javaArgs: formData.javaArgs,
        memory: { min: formData.minMemory, max: formData.maxMemory },
        resolution: formData.resolutionWidth > 0 && formData.resolutionHeight > 0
          ? { width: formData.resolutionWidth, height: formData.resolutionHeight }
          : undefined,
        resourcePacks: formData.resourcePacks,
        performancePack: formData.performancePack,
        modMenu: formData.modMenu,
        isDefault: false,
      });
    }
    setShowCreateModal(false);
    resetForm();
  };

  const handleEdit = (profile: GameProfile) => {
    setEditingProfile(profile);
    setFormData({
      name: profile.name,
      versionId: profile.versionId,
      accountId: profile.accountId || null,
      gameDir: profile.gameDir,
      javaArgs: profile.javaArgs,
      minMemory: profile.memory.min,
      maxMemory: profile.memory.max,
      resolutionWidth: profile.resolution?.width || 0,
      resolutionHeight: profile.resolution?.height || 0,
      resourcePacks: profile.resourcePacks,
      performancePack: getPerformancePackSettings(profile),
      modMenu: profile.modMenu === true,
    });
    setShowCreateModal(true);
  };

  const handleDelete = (id: string) => {
    if (window.confirm('Are you sure you want to delete this profile?')) {
      deleteProfile(id);
    }
  };

  const handleDuplicate = (profile: GameProfile) => {
    createProfile({
      name: `${profile.name} (Copy)`,
      versionId: profile.versionId,
      accountId: profile.accountId || null,
      gameDir: profile.gameDir,
      javaArgs: profile.javaArgs,
      memory: profile.memory,
      resolution: profile.resolution ? { ...profile.resolution } : undefined,
      resourcePacks: profile.resourcePacks,
      performancePack: getPerformancePackSettings(profile),
      modMenu: profile.modMenu === true,
      isDefault: false,
    });
  };

  const resetForm = () => {
    setFormData({
      name: '',
      versionId: DEFAULT_HTR_FABRIC_VERSION,
      accountId: null,
      gameDir: '',
      javaArgs: '',
      minMemory: 512,
      maxMemory: 2048,
      resolutionWidth: 0,
      resolutionHeight: 0,
      resourcePacks: [],
      performancePack: getPerformancePackSettings(),
      modMenu: false,
    });
  };

  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen<IntegrityProgress>('htr-integrity-progress', ({ payload }) => {
      if (!active) return;
      setIntegrityChecks((current) => {
        const next = { ...current };
        Object.entries(next).forEach(([profileId, check]) => {
          if (check.versionId === payload.versionId && check.status === 'scanning') {
            next[profileId] = {
              ...check,
              progress: payload.totalFiles > 0
                ? Math.min(100, Math.round(payload.completedFiles / payload.totalFiles * 100))
                : 100,
            };
          }
        });
        return next;
      });
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      addLog({
        level: 'warn',
        message: 'Could not receive file verification progress',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog]);

  const resolveProfileGameDir = async (profile: GameProfile) => {
    const baseDirectory = profile.gameDir.trim()
      || settings.game.gameDirectory
      || await getMinecraftDirectory();
    const versionId = profile.versionId === 'latest-release'
      ? manifest?.latest.release || profile.versionId
      : profile.versionId;
    return getVersionedGameDirectory(baseDirectory, getMinecraftVersion(versionId));
  };

  const handleVerifyFiles = async (profile: GameProfile) => {
    if (!isTauri()) return;
    setIntegrityChecks((current) => ({
      ...current,
      [profile.id]: {
        versionId: profile.versionId,
        gameDir: profile.gameDir,
        status: 'scanning',
        progress: 0,
      },
    }));
    try {
      const gameDir = await resolveProfileGameDir(profile);
      setIntegrityChecks((current) => ({
        ...current,
        [profile.id]: { ...current[profile.id], gameDir },
      }));
      const report = await verifyMinecraftFiles(profile.versionId, gameDir);
      setIntegrityChecks((current) => ({
        ...current,
        [profile.id]: { ...current[profile.id], gameDir, status: 'complete', progress: 100, report },
      }));
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setIntegrityChecks((current) => ({
        ...current,
        [profile.id]: { ...current[profile.id], status: 'error', error: message },
      }));
    }
  };

  const handleRepairFiles = async (profile: GameProfile) => {
    const check = integrityChecks[profile.id];
    if (!check || !isTauri()) return;
    setIntegrityChecks((current) => ({
      ...current,
      [profile.id]: { ...current[profile.id], status: 'repairing', progress: 0, error: undefined },
    }));
    try {
      await repairMinecraftFiles(profile.versionId, check.gameDir);
      const report = await verifyMinecraftFiles(profile.versionId, check.gameDir);
      setIntegrityChecks((current) => ({
        ...current,
        [profile.id]: { ...current[profile.id], status: 'complete', progress: 100, report },
      }));
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setIntegrityChecks((current) => ({
        ...current,
        [profile.id]: { ...current[profile.id], status: 'error', error: message },
      }));
    }
  };

  const handleTabKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    const nextTab = showingAccounts ? 'profiles' : 'accounts';
    setActiveTab(nextTab);
    document.getElementById(nextTab === 'profiles' ? 'profiles-tab' : 'accounts-tab')?.focus();
  };

  useEffect(() => {
    if (!showCreateModal) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setShowCreateModal(false);
        setEditingProfile(null);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    requestAnimationFrame(() => profileNameInputRef.current?.focus());
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [showCreateModal]);

  useEffect(() => {
    if (showCreateModal) {
      wasProfileDialogOpenRef.current = true;
    } else if (wasProfileDialogOpenRef.current) {
      wasProfileDialogOpenRef.current = false;
      createProfileButtonRef.current?.focus();
    }
  }, [showCreateModal]);

  return (
    <div className="max-w-6xl mx-auto space-y-6 animate-in">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-heading font-semibold">Versions</h1>
          <p className="text-caption text-text-muted">Choose a Fabric version, manage launch settings, and verify files.</p>
        </div>
        {!showingAccounts && (
          <button
            ref={createProfileButtonRef}
            type="button"
            onClick={() => { resetForm(); setEditingProfile(null); setShowCreateModal(true); }}
            className="btn-primary flex items-center gap-2"
          >
            <Plus className="h-4 w-4" />
            New Version
          </button>
        )}
      </div>

      <div className="flex gap-6 border-b border-border" role="tablist" aria-label="Profile management" onKeyDown={handleTabKeyDown}>
        <button
          type="button"
          id="profiles-tab"
          role="tab"
          aria-selected={!showingAccounts}
          aria-controls="profiles-panel"
          tabIndex={!showingAccounts ? 0 : -1}
          onClick={() => setActiveTab('profiles')}
          className={`border-b-2 px-1 py-3 text-small font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
            !showingAccounts ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
          }`}
        >
          Your versions
        </button>
        <button
          type="button"
          id="accounts-tab"
          role="tab"
          aria-selected={showingAccounts}
          aria-controls="accounts-panel"
          tabIndex={showingAccounts ? 0 : -1}
          onClick={() => setActiveTab('accounts')}
          className={`border-b-2 px-1 py-3 text-small font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
            showingAccounts ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
          }`}
        >
          Minecraft accounts
        </button>
      </div>

      {showingAccounts ? (
        <div id="accounts-panel" role="tabpanel" aria-labelledby="accounts-tab">
          <AccountsScreen embedded />
        </div>
      ) : (
      <div id="profiles-panel" role="tabpanel" aria-labelledby="profiles-tab" className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <h2 className="text-small font-medium text-text-muted">{profiles.length} {profiles.length === 1 ? 'version' : 'versions'}</h2>
        <span className="text-caption text-text-subtle">{accounts.length} {accounts.length === 1 ? 'account' : 'accounts'}</span>
      </div>

      {profiles.length === 0 ? (
        <div className="glass-surface rounded-lg border-dashed border-border-strong p-10 text-center">
          <Cube className="mx-auto mb-4 h-10 w-10 text-text-subtle" />
          <h2 className="text-title font-semibold mb-2">No profiles yet</h2>
          <p className="text-body text-text-muted mb-6">Create your first profile to start playing</p>
          <button
            type="button"
            onClick={() => { resetForm(); setEditingProfile(null); setShowCreateModal(true); }}
            className="btn-primary"
          >
            <Plus className="h-4 w-4 mr-1" />
            Create Profile
          </button>
        </div>
      ) : (
        <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1fr)_320px]">
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 2xl:grid-cols-3">
          {profiles.map((profile) => {
            const integrityCheck = integrityChecks[profile.id];
            return (
            <article
              key={profile.id}
              className={`card p-4 ${
                profile.id === activeProfileId ? 'border-primary/50 bg-primary/5' : ''
              }`}
            >
              <div className="space-y-4">
                <div className="mb-4 flex items-start justify-between">
                  <div className="min-w-0">
                    <h3 className="truncate font-semibold" title={profile.name}>{profile.name}</h3>
                    <div className="mt-1 flex flex-wrap items-center gap-1.5">
                      <span className="badge badge-primary">Fabric</span>
                      <span className="text-caption text-text-muted">{getMinecraftVersion(profile.versionId)}</span>
                    </div>
                    <p className="text-caption text-text-subtle">Playtime · {formatPlaytime(profile.playtimeSeconds)}</p>
                  </div>
                  <span className={`badge shrink-0 ${profile.id === activeProfileId ? 'badge-success' : profile.isDefault ? 'badge-primary' : 'bg-surface-elevated text-text-muted'}`}>
                    {profile.id === activeProfileId ? 'Selected' : profile.isDefault ? 'Default' : 'Version'}
                  </span>
                </div>

                <div className="grid grid-cols-2 gap-x-4 gap-y-2 border-y border-border py-3 text-caption">
                  <span className="text-text-muted">Memory</span>
                  <span className="text-right font-mono text-text">{profile.memory.min}–{profile.memory.max} MB</span>
                  <span className="text-text-muted">Account</span>
                  <span className="truncate text-right text-text" title={accountNames.get(profile.accountId || '')}>
                    {profile.accountId
                      ? accountNames.get(profile.accountId) || 'Account unavailable'
                      : 'Use active account'}
                  </span>
                  <span className="text-text-muted">Resource packs</span>
                  <span className="text-right text-text">{profile.resourcePacks.length}</span>
                  <span className="text-text-muted">Performance Pack</span>
                  <span className="text-right text-text">
                    {getPerformancePackSettings(profile).enabled ? 'Automatic' : 'Off'}
                  </span>
                </div>

                <div className="flex items-center gap-2">
                  {profile.id !== activeProfileId && (
                    <button
                      type="button"
                      onClick={() => setActiveProfile(profile.id)}
                      className="btn-secondary flex-1 justify-center"
                    >
                      Use profile
                    </button>
                  )}
                <button
                  type="button"
                  onClick={() => {
                    setDetailProfileId(profile.id);
                    setDetailTab('overview');
                    requestAnimationFrame(() => document.getElementById('version-details')?.scrollIntoView({
                      behavior: settings.reduceMotion ? 'auto' : 'smooth',
                      block: 'start',
                    }));
                  }}
                  className="btn-secondary btn-icon"
                  aria-label={`View ${profile.name} details`}
                  title="View details"
                >
                  <Eye className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => handleEdit(profile)}
                  className="btn-secondary btn-icon"
                  aria-label={`Edit ${profile.name}`}
                  title="Edit profile"
                >
                  <Edit className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => handleDuplicate(profile)}
                  className="btn-secondary btn-icon"
                  aria-label={`Duplicate ${profile.name}`}
                  title="Duplicate profile"
                >
                  <Copy className="h-4 w-4" />
                </button>
                {!profile.isDefault && (
                  <button
                    type="button"
                    onClick={() => handleDelete(profile.id)}
                    className="btn-secondary btn-icon text-danger hover:bg-danger/10"
                    aria-label={`Delete ${profile.name}`}
                    title="Delete profile"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                )}
              </div>
              <div className="space-y-2 border-t border-border pt-3">
                <button
                  type="button"
                  onClick={() => void handleVerifyFiles(profile)}
                  disabled={integrityCheck?.status === 'scanning' || integrityCheck?.status === 'repairing'}
                  className="btn-secondary w-full justify-center"
                >
                  {integrityCheck?.status === 'scanning' || integrityCheck?.status === 'repairing'
                    ? <Loader2 className="h-4 w-4 animate-spin" />
                    : <ShieldCheck className="h-4 w-4" />}
                  {integrityCheck?.status === 'scanning'
                    ? 'Checking files…'
                    : integrityCheck?.status === 'repairing'
                      ? 'Repairing files…'
                      : integrityCheck?.status === 'error' ? 'Try verification again' : 'Verify files'}
                </button>
                {integrityCheck && (
                  <div className="rounded-lg bg-surface-elevated p-3 text-caption" aria-live="polite">
                    {(integrityCheck.status === 'scanning' || integrityCheck.status === 'repairing') && (
                      <>
                        <div className="flex items-center justify-between gap-2 text-text-muted">
                          <span>{integrityCheck.status === 'repairing' ? 'Repairing files…' : 'Checking game files…'}</span>
                          {integrityCheck.status === 'scanning' && <span>{integrityCheck.progress}%</span>}
                        </div>
                        {integrityCheck.status === 'scanning' && (
                          <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-border">
                            <div className="h-full rounded-full bg-primary transition-[width] duration-200" style={{ width: `${integrityCheck.progress}%` }} />
                          </div>
                        )}
                      </>
                    )}
                    {integrityCheck.status === 'complete' && integrityCheck.report && (
                      integrityCheck.report.corruptFiles.length === 0 ? (
                        <p className="flex items-center gap-2 text-success">
                          <CheckCircle2 className="h-4 w-4 shrink-0" />
                          All files OK · {integrityCheck.report.checkedFiles} checked
                        </p>
                      ) : (
                        <div className="space-y-2">
                          <p className="flex items-center gap-2 text-warning">
                            <AlertCircle className="h-4 w-4 shrink-0" />
                            {integrityCheck.report.corruptFiles.length} files are corrupted or missing
                          </p>
                          <button
                            type="button"
                            onClick={() => void handleRepairFiles(profile)}
                            className="btn-primary w-full justify-center"
                          >
                            <Wrench className="h-4 w-4" />
                            Repair files
                          </button>
                        </div>
                      )
                    )}
                    {integrityCheck.status === 'error' && (
                      <p className="break-words text-danger">{integrityCheck.error}</p>
                    )}
                  </div>
                )}
              </div>
              </div>
            </article>
            );
          })}
        </div>
        {detailProfile && (
          <aside className="glass-surface sticky top-5 rounded-lg border border-border p-4" aria-label="Selected version">
            <p className="eyebrow">Selected version</p>
            <div className="mt-3 flex items-center gap-2">
              <span className="badge badge-primary">Fabric</span>
              <span className="text-caption text-text-muted">
                {getMinecraftVersion(detailProfile.versionId)}
              </span>
            </div>
            <h2 className="mt-3 text-xl font-semibold">{detailProfile.name}</h2>
            <p className="mt-1 text-caption text-text-muted">
              {formatPlaytime(detailProfile.playtimeSeconds)} played · {detailProfile.sessionCount || 0} sessions
            </p>
            <div className="mt-5 grid gap-2">
              <button
                type="button"
                className="btn-primary w-full justify-center"
                onClick={() => {
                  setActiveProfile(detailProfile.id);
                  setActiveTab('play');
                  requestTrayPlay();
                }}
              >
                Launch
              </button>
              <button
                type="button"
                className="btn-secondary w-full justify-center"
                onClick={() => document.getElementById('version-details')?.scrollIntoView({
                  behavior: settings.reduceMotion ? 'auto' : 'smooth',
                  block: 'start',
                })}
              >
                View details
              </button>
            </div>
          </aside>
        )}
        </div>
      )}
      </div>
      )}

      {!showingAccounts && detailProfile && (
        <section id="version-details" className="glass-surface scroll-mt-4 rounded-xl p-4 sm:p-5">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div>
              <p className="eyebrow">Version details</p>
              <h2 className="mt-1 text-2xl font-semibold">{detailProfile.name}</h2>
              <p className="mt-1 text-caption text-text-muted">
                Minecraft {getMinecraftVersion(detailProfile.versionId)} · Fabric · HTR Client
              </p>
              {isUnsupportedSavedProfile(detailProfile.versionId) && (
                <p className="mt-2 text-caption text-warning" role="status">
                  Unsupported in this version. This saved profile is kept unchanged and cannot be launched.
                </p>
              )}
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                className="btn-primary"
                disabled={isUnsupportedSavedProfile(detailProfile.versionId)}
                onClick={() => {
                  setActiveProfile(detailProfile.id);
                  setActiveTab('play');
                  requestTrayPlay();
                }}
              >
                Launch
              </button>
              <button type="button" className="btn-secondary" onClick={() => handleEdit(detailProfile)}>
                Settings
              </button>
            </div>
          </div>

          <div className="mt-5 flex gap-1 overflow-x-auto border-b border-border" role="tablist" aria-label="Version details">
            {(['overview', 'logs', 'mods', 'textures', 'settings'] as VersionDetailTab[]).map((tab) => (
              <button
                key={tab}
                type="button"
                role="tab"
                aria-selected={detailTab === tab}
                className={`shrink-0 border-b-2 px-3 py-2 text-small font-medium capitalize ${
                  detailTab === tab ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
                }`}
                onClick={() => {
                  setDetailTab(tab);
                }}
              >
                {tab}
              </button>
            ))}
          </div>

          {detailTab === 'overview' && (
            <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              <DetailStat label="Total playtime" value={formatPlaytime(detailProfile.playtimeSeconds)} />
              <DetailStat label="Sessions" value={String(detailProfile.sessionCount || 0)} />
              <DetailStat
                label="Average session"
                value={detailProfile.sessionCount
                  ? formatPlaytime((detailProfile.playtimeSeconds || 0) / detailProfile.sessionCount)
                  : '0m'}
              />
              <DetailStat
                label="Active days"
                value={String(new Set((detailProfile.playHistory || []).map((entry) => entry.date)).size)}
              />
            </div>
          )}
          {detailTab === 'logs' && (
            <div className="mt-4 flex flex-wrap gap-2">
              <button type="button" className="btn-secondary" onClick={() => void openLatestLog(detailProfile.gameDir)}>Open latest log</button>
              <button type="button" className="btn-secondary" onClick={() => void openGameFolder(detailProfile.gameDir)}>Open game folder</button>
              <button type="button" className="btn-secondary" onClick={async () => {
                try {
                  const report = await getLatestCrashReport(detailProfile.gameDir);
                  await navigator.clipboard.writeText(report || 'No crash report found.');
                  await showMessage({ title: 'Crash Report', message: report ? 'Crash report copied.' : 'No crash report was found.', kind: report ? 'info' : 'warning' });
                } catch (error) {
                  await showMessage({ title: 'Crash Report', message: error instanceof Error ? error.message : 'Could not copy crash report.', kind: 'error' });
                }
              }}>Copy crash report</button>
            </div>
          )}
          {detailTab === 'mods' && (
            <div className="mt-4 space-y-3">
              <p className="text-caption text-text-muted">Managed mods and performance toggles for this profile.</p>
              <button type="button" className="btn-secondary" onClick={() => setActiveTab('mods')}>Open Mods page</button>
              <button type="button" className="btn-secondary" onClick={() => setActiveTab('find-mods')}>Browse Modrinth / CurseForge</button>
            </div>
          )}
          {detailTab === 'textures' && (
            <div className="mt-4 flex flex-wrap items-center gap-3">
              <p className="text-caption text-text-muted">Resource packs for this profile.</p>
              <button type="button" className="btn-secondary" onClick={() => setActiveTab('textures')}>Manage textures</button>
              <button type="button" className="btn-secondary" onClick={() => void openExternal('https://packsmc.com/')}>Browse packsmc.com</button>
            </div>
          )}
          {detailTab === 'settings' && (
            <div className="mt-4 flex flex-wrap gap-2">
              <button type="button" className="btn-secondary" onClick={() => handleEdit(detailProfile)}>Edit profile</button>
              <button type="button" className="btn-secondary" onClick={() => handleDuplicate(detailProfile)}>Duplicate</button>
            </div>
          )}
        </section>
      )}

      {!showingAccounts && showCreateModal && createPortal(
        <div
          className="fixed inset-0 z-[130] flex items-center justify-center overflow-y-auto bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) {
              setShowCreateModal(false);
              setEditingProfile(null);
            }
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="profile-dialog-title"
            className="glass-surface-strong flex max-h-[calc(100dvh-32px)] w-full max-w-2xl flex-col overflow-hidden rounded-lg shadow-elevated animate-in"
            onKeyDown={trapTabFocus}
          >
            <div className="flex shrink-0 items-center justify-between border-b border-border p-5">
              <h2 id="profile-dialog-title" className="text-title font-semibold">{editingProfile ? 'Edit profile' : 'New profile'}</h2>
              <button type="button" onClick={() => { setShowCreateModal(false); setEditingProfile(null); }} className="btn-icon" aria-label="Close dialog">
                <X className="h-5 w-5" />
              </button>
            </div>
            <form onSubmit={handleSubmit} className="min-h-0 overflow-y-auto p-5 space-y-4">
              <div className="space-y-2">
                <label htmlFor="profile-name" className="label">Profile name</label>
                <input
                  id="profile-name"
                  ref={profileNameInputRef}
                  type="text"
                  value={formData.name}
                  onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                  placeholder="My Profile"
                  className="input"
                  required
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-version" className="label">Version</label>
                <AnchoredSelect
                  id="profile-version"
                  label="Profile version"
                  value={formData.versionId}
                  onChange={(versionId) => setFormData({ ...formData, versionId })}
                  options={HTR_FABRIC_VERSION_OPTIONS}
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-account" className="label">Account</label>
                <AnchoredSelect
                  id="profile-account"
                  label="Profile account"
                  value={formData.accountId || ''}
                  onChange={(accountId) => setFormData({ ...formData, accountId: accountId || null })}
                  options={[
                    { value: '', label: 'Use active account' },
                    ...accounts.map((account) => ({ value: account.id, label: `${account.username} (${account.type})` })),
                  ]}
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-game-directory" className="label">Game directory (optional)</label>
                <input
                  id="profile-game-directory"
                  type="text"
                  value={formData.gameDir}
                  onChange={(e) => setFormData({ ...formData, gameDir: e.target.value })}
                  placeholder="Leave empty for default"
                  className="input"
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-jvm-arguments" className="label">JVM arguments (optional)</label>
                <input
                  id="profile-jvm-arguments"
                  type="text"
                  value={formData.javaArgs}
                  onChange={(e) => setFormData({ ...formData, javaArgs: e.target.value })}
                  placeholder="-Xms512M -Xmx4G -XX:+UseG1GC"
                  className="input font-mono text-small"
                />
              </div>

              <section className="space-y-3 rounded-lg border border-border p-4" aria-labelledby="profile-performance-pack-heading">
                <div className="flex items-start justify-between gap-4">
                  <div>
                    <h3 id="profile-performance-pack-heading" className="font-medium">Automatic Performance Pack</h3>
                    <p className="mt-1 text-caption text-text-muted">
                      Resolve and verify compatible Fabric mods from Modrinth before this profile launches.
                    </p>
                  </div>
                  <label className="flex shrink-0 items-center gap-2 text-caption">
                    <input
                      type="checkbox"
                      checked={formData.performancePack.enabled}
                      onChange={(event) => setFormData({
                        ...formData,
                        performancePack: {
                          ...formData.performancePack,
                          enabled: event.target.checked,
                        },
                      })}
                    />
                    Enable
                  </label>
                </div>
                <div className="grid gap-2 sm:grid-cols-2">
                  {PERFORMANCE_PACK_MODS.map((mod) => (
                    <label key={mod.key} className="flex items-start gap-2 rounded-md bg-surface-elevated p-2 text-small">
                      <input
                        type="checkbox"
                        disabled={!formData.performancePack.enabled}
                        checked={formData.performancePack.mods[mod.key]}
                        onChange={(event) => setFormData({
                          ...formData,
                          performancePack: {
                            ...formData.performancePack,
                            mods: {
                              ...formData.performancePack.mods,
                              [mod.key]: event.target.checked,
                            },
                          },
                        })}
                      />
                      <span>
                        <span className="block font-medium">{mod.name}</span>
                        <span className="text-caption text-text-muted">{mod.description}</span>
                      </span>
                    </label>
                  ))}
                </div>
              </section>

              <section className="space-y-2 rounded-lg border border-border p-4" aria-labelledby="profile-mod-menu-heading">
                <div className="flex items-start justify-between gap-4">
                  <div>
                    <h3 id="profile-mod-menu-heading" className="font-medium">Mod Menu</h3>
                    <p className="mt-1 text-caption text-text-muted">
                      Optional external Mod Menu integration for Minecraft 1.21.11. Off uses the built-in HTR Mods screen.
                    </p>
                  </div>
                  <label className="flex shrink-0 items-center gap-2 text-caption">
                    <input
                      type="checkbox"
                      checked={formData.modMenu}
                      onChange={(event) => setFormData({ ...formData, modMenu: event.target.checked })}
                    />
                    Enable
                  </label>
                </div>
              </section>

              <div className="space-y-2">
                <p className="label">Resolution (optional)</p>
                <div className="grid grid-cols-2 gap-3">
                  <label className="sr-only" htmlFor="profile-resolution-width">Resolution width</label>
                  <input
                    id="profile-resolution-width"
                    type="number"
                    min={640}
                    max={7680}
                    value={formData.resolutionWidth || ''}
                    onChange={(event) => setFormData({
                      ...formData,
                      resolutionWidth: Number.parseInt(event.target.value, 10) || 0,
                    })}
                    placeholder="Width"
                    className="input"
                  />
                  <label className="sr-only" htmlFor="profile-resolution-height">Resolution height</label>
                  <input
                    id="profile-resolution-height"
                    type="number"
                    min={360}
                    max={4320}
                    value={formData.resolutionHeight || ''}
                    onChange={(event) => setFormData({
                      ...formData,
                      resolutionHeight: Number.parseInt(event.target.value, 10) || 0,
                    })}
                    placeholder="Height"
                    className="input"
                  />
                </div>
                <p className="text-caption text-text-muted">Leave both blank to use the game's default resolution.</p>
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div className="space-y-2">
                  <label htmlFor="profile-min-memory" className="label">Minimum memory (MB)</label>
                  <input
                    id="profile-min-memory"
                    type="number"
                    value={formData.minMemory}
                    onChange={(e) => setFormData({ ...formData, minMemory: parseInt(e.target.value) || 512 })}
                    min={256}
                    max={formData.maxMemory}
                    className="input"
                    disabled={settings.game.automaticMemory}
                  />
                </div>
                <div className="space-y-2">
                  <label htmlFor="profile-max-memory" className="label">Maximum memory (MB)</label>
                  <input
                    id="profile-max-memory"
                    type="number"
                    value={formData.maxMemory}
                    onChange={(e) => setFormData({ ...formData, maxMemory: parseInt(e.target.value) || 2048 })}
                    min={formData.minMemory}
                    max={16384}
                    className="input"
                    disabled={settings.game.automaticMemory}
                  />
                </div>
              </div>
              {settings.game.automaticMemory && (
                <p className="text-caption text-text-muted">
                  Automatic memory is enabled in Settings. Disable it there to set an advanced override.
                </p>
              )}

              <div className="flex justify-end gap-3 pt-4 border-t border-border">
                <button type="button" onClick={() => { setShowCreateModal(false); setEditingProfile(null); }} className="btn-secondary">
                  Cancel
                </button>
                <button type="submit" className="btn-primary">
                  <Save className="h-4 w-4 mr-1" />
                  {editingProfile ? 'Save Changes' : 'Create Profile'}
                </button>
              </div>
            </form>
          </div>
        </div>,
        document.body
      )}
    </div>
  );
}

function DetailStat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-border bg-surface-elevated/40 p-3">
      <p className="text-caption text-text-muted">{label}</p>
      <p className="mt-1 text-xl font-semibold">{value}</p>
    </div>
  );
}