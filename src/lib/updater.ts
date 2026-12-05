import { invoke, isTauri } from '@tauri-apps/api/core';

export interface LauncherUpdate {
  version: string;
  notes: string | null;
  url: string;
}

export const UPDATE_CHECK_INTERVAL_MS = 30 * 60 * 1000;

const DEV_PREVIEW_VERSION: LauncherUpdate = {
  version: '99.0.0',
  notes: 'Preview the themed launcher update banner without publishing a release.',
  url: 'https://github.com/xtellqrys/HTR-Launcher/releases/latest',
};

export async function checkForLauncherUpdate(): Promise<LauncherUpdate | null> {
  try {
    if (
      import.meta.env.DEV &&
      new URLSearchParams(window.location.search).get('htrUpdatePreview') === '1'
    ) {
      return DEV_PREVIEW_VERSION;
    }
    if (!isTauri()) return null;
    return await invoke<LauncherUpdate | null>('check_launcher_update');
  } catch {
    return null;
  }
}
