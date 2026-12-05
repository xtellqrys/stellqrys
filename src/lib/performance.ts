import type { AppSettings } from '../types';

type PerformanceProfile = AppSettings['game']['performanceProfile'];

const profileArguments: Record<PerformanceProfile, string[]> = {
  balanced: ['-XX:+UseG1GC', '-XX:MaxGCPauseMillis=50'],
  'max-fps': ['-XX:+UseG1GC', '-XX:MaxGCPauseMillis=30', '-XX:+ParallelRefProcEnabled'],
  'low-end': ['-XX:+UseG1GC', '-XX:MaxGCPauseMillis=100'],
};

export function getPerformanceJvmArgs(
  profile: PerformanceProfile,
  userArguments: string[],
): string[] {
  const hasGarbageCollector = userArguments.some((argument) => /^-XX:[+-]Use.+GC$/.test(argument));
  const hasPauseTarget = userArguments.some((argument) => argument.startsWith('-XX:MaxGCPauseMillis='));
  const hasParallelReferenceProcessing = userArguments.some(
    (argument) => /^-XX:[+-]ParallelRefProcEnabled$/.test(argument),
  );

  return profileArguments[profile].filter((argument) => {
    if (hasGarbageCollector && argument === '-XX:+UseG1GC') return false;
    if (hasPauseTarget && argument.startsWith('-XX:MaxGCPauseMillis=')) return false;
    if (hasParallelReferenceProcessing && argument === '-XX:+ParallelRefProcEnabled') return false;
    return true;
  });
}
