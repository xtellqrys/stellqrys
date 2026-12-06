import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { useProfileStore } from '../stores/appStore';
import { AlertTriangle, CheckCircle, Plus, Save, Trash2, X } from 'lucide-react';
import { useAccountStore } from '../stores/appStore';
import { useAppStore } from '../stores/appStore';
import { AccountsScreen } from './AccountsScreen';
import { ModsScreen } from './ModsScreen';
import { TexturesScreen } from './TexturesScreen';
import type { GameProfile } from '../types';
import { trapTabFocus } from '../lib/focus';
import { AnchoredSelect } from '../components/AnchoredSelect';
import { isTauri } from '@tauri-apps/api/core';
import { getCurrentWebview } from '@tauri-apps/api/webview';
import {
  openLatestLog,
  openGameFolder,
  getLatestCrashReport,
  getMinecraftDirectory,
  getMinecraftReleaseArt,
  copyMapFolder,
  listMaps,
  openMapsFolder,
  listBundledDuplicateFiles,
  removeBundledDuplicateFiles,
  showMessage,
} from '../tauri-commands';
import {
  getHtrFabricProfileId,
  getMinecraftVersion,
  getVersionedGameDirectory,
  isUnsupportedSavedProfile,
  HTR_CLIENT_VERSIONS,
} from '../lib/htrVersions';
import {
  getExtraPerformanceModSettings,
  EXTRA_PERFORMANCE_MODS,
} from '../lib/performancePack';
import { BUNDLED_PERFORMANCE_MODS } from '../lib/bundledMods';

