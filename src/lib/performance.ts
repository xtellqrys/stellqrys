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

export function parseJvmArguments(value: string): string[] {
  const arguments_: string[] = [];
  let current = '';
  let quote: '"' | "'" | null = null;
  let escaping = false;

  for (const character of value.trim()) {
    if (escaping) {
      current += character;
      escaping = false;
      continue;
    }
    if (character === '\\' && quote !== "'") {
      escaping = true;
      continue;
    }
    if (quote) {
      if (character === quote) quote = null;
      else current += character;
      continue;
    }
    if (character === '"' || character === "'") {
      quote = character;
      continue;
    }
    if (/\s/.test(character)) {
      if (current) arguments_.push(current);
      current = '';
      continue;
    }
    current += character;
  }

  if (escaping) current += '\\';
  if (quote) throw new Error(`Unclosed ${quote} quote in JVM arguments.`);
  if (current) arguments_.push(current);
  return arguments_;
}
