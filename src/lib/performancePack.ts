import type { GameProfile, PerformancePackModKey, PerformancePackPreset } from '../types';

export const PERFORMANCE_PACK_MODS: Array<{
  key: PerformancePackModKey;
  name: string;
  description: string;
  category: 'Rendering' | 'World and chunks' | 'Memory and loading' | 'Network';
  conflicts: PerformancePackModKey[];
  gpu?: 'nvidia';
  requiredDependency?: boolean;
  risky?: boolean;
}> = [
  { key: 'sodium', name: 'Sodium', description: 'Rendering engine and frame pacing', category: 'Rendering', conflicts: [] },
  { key: 'iris', name: 'Iris', description: 'Shader support alongside Sodium', category: 'Rendering', conflicts: [] },
  { key: 'entity-culling', name: 'Entity Culling', description: 'Skips rendering of hidden entities', category: 'Rendering', conflicts: [] },
  { key: 'ferrite-core', name: 'FerriteCore', description: 'Reduces Minecraft memory use', category: 'Memory and loading', conflicts: [] },
  { key: 'lithium', name: 'Lithium', description: 'Optimizes game systems and ticking', category: 'World and chunks', conflicts: [] },
  { key: 'immediately-fast', name: 'ImmediatelyFast', description: 'Optimizes immediate-mode rendering', category: 'Rendering', conflicts: [] },
  { key: 'cloth-config', name: 'Cloth Config API', description: 'Configuration support used by some mods', category: 'Memory and loading', conflicts: [], requiredDependency: true },
  { key: 'sodium-extra', name: 'Sodium Extra', description: 'Adds extra Sodium rendering and display options', category: 'Rendering', conflicts: [] },
  { key: 'reeses-sodium-options', name: "Reese's Sodium Options", description: 'Alternative Sodium options menu', category: 'Rendering', conflicts: [] },
  { key: 'more-culling', name: 'More Culling', description: 'Improves culling for blocks and entities', category: 'Rendering', conflicts: [] },
  { key: 'ebe-reloaded', name: 'Enhanced Block Entities Reloaded', description: 'Unofficial 1.21.11 port that reduces block-entity rendering cost', category: 'Rendering', conflicts: [], risky: true },
  { key: 'particle-core', name: 'Particle Core', description: 'Culls and optimizes particle rendering and spawning', category: 'Rendering', conflicts: [] },
  { key: 'dynamic-fps', name: 'Dynamic FPS', description: 'Reduces resource use while Minecraft is idle or unfocused', category: 'Rendering', conflicts: [] },
  { key: 'exordium', name: 'Exordium', description: 'Caches GUI rendering at a lower frame rate', category: 'Rendering', conflicts: ['sodium'], risky: true },
  { key: 'badoptimizations', name: 'BadOptimizations', description: 'Optimizes non-rendering Minecraft behavior', category: 'Memory and loading', conflicts: [], risky: true },
  { key: 'language-reload', name: 'Language Reload', description: 'Reduces language switching and load time', category: 'Memory and loading', conflicts: [] },
  { key: 'fastquit', name: 'FastQuit', description: 'Returns to the title screen while worlds save in the background', category: 'Memory and loading', conflicts: [], risky: true },
  { key: 'fast-ip-ping', name: 'Fast IP Ping', description: 'Skips reversed DNS lookup for literal IP server addresses', category: 'Network', conflicts: [] },
  { key: 'krypton', name: 'Krypton', description: 'Optimizes the Minecraft networking stack', category: 'Network', conflicts: [], risky: true },
  { key: 'cull-leaves', name: 'Cull Leaves', description: 'Adds culling to leaf blocks', category: 'Rendering', conflicts: [], risky: true },
];

export interface ProfilePerformancePack {
  enabled: boolean;
  mods: Record<PerformancePackModKey, boolean>;
  preset: PerformancePackPreset | 'custom';
  promptDismissed?: boolean;
  needsPrompt?: boolean;
}

export const ORIGINAL_PERFORMANCE_PACK_MODS: PerformancePackModKey[] = [
  'sodium', 'iris', 'entity-culling', 'ferrite-core', 'lithium', 'immediately-fast', 'cloth-config',
];

export function setPerformancePackPreset(
  preset: PerformancePackPreset,
): Record<PerformancePackModKey, boolean> {
  const recommended: PerformancePackModKey[] = [
    ...ORIGINAL_PERFORMANCE_PACK_MODS,
    'sodium-extra',
    'reeses-sodium-options',
    'more-culling',
    'particle-core',
    'dynamic-fps',
    'language-reload',
    'fastquit',
    'fast-ip-ping',
  ];
  const maxFps: PerformancePackModKey[] = [
    ...recommended,
    'badoptimizations',
    'krypton',
    'cull-leaves',
  ];
  const lowRam: PerformancePackModKey[] = [
    'sodium',
    'ferrite-core',
    'lithium',
    'entity-culling',
    'immediately-fast',
    'cloth-config',
    'language-reload',
    'dynamic-fps',
  ];
  const minimal = ORIGINAL_PERFORMANCE_PACK_MODS;
  const selected = preset === 'max-fps'
    ? maxFps
    : preset === 'low-ram'
      ? lowRam
      : preset === 'recommended'
        ? recommended
        : minimal;
  return Object.fromEntries(
    PERFORMANCE_PACK_MODS.map(({ key }) => [key, selected.includes(key)]),
  ) as Record<PerformancePackModKey, boolean>;
}

export function getPerformancePackConflicts(
  mods: Record<PerformancePackModKey, boolean>,
): Array<{ key: PerformancePackModKey; conflictsWith: PerformancePackModKey[] }> {
  return PERFORMANCE_PACK_MODS.flatMap((mod) => {
    if (!mods[mod.key]) return [];
    const conflictsWith = mod.conflicts.filter((other) => mods[other]);
    return conflictsWith.length > 0 ? [{ key: mod.key, conflictsWith }] : [];
  });
}

export function getPerformancePackSettings(profile?: Pick<GameProfile, 'performancePack'> | null): ProfilePerformancePack {
  const stored = profile?.performancePack;
  if (!stored) {
    return {
      enabled: true,
      preset: 'recommended',
      mods: setPerformancePackPreset('recommended'),
    };
  }
  const preset = stored.preset || 'custom';
  return {
    enabled: stored.enabled ?? true,
    preset,
    promptDismissed: stored.promptDismissed,
    needsPrompt: !stored.preset && !stored.promptDismissed,
    mods: Object.fromEntries(
      PERFORMANCE_PACK_MODS.map(({ key }) => [
        key,
        stored.mods?.[key] ?? (ORIGINAL_PERFORMANCE_PACK_MODS.includes(key)),
      ]),
    ) as Record<PerformancePackModKey, boolean>,
  };
}

export function performancePackSelections(settings: ProfilePerformancePack) {
  return PERFORMANCE_PACK_MODS.map(({ key }) => ({
    key,
    enabled: settings.enabled && settings.mods[key],
  }));
}
