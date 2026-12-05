export type ThemeId = 'midnight' | 'aurora' | 'sunset' | 'mono' | 'light';

export const DESIGN_TOKENS = {
  spacing: { xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32, xxxl: 48 },
  typography: {
    sizes: { caption: 12, small: 11, body: 14, title: 16, heading: 20, pageTitle: 28, display: 40 },
    lineHeights: { caption: 16, small: 16, body: 21, title: 24, heading: 28, pageTitle: 34, display: 48 },
  },
  radii: { xs: 6, sm: 8, md: 12, lg: 16, xl: 24, panel: 16, pill: 999 },
  glass: {
    surfaceOpacity: 72,
    strongSurfaceOpacity: 88,
    subtleSurfaceOpacity: 56,
    blurRadius: 18,
    borderOpacity: 8,
    highlightOpacity: 10,
    shadowOpacity: 58,
    shadowBlur: 38,
  },
  motion: { fast: 120, normal: 200, slow: 300 },
} as const;

export type HtrDesignTokens = {
  spacing: typeof DESIGN_TOKENS.spacing;
  typography: typeof DESIGN_TOKENS.typography;
  radii: typeof DESIGN_TOKENS.radii;
  glass: {
    surfaceOpacity: number;
    strongSurfaceOpacity: number;
    subtleSurfaceOpacity: number;
    blurRadius: number;
    borderOpacity: number;
    highlightOpacity: number;
    shadowOpacity: number;
    shadowBlur: number;
  };
  motion: typeof DESIGN_TOKENS.motion;
};

export interface HtrThemeConfig {
  theme: ThemeId;
  primaryColor: string;
  accentColor: string;
  backgroundColor: string;
  successColor: string;
  dangerColor: string;
  gradientStart: string;
  gradientMiddle: string;
  gradientEnd: string;
  gradientAngle: number;
  cornerRadius: number;
  fontFamily: 'tansclient:inter';
  blurEnabled: boolean;
  reduceMotion: boolean;
  designTokens: HtrDesignTokens;
}

export interface ThemeBackground {
  type: 'theme' | 'image' | 'black' | 'custom';
  value: string;
  startColor?: string;
  middleColor?: string;
  endColor?: string;
  angle?: number;
}

export const themeOptions: Array<{
  id: ThemeId;
  label: string;
  preview: string;
  primaryColor: string;
  accentColor: string;
  backgroundColor: string;
  successColor: string;
  dangerColor: string;
  gradientStart: string;
  gradientEnd: string;
}> = [
  {
    id: 'midnight',
    label: 'Midnight',
    primaryColor: '#7C3AED',
    accentColor: '#C084FC',
    backgroundColor: '#0B0814',
    successColor: '#66D49B',
    dangerColor: '#FF7A7A',
    gradientStart: '#0B0814',
    gradientEnd: '#120A1F',
    preview: 'linear-gradient(135deg, #0b0814, #120a1f)',
  },
  {
    id: 'aurora',
    label: 'Aurora',
    primaryColor: '#76D8BA',
    accentColor: '#92E7CE',
    backgroundColor: '#10191A',
    successColor: '#66D49B',
    dangerColor: '#FF7A7A',
    gradientStart: '#10191A',
    gradientEnd: '#202F30',
    preview: 'linear-gradient(135deg, #10191a, #202f30)',
  },
  {
    id: 'sunset',
    label: 'Sunset',
    primaryColor: '#F0A678',
    accentColor: '#F6C37C',
    backgroundColor: '#1B1418',
    successColor: '#66D49B',
    dangerColor: '#FF7A7A',
    gradientStart: '#1B1418',
    gradientEnd: '#30232A',
    preview: 'linear-gradient(135deg, #1b1418, #30232a)',
  },
  {
    id: 'mono',
    label: 'Mono',
    primaryColor: '#D0D4DD',
    accentColor: '#BFC5D0',
    backgroundColor: '#111214',
    successColor: '#66D49B',
    dangerColor: '#FF7A7A',
    gradientStart: '#111214',
    gradientEnd: '#26292E',
    preview: 'linear-gradient(135deg, #111214, #26292e)',
  },
  {
    id: 'light',
    label: 'Light',
    primaryColor: '#6248C5',
    accentColor: '#674BD1',
    backgroundColor: '#F5F6FA',
    successColor: '#167347',
    dangerColor: '#B42332',
    gradientStart: '#F5F6FA',
    gradientEnd: '#EDF0F6',
    preview: 'linear-gradient(135deg, #f5f6fa, #edf0f6)',
  },
];

