import { invoke, isTauri } from '@tauri-apps/api/core';

// [FIXED] Fail clearly when native IPC is requested from a regular browser tab.
export function invokeNative<T>(command: string, args?: Record<string, unknown>): Promise<T> {
  if (import.meta.env.DEV && __HTR_DEV_VISUAL_CHECK__ && !isTauri()) {
    return import('./browserVisualMocks').then(({ visualMockInvoke }) =>
      visualMockInvoke<T>(command, args),
    );
  }
  if (!isTauri()) {
    return Promise.reject(new Error('This action requires the .gg/htrdx desktop app. Start it with "npm run tauri:dev".'));
  }
  return invoke<T>(command, args);
}

export function requireTauriRuntime(): void {
  if (!isTauri()) {
    throw new Error('This action requires the .gg/htrdx desktop app. Start it with "npm run tauri:dev".');
  }
}
