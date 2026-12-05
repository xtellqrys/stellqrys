export type StartupTask = 'settings' | 'accounts' | 'instances' | 'updates';
export type StartupTaskStatus = 'pending' | 'ready' | 'failed';

export interface StartupReadiness {
  tasks: Record<StartupTask, StartupTaskStatus>;
  errors: Partial<Record<StartupTask, string>>;
}

const initialReadiness: StartupReadiness = {
  tasks: {
    settings: 'pending',
    accounts: 'pending',
    instances: 'pending',
    updates: 'pending',
  },
  errors: {},
};

let readiness = initialReadiness;
const listeners = new Set<() => void>();

export function getStartupReadiness(): StartupReadiness {
  return readiness;
}

export function subscribeStartupReadiness(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function markStartupTask(
  task: StartupTask,
  status: Exclude<StartupTaskStatus, 'pending'>,
  error?: string,
): void {
  const errors = { ...readiness.errors };
  if (status === 'failed' && error) errors[task] = error;
  else delete errors[task];

  readiness = {
    tasks: { ...readiness.tasks, [task]: status },
    errors,
  };
  listeners.forEach((listener) => listener());
}
