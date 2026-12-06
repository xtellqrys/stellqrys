import bundledModsConfig from '../../gradle/bundled-mods.json';

export interface BundledModSummary {
  key: string;
  name: string;
  category: string;
  license: string;
}

export const BUNDLED_PERFORMANCE_MODS: BundledModSummary[] =
  bundledModsConfig.mods.map((mod) => ({
    key: mod.key,
    name: mod.name,
    category: 'Performance',
    license: mod.license,
  }));

