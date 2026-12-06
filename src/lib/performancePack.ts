import type { GameProfile, PerformancePackModKey } from '../types';

export const EXTRA_PERFORMANCE_MODS: Array<{
  key: PerformancePackModKey;
  name: string;
  description: string;
  conflicts: PerformancePackModKey[];
}> = [
  { key: 'sodium', name: 'Sodium', description: 'Rendering engine and frame pacing', conflicts: [] },
  { key: 'iris', name: 'Iris', description: 'Shader support for compatible rendering setups', conflicts: [] },
  { key: 'entity-culling', name: 'Entity Culling', description: 'Skips rendering hidden entities', conflicts: [] },
  { key: 'sodium-extra', name: 'Sodium Extra', description: 'Adds extra Sodium rendering and display options', conflicts: [] },
  { key: 'reeses-sodium-options', name: "Reese's Sodium Options", description: 'Alternative Sodium options menu', conflicts: [] },
  { key: 'more-culling', name: 'More Culling', description: 'Improves culling for blocks and entities', conflicts: [] },
  { key: 'ebe-reloaded', name: 'Enhanced Block Entities Reloaded', description: 'Unofficial 1.21.11 block entity optimization', conflicts: [] },
  { key: 'particle-core', name: 'Particle Core', description: 'Culls and optimizes particle rendering and spawning', conflicts: [] },
  { key: 'dynamic-fps', name: 'Dynamic FPS', description: 'Reduces resource use while idle or unfocused', conflicts: [] },
];

export interface ProfileExtraPerformanceMods {
  enabled: boolean;
  mods: Record<PerformancePackModKey, boolean>;
}

export function getExtraPerformanceModSettings(
  profile?: Pick<GameProfile, 'performancePack'> | null,
): ProfileExtraPerformanceMods {
  const stored = profile?.performancePack;
  return {
    enabled: stored?.enabled ?? false,
    mods: Object.fromEntries(
      EXTRA_PERFORMANCE_MODS.map(({ key }) => [key, stored?.mods?.[key] ?? false]),
    ) as Record<PerformancePackModKey, boolean>,
  };
}