const isHexColor = (value: string | undefined): value is string =>
  typeof value === 'string' && /^#[0-9a-fA-F]{6}$/.test(value);

export function createHtrThemeConfig(
  themeId: ThemeId,
  background: ThemeBackground,
  glassIntensity: 'low' | 'medium' | 'high' = 'medium',
  solidMode = false,
  reduceMotion = false,
): HtrThemeConfig {
  const selectedTheme = themeOptions.find((theme) => theme.id === themeId) ?? themeOptions[0];
  let gradientStart = selectedTheme.gradientStart;
  let gradientMiddle = selectedTheme.primaryColor;
  let gradientEnd = selectedTheme.gradientEnd;
  let gradientAngle = 135;

  if (background.type === 'black') {
    gradientStart = '#000000';
    gradientMiddle = '#101010';
    gradientEnd = '#202020';
  } else if (background.type === 'custom') {
    gradientStart = isHexColor(background.startColor) ? background.startColor : gradientStart;
    gradientMiddle = isHexColor(background.middleColor) ? background.middleColor : gradientMiddle;
    gradientEnd = isHexColor(background.endColor) ? background.endColor : gradientEnd;
    gradientAngle = typeof background.angle === 'number' && Number.isFinite(background.angle)
      ? Math.min(360, Math.max(0, background.angle))
      : gradientAngle;
  }

  const glassTokens = glassIntensity === 'low'
    ? { surfaceOpacity: 72, strongSurfaceOpacity: 88, subtleSurfaceOpacity: 52, blurRadius: 12 }
    : glassIntensity === 'high'
      ? { surfaceOpacity: 92, strongSurfaceOpacity: 97, subtleSurfaceOpacity: 78, blurRadius: 24 }
      : {
          surfaceOpacity: DESIGN_TOKENS.glass.surfaceOpacity,
          strongSurfaceOpacity: DESIGN_TOKENS.glass.strongSurfaceOpacity,
          subtleSurfaceOpacity: DESIGN_TOKENS.glass.subtleSurfaceOpacity,
          blurRadius: DESIGN_TOKENS.glass.blurRadius,
        };
  const designTokens: HtrDesignTokens = {
    ...DESIGN_TOKENS,
    glass: {
      ...DESIGN_TOKENS.glass,
      ...glassTokens,
      ...(solidMode ? {
        surfaceOpacity: 100,
        strongSurfaceOpacity: 100,
        subtleSurfaceOpacity: 100,
        blurRadius: 0,
      } : {}),
    },
  };

  return {
    theme: selectedTheme.id,
    primaryColor: selectedTheme.primaryColor,
    accentColor: selectedTheme.accentColor,
    backgroundColor: selectedTheme.backgroundColor,
    successColor: selectedTheme.successColor,
    dangerColor: selectedTheme.dangerColor,
    gradientStart,
    gradientMiddle,
    gradientEnd,
    gradientAngle,
    cornerRadius: DESIGN_TOKENS.radii.lg,
    fontFamily: 'tansclient:inter',
    blurEnabled: !solidMode,
    reduceMotion,
    designTokens,
  };
}

export function normalizeTheme(value: unknown): ThemeId | null {
  if (typeof value !== 'string') return null;
  const currentTheme = themeOptions.find((theme) => theme.id === value);
  if (currentTheme) return currentTheme.id;
  if (value === 'default') return 'midnight';
  if (value === 'neon') return 'aurora';
  if (value === 'cosmic') return 'sunset';
  return null;
}
