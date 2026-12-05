import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { useProfileStore } from '../stores/appStore';
import { Plus, Save, X } from 'lucide-react';
import { useAccountStore } from '../stores/appStore';
import { useAppStore } from '../stores/appStore';
import { AccountsScreen } from './AccountsScreen';
import { ModsScreen } from './ModsScreen';
import { TexturesScreen } from './TexturesScreen';
import type { GameProfile } from '../types';
import { trapTabFocus } from '../lib/focus';
import { AnchoredSelect } from '../components/AnchoredSelect';
import { openLatestLog, openGameFolder, getLatestCrashReport, getMinecraftDirectory, showMessage } from '../tauri-commands';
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
  setPerformancePackPreset,
  getPerformancePackConflicts,
} from '../lib/performancePack';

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
    settings,
    requestTrayPlay,
  } = useAppStore();
  const { profiles, activeProfileId, createProfile, updateProfile, setActiveProfile } = useProfileStore();
  const { accounts } = useAccountStore();
  const showingAccounts = activeTab === 'accounts';

  const [editingProfile, setEditingProfile] = useState<GameProfile | null>(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [detailTab, setDetailTab] = useState<VersionDetailTab>('overview');
  const detailProfile = profiles.find((profile) => profile.id === activeProfileId) || profiles[0];
  const resolveProfileGameDirectory = async (profile: GameProfile): Promise<string> => {
    const baseDirectory = profile.gameDir.trim()
      || settings.game.gameDirectory
      || await getMinecraftDirectory();
    return getVersionedGameDirectory(baseDirectory, getMinecraftVersion(profile.versionId));
  };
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
      </div>
      )}

      {!showingAccounts && detailProfile && (
        <section id="version-details" className="profiles-detail-section glass-surface -mt-5 scroll-mt-4 rounded-xl p-4 sm:p-5">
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
              <button type="button" className="btn-secondary" onClick={async () => {
                try {
                  await openLatestLog(await resolveProfileGameDirectory(detailProfile));
                } catch (error) {
                  await showMessage({ title: 'Could Not Open Latest Log', message: error instanceof Error ? error.message : String(error), kind: 'error' });
                }
              }}>Open latest log</button>
              <button type="button" className="btn-secondary" onClick={async () => {
                try {
                  await openGameFolder(await resolveProfileGameDirectory(detailProfile));
                } catch (error) {
                  await showMessage({ title: 'Could Not Open Game Folder', message: error instanceof Error ? error.message : String(error), kind: 'error' });
                }
              }}>Open game folder</button>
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
            <div className="mt-4">
              <ModsScreen embedded />
            </div>
          )}
          {detailTab === 'textures' && (
            <div className="mt-4">
              <TexturesScreen embedded />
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
                {formData.performancePack.needsPrompt && (
                  <div className="rounded-md border border-warning/40 bg-warning/10 p-3 text-caption">
                    New performance mods are available. Accept the Recommended preset or dismiss this prompt; existing mod choices will not change automatically.
                    <div className="mt-2 flex gap-2">
                      <button type="button" className="btn-secondary" onClick={() => setFormData({
                        ...formData,
                        performancePack: {
                          ...formData.performancePack,
                          preset: 'recommended',
                          needsPrompt: false,
                          mods: setPerformancePackPreset('recommended'),
                        },
                      })}>Accept Recommended</button>
                      <button type="button" className="btn-secondary" onClick={() => setFormData({
                        ...formData,
                        performancePack: {
                          ...formData.performancePack,
                          promptDismissed: true,
                          needsPrompt: false,
                        },
                      })}>Dismiss</button>
                    </div>
                  </div>
                )}
                <div className="flex flex-wrap gap-2">
                  <select
                    className="input"
                    aria-label="Performance Pack preset"
                    value={formData.performancePack.preset || 'custom'}
                    onChange={(event) => {
                      const preset = event.target.value;
                      if (preset === 'custom') {
                        setFormData({ ...formData, performancePack: { ...formData.performancePack, preset: 'custom' } });
                      } else {
                        setFormData({
                          ...formData,
                          performancePack: {
                            ...formData.performancePack,
                            preset: preset as 'recommended' | 'max-fps' | 'low-ram' | 'minimal',
                            mods: setPerformancePackPreset(preset as 'recommended' | 'max-fps' | 'low-ram' | 'minimal'),
                          },
                        });
                      }
                    }}
                  >
                    <option value="recommended">Recommended</option>
                    <option value="max-fps">Max FPS</option>
                    <option value="low-ram">Low RAM</option>
                    <option value="minimal">Minimal</option>
                    <option value="custom">Custom</option>
                  </select>
                  <button
                    type="button"
                    className="btn-secondary"
                    onClick={() => setFormData({
                      ...formData,
                      performancePack: {
                        ...formData.performancePack,
                        preset: 'minimal',
                        mods: setPerformancePackPreset('minimal'),
                      },
                    })}
                  >
                    Safe mode
                  </button>
                </div>
                {getPerformancePackConflicts(formData.performancePack.mods).length > 0 && (
                  <p className="text-caption text-warning">
                    Conflicting Performance Pack choices are blocked until they are disabled.
                  </p>
                )}
                <div className="grid gap-2 sm:grid-cols-2">
                  {PERFORMANCE_PACK_MODS.map((mod) => (
                    <label key={mod.key} className="flex items-start gap-2 rounded-md bg-surface-elevated p-2 text-small">
                      <input
                        type="checkbox"
                        disabled={!formData.performancePack.enabled}
                        checked={formData.performancePack.mods[mod.key]}
                        onChange={(event) => {
                          if (event.target.checked && mod.conflicts.length > 0) {
                            showMessage({
                              title: 'Conflicting Performance Mod',
                              message: `${mod.name} conflicts with the HTR Client HUD and was not enabled.`,
                              kind: 'warning',
                            });
                            return;
                          }
                          setFormData({
                            ...formData,
                            performancePack: {
                              ...formData.performancePack,
                              mods: {
                                ...formData.performancePack.mods,
                                [mod.key]: event.target.checked,
                              },
                            },
                          });
                        }}
                      />
                      <span>
                        <span className="block font-medium">{mod.name}</span>
                        <span className="text-caption text-text-muted">{mod.description}</span>
                        <span className="mt-1 flex flex-wrap gap-1 text-caption text-text-subtle">
                          <span>{mod.category}</span>
                          {mod.requiredDependency && <span>Required dependency</span>}
                          {mod.risky && <span>Riskier / opt-in</span>}
                          {mod.conflicts.length > 0 && <span>Conflicts with HTR Client HUD</span>}
                        </span>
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