type VersionDetailTab = 'overview' | 'logs' | 'mods' | 'textures' | 'maps' | 'settings';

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
  const { profiles, activeProfileId, createProfile, updateProfile, deleteProfile, setActiveProfile } = useProfileStore();
  const { accounts } = useAccountStore();
  const showingAccounts = activeTab === 'accounts';

  const [editingProfile, setEditingProfile] = useState<GameProfile | null>(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [pendingProfileDelete, setPendingProfileDelete] = useState<GameProfile | null>(null);
  const [profileDeletedNotice, setProfileDeletedNotice] = useState<string | null>(null);
  const [pendingDuplicateRemoval, setPendingDuplicateRemoval] = useState<string[] | null>(null);
  const [detailTab, setDetailTab] = useState<VersionDetailTab>('overview');
  const detailProfile = profiles.find((profile) => profile.id === activeProfileId) || profiles[0];
  const [bundledDuplicates, setBundledDuplicates] = useState<string[]>([]);
  const [maps, setMaps] = useState<Array<{ name: string }>>([]);
  const [isDraggingMap, setIsDraggingMap] = useState(false);
  const mapDropZoneRef = useRef<HTMLButtonElement>(null);
  const [releaseArtUrl, setReleaseArtUrl] = useState<string | null>(null);
  const [showBundledNotice, setShowBundledNotice] = useState(
    () => localStorage.getItem('htr.bundled-mods-banner-dismissed') !== '1',
  );
  const resolveProfileGameDirectory = async (profile: GameProfile): Promise<string> => {
    const baseDirectory = profile.gameDir.trim()
      || settings.game.gameDirectory
      || await getMinecraftDirectory();
    return getVersionedGameDirectory(baseDirectory, getMinecraftVersion(profile.versionId));
  };

  useEffect(() => {
    let active = true;
    if (!detailProfile) return;
    void resolveProfileGameDirectory(detailProfile)
      .then((directory) => listBundledDuplicateFiles(directory))
      .then((duplicates) => {
        if (active) setBundledDuplicates(duplicates);
      })
      .catch(() => {
        if (active) setBundledDuplicates([]);
      });
    return () => {
      active = false;
    };
  }, [detailProfile?.id, detailProfile?.gameDir, detailProfile?.versionId, settings.game.gameDirectory]);
  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    void getMinecraftReleaseArt()
      .then((url) => {
        if (active) setReleaseArtUrl(url);
      })
      .catch(() => {
        if (active) setReleaseArtUrl(null);
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (!detailProfile || detailTab !== 'maps') return;
    let active = true;
    void resolveProfileGameDirectory(detailProfile)
      .then((directory) => listMaps(directory))
      .then((entries) => {
        if (active) setMaps(entries);
      })
      .catch(() => {
        if (active) setMaps([]);
      });
    return () => {
      active = false;
    };
  }, [detailProfile?.id, detailProfile?.gameDir, detailProfile?.versionId, detailTab, settings.game.gameDirectory]);

  useEffect(() => {
    if (!isTauri() || detailTab !== 'maps' || !detailProfile) return;
    let unlisten: (() => void) | undefined;
    let disposed = false;
    const isOverMapZone = (position: { x: number; y: number }) => {
      const bounds = mapDropZoneRef.current?.getBoundingClientRect();
      if (!bounds) return false;
      const scale = window.devicePixelRatio || 1;
      const x = position.x / scale;
      const y = position.y / scale;
      return x >= bounds.left && x <= bounds.right && y >= bounds.top && y <= bounds.bottom;
    };
    void getCurrentWebview().onDragDropEvent((event) => {
      const payload = event.payload;
      if (payload.type === 'enter' || payload.type === 'over') {
        setIsDraggingMap(isOverMapZone(payload.position));
      } else if (payload.type === 'leave') {
        setIsDraggingMap(false);
      } else {
        const droppedOnZone = isOverMapZone(payload.position);
        setIsDraggingMap(false);
        if (!droppedOnZone) return;
        void (async () => {
          try {
            const directory = await resolveProfileGameDirectory(detailProfile);
            let copied = 0;
            for (const source of payload.paths) {
              try {
                await copyMapFolder(source, directory);
                copied += 1;
              } catch (error) {
                await showMessage({
                  title: 'Could Not Copy Map',
                  message: error instanceof Error ? error.message : String(error),
                  kind: 'error',
                });
              }
            }
            if (copied > 0) setMaps(await listMaps(directory));
          } catch (error) {
            await showMessage({
              title: 'Could Not Copy Map',
              message: error instanceof Error ? error.message : String(error),
              kind: 'error',
            });
          }
        })();
      }
    }).then((dispose) => {
      if (disposed) dispose();
      else unlisten = dispose;
    });
    return () => {
      disposed = true;
      unlisten?.();
    };
  }, [detailProfile?.id, detailProfile?.gameDir, detailProfile?.versionId, detailTab, settings.game.gameDirectory]);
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
    performancePack: getExtraPerformanceModSettings(),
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
      performancePack: getExtraPerformanceModSettings(profile),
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
      performancePack: getExtraPerformanceModSettings(profile),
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
      performancePack: getExtraPerformanceModSettings(),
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
          <h1 className="text-heading font-semibold">Profiles</h1>
          <p className="text-caption text-text-muted">Choose a profile, manage launch settings, and verify files.</p>
        </div>
        {!showingAccounts && (
          <button
            ref={createProfileButtonRef}
            type="button"
            onClick={() => { resetForm(); setEditingProfile(null); setShowCreateModal(true); }}
            className="btn-primary flex items-center gap-2"
          >
            <Plus className="h-4 w-4" />
            New profile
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
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {profiles.map((profile) => (
            <button
              type="button"
              key={profile.id}
              onClick={() => {
                setActiveProfile(profile.id);
                setDetailTab('overview');
                setPendingProfileDelete(null);
                document.getElementById('version-details')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
              }}
              className={`play-profile-card min-h-24 ${profile.id === activeProfileId ? 'play-profile-card--selected' : ''}`}
            >
              <span
                className="play-profile-card__art"
                aria-hidden="true"
                style={releaseArtUrl ? {
                  backgroundImage: `linear-gradient(135deg, rgb(10 8 20 / 8%), rgb(10 8 20 / 24%)), url("${releaseArtUrl}")`,
                  backgroundPosition: 'center',
                  backgroundSize: 'cover',
                } : undefined}
              />
              <span className="min-w-0 text-left">
                <span className="block truncate text-body font-semibold">{profile.name}</span>
                <span className="block text-caption text-text-muted">
                  Minecraft {getMinecraftVersion(profile.versionId)} · Fabric
                </span>
              </span>
            </button>
          ))}
          <button
            type="button"
            className="play-profile-card play-profile-card--add"
            onClick={() => { resetForm(); setEditingProfile(null); setShowCreateModal(true); }}
          >
            <Plus className="h-5 w-5" />
            <span className="text-caption font-semibold">Create profile</span>
          </button>
        </div>
      </div>
      )}

      {!showingAccounts && detailProfile && (
        <section
          id="version-details"
          className="profiles-detail-section glass-surface -mt-5 scroll-mt-4 overflow-hidden rounded-xl p-4 sm:p-5"
          style={releaseArtUrl ? {
            backgroundImage: `linear-gradient(90deg, rgb(10 8 20 / 88%), rgb(10 8 20 / 58%) 70%, rgb(10 8 20 / 28%)), url("${releaseArtUrl}")`,
            backgroundPosition: 'center',
            backgroundSize: 'cover',
          } : undefined}
        >
          <div className="relative z-10 flex flex-wrap items-start justify-between gap-4">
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
              <button
                type="button"
                className="btn-danger"
                onClick={() => setPendingProfileDelete(detailProfile)}
              >
                Delete
              </button>
            </div>
          </div>

          <div className="mt-5 flex gap-1 overflow-x-auto border-b border-border" role="tablist" aria-label="Version details">
            {(['overview', 'logs', 'mods', 'textures', 'maps', 'settings'] as VersionDetailTab[]).map((tab) => (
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
          {detailTab === 'maps' && (
            <div className="mt-4 space-y-4">
              <button
                type="button"
                ref={mapDropZoneRef}
                aria-label="Drag Minecraft map folders here"
                className={`w-full rounded-lg border border-dashed p-5 text-center transition-colors ${
                  isDraggingMap ? 'border-primary bg-primary/10' : 'border-border bg-surface'
                }`}
                onClick={async () => {
                  try {
                    const directory = await resolveProfileGameDirectory(detailProfile);
                    await openMapsFolder(directory);
                  } catch (error) {
                    await showMessage({
                      title: 'Could Not Open Maps Folder',
                      message: error instanceof Error ? error.message : String(error),
                      kind: 'error',
                    });
                  }
                }}
              >
                <p className="font-medium">{isDraggingMap ? 'Drop map folders here' : 'Drag map folders here'}</p>
                <p className="mt-1 text-caption text-text-muted">
                  Each folder must contain a Minecraft level.dat file.
                </p>
              </button>
              <div className="card-elevated p-4">
                <h3 className="text-small font-semibold">Installed maps</h3>
                {maps.length === 0 ? (
                  <p className="mt-2 text-caption text-text-muted">No maps were found in this profile's saves folder.</p>
                ) : (
                  <ul className="mt-3 space-y-2">
                    {maps.map((map) => (
                      <li key={map.name} className="rounded-lg border border-border p-3 text-small">
                        {map.name}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          )}
          {detailTab === 'settings' && (
            <div className="mt-4 space-y-3">
              {bundledDuplicates.length > 0 && (
                <div className="rounded-md border border-warning/40 bg-warning/10 p-3">
                  <p className="text-small font-medium">Standalone copies of bundled performance mods were found</p>
                  <p className="mt-1 text-caption text-text-muted">
                    {bundledDuplicates.join(', ')}
                  </p>
                  <button
                    type="button"
                    className="btn-secondary mt-3"
                    onClick={() => setPendingDuplicateRemoval(bundledDuplicates)}
                  >
                    Remove tracked duplicates
                  </button>
                </div>
              )}
              <div className="flex flex-wrap gap-2">
                <button type="button" className="btn-secondary" onClick={() => handleEdit(detailProfile)}>Edit profile</button>
                <button type="button" className="btn-secondary" onClick={() => handleDuplicate(detailProfile)}>Duplicate</button>
              </div>
            </div>
          )}
        </section>
      )}

      {pendingProfileDelete && createPortal(
        <div
          className="fixed inset-0 z-[130] flex items-center justify-center bg-overlay p-4"
          role="presentation"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setPendingProfileDelete(null);
          }}
        >
          <section
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="delete-profile-title"
            aria-describedby="delete-profile-description"
            className="card-elevated w-full max-w-md overflow-hidden animate-in"
            onKeyDown={trapTabFocus}
          >
            <div className="flex items-start gap-3 border-b border-border p-5">
              <div className="grid h-10 w-10 shrink-0 place-items-center rounded-full bg-danger/15 text-danger">
                <Trash2 className="h-5 w-5" aria-hidden="true" />
              </div>
              <div className="min-w-0">
                <h2 id="delete-profile-title" className="text-title font-semibold">Delete profile</h2>
                <p id="delete-profile-description" className="mt-1 break-words text-small text-text-muted">
                  Delete <strong className="text-text">"{pendingProfileDelete.name}"</strong>? This cannot be undone.
                </p>
              </div>
            </div>
            <footer className="flex justify-end gap-2 p-4">
              <button type="button" className="btn-secondary" onClick={() => setPendingProfileDelete(null)}>Cancel</button>
              <button
                type="button"
                className="btn-danger"
                onClick={() => {
                  const name = pendingProfileDelete.name;
                  deleteProfile(pendingProfileDelete.id);
                  setPendingProfileDelete(null);
                  setProfileDeletedNotice(`Deleted "${name}".`);
                }}
              >
                <Trash2 className="mr-2 h-4 w-4" />
                Delete
              </button>
            </footer>
          </section>
        </div>,
        document.body,
      )}

      {pendingDuplicateRemoval && createPortal(
        <div
          className="fixed inset-0 z-[130] flex items-center justify-center bg-overlay p-4"
          role="presentation"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setPendingDuplicateRemoval(null);
          }}
        >
          <section
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="remove-duplicates-title"
            aria-describedby="remove-duplicates-description"
            className="card-elevated w-full max-w-md overflow-hidden animate-in"
            onKeyDown={trapTabFocus}
          >
            <div className="flex items-start gap-3 border-b border-border p-5">
              <div className="grid h-10 w-10 shrink-0 place-items-center rounded-full bg-warning/15 text-warning">
                <AlertTriangle className="h-5 w-5" aria-hidden="true" />
              </div>
              <div className="min-w-0">
                <h2 id="remove-duplicates-title" className="text-title font-semibold">Remove duplicate mods</h2>
                <p id="remove-duplicates-description" className="mt-2 text-small text-text-muted">
                  Remove only these tracked standalone copies:
                </p>
                <ul className="mt-2 max-h-40 overflow-y-auto space-y-1 text-caption">
                  {pendingDuplicateRemoval.map((file) => <li key={file} className="break-all">{file}</li>)}
                </ul>
              </div>
            </div>
            <footer className="flex justify-end gap-2 p-4">
              <button type="button" className="btn-secondary" onClick={() => setPendingDuplicateRemoval(null)}>Cancel</button>
              <button
                type="button"
                className="btn-primary"
                onClick={async () => {
                  try {
                    const directory = await resolveProfileGameDirectory(detailProfile);
                    const removed = await removeBundledDuplicateFiles(directory);
                    setBundledDuplicates([]);
                    setProfileDeletedNotice(
                      removed.length > 0
                        ? `Removed ${removed.length} tracked duplicate file(s).`
                        : 'No tracked duplicate files remained.',
                    );
                  } catch (error) {
                    setProfileDeletedNotice(error instanceof Error ? error.message : 'Could not remove duplicates.');
                  } finally {
                    setPendingDuplicateRemoval(null);
                  }
                }}
              >
                Remove copies
              </button>
            </footer>
          </section>
        </div>,
        document.body,
      )}

      {profileDeletedNotice && createPortal(
        <div
          className="fixed inset-0 z-[130] flex items-center justify-center bg-overlay p-4"
          role="presentation"
        >
          <section
            role="status"
            aria-modal="true"
            aria-labelledby="profile-action-title"
            className="card-elevated w-full max-w-md overflow-hidden animate-in"
            onKeyDown={trapTabFocus}
          >
            <div className="flex items-start gap-3 border-b border-border p-5">
              <div className="grid h-10 w-10 shrink-0 place-items-center rounded-full bg-success/15 text-success">
                <CheckCircle className="h-5 w-5" aria-hidden="true" />
              </div>
              <div className="min-w-0">
                <h2 id="profile-action-title" className="text-title font-semibold">Action complete</h2>
                <p className="mt-1 break-words text-small text-text-muted">
                  {profileDeletedNotice}
                </p>
              </div>
            </div>
            <footer className="flex justify-end p-4">
              <button type="button" className="btn-primary" onClick={() => setProfileDeletedNotice(null)}>OK</button>
            </footer>
          </section>
        </div>,
        document.body,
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
              {showBundledNotice && (
                <div className="flex items-start justify-between gap-3 rounded-lg border border-primary/30 bg-primary/10 p-3">
                  <p className="text-small">
                    HTR Client includes {BUNDLED_PERFORMANCE_MODS.length} performance mods, built in.
                    <span className="block text-caption text-text-muted">See what's included below.</span>
                  </p>
                  <button
                    type="button"
                    className="btn-ghost shrink-0"
                    onClick={() => {
                      localStorage.setItem('htr.bundled-mods-banner-dismissed', '1');
                      setShowBundledNotice(false);
                    }}
                  >
                    Dismiss
                  </button>
                </div>
              )}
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

              <section className="space-y-3 rounded-lg border border-border p-4" aria-labelledby="profile-bundled-mods-heading">
                <div>
                  <h3 id="profile-bundled-mods-heading" className="font-medium">
                    Included with HTR Client ({BUNDLED_PERFORMANCE_MODS.length} performance mods)
                  </h3>
                  <p className="mt-1 text-caption text-text-muted">
                    These mods are inside HTR Client, update with it, and need no separate installation.
                  </p>
                </div>
                <div className="grid gap-2 sm:grid-cols-2">
                  {BUNDLED_PERFORMANCE_MODS.map((mod) => (
                    <div key={mod.key} className="flex items-center justify-between gap-3 rounded-md bg-surface-elevated p-2 text-small">
                      <span className="font-medium">{mod.name}</span>
                      <span className="badge-primary shrink-0">Bundled</span>
                    </div>
                  ))}
                </div>
              </section>

              <section className="space-y-3 rounded-lg border border-border p-4" aria-labelledby="profile-extra-mods-heading">
                <div className="flex items-start justify-between gap-4">
                  <div>
                    <h3 id="profile-extra-mods-heading" className="font-medium">Extra mods</h3>
                    <p className="mt-1 text-caption text-text-muted">
                      Optional standalone performance mods. Bundled HTR Client optimizations do not need toggles or presets.
                    </p>
                  </div>
                  <label className="flex shrink-0 items-center gap-2 text-caption">
                    <input
                      type="checkbox"
                      checked={formData.performancePack.enabled}
                      onChange={(event) => setFormData({
                        ...formData,
                        performancePack: { ...formData.performancePack, enabled: event.target.checked },
                      })}
                    />
                    Enable extras
                  </label>
                </div>
                <div className="grid gap-2 sm:grid-cols-2">
                  {EXTRA_PERFORMANCE_MODS.map((mod) => (
                    <label key={mod.key} className="flex items-start gap-2 rounded-md bg-surface-elevated p-2 text-small">
                      <input
                        type="checkbox"
                        disabled={!formData.performancePack.enabled}
                        checked={formData.performancePack.mods[mod.key]}
                        onChange={(event) => setFormData({
                          ...formData,
                          performancePack: {
                            ...formData.performancePack,
                            mods: { ...formData.performancePack.mods, [mod.key]: event.target.checked },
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