import type { GameProfile, PerformancePackModKey } from '../types';

export const PERFORMANCE_PACK_MODS: Array<{
  key: PerformancePackModKey;
  name: string;
  description: string;
}> = [
  { key: 'sodium', name: 'Sodium', description: 'Rendering performance and frame pacing' },
  { key: 'iris', name: 'Iris', description: 'Shader support alongside Sodium' },
  { key: 'entity-culling', name: 'Entity Culling', description: 'Skips hidden entity rendering' },
  { key: 'ferrite-core', name: 'FerriteCore', description: 'Reduces Minecraft memory use' },
  { key: 'lithium', name: 'Lithium', description: 'Optimizes game systems and ticking' },
  { key: 'immediately-fast', name: 'ImmediatelyFast', description: 'Optimizes immediate-mode rendering' },
  { key: 'cloth-config', name: 'Cloth Config API', description: 'Configuration support required by some mods' },
];

export interface ProfilePerformancePack {
  enabled: boolean;
  mods: Record<PerformancePackModKey, boolean>;
}

export function getPerformancePackSettings(profile?: Pick<GameProfile, 'performancePack'> | null): ProfilePerformancePack {
  const stored = profile?.performancePack;
  return {
    enabled: stored?.enabled ?? true,
    mods: Object.fromEntries(
      PERFORMANCE_PACK_MODS.map(({ key }) => [key, stored?.mods?.[key] ?? true]),
    ) as Record<PerformancePackModKey, boolean>,
  };
}

export function performancePackSelections(settings: ProfilePerformancePack) {
  return PERFORMANCE_PACK_MODS.map(({ key }) => ({
    key,
    enabled: settings.enabled && settings.mods[key],
  }));
}
