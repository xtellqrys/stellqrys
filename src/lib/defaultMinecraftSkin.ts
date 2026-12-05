const defaultSkinCache = new Map<'classic' | 'slim', string>();

export function createDefaultSkin(variant: 'classic' | 'slim'): string {
  const cached = defaultSkinCache.get(variant);
  if (cached) return cached;

  const canvas = document.createElement('canvas');
  canvas.width = 64;
  canvas.height = 64;
  const context = canvas.getContext('2d');
  if (!context) throw new Error('Could not create the default skin preview.');

  const fill = (x: number, y: number, width: number, height: number, color: string) => {
    context.fillStyle = color;
    context.fillRect(x, y, width, height);
  };
  const skin = variant === 'slim' ? '#e7b894' : '#d9a47f';
  const shirt = variant === 'slim' ? '#2e8a68' : '#287e65';
  const pants = '#344b91';
  fill(8, 8, 8, 8, skin);
  fill(8, 8, 8, 2, '#4b3022');
  fill(8, 10, 1, 3, '#4b3022');
  fill(15, 10, 1, 3, '#4b3022');
  fill(10, 12, 1, 1, '#ffffff');
  fill(13, 12, 1, 1, '#ffffff');
  fill(10, 12, 1, 1, '#395a76');
  fill(13, 12, 1, 1, '#395a76');
  fill(11, 14, 2, 1, '#865c48');
  fill(40, 8, 8, 8, '#4b3022');
  fill(20, 20, 8, 12, shirt);
  fill(20, 20, 8, 2, '#285a52');
  fill(20, 32, 8, 4, '#244c43');
  fill(44, 20, variant === 'slim' ? 3 : 4, 12, skin);
  fill(44, 20, variant === 'slim' ? 3 : 4, 2, '#4b3022');
  fill(36, 52, variant === 'slim' ? 3 : 4, 12, skin);
  fill(36, 52, variant === 'slim' ? 3 : 4, 2, '#4b3022');
  fill(4, 20, 4, 12, pants);
  fill(4, 20, 4, 2, '#273a71');
  fill(20, 52, 4, 12, pants);
  fill(20, 52, 4, 2, '#273a71');
  fill(24, 8, 8, 8, skin);
  fill(24, 8, 8, 2, '#4b3022');
  fill(56, 8, 8, 8, '#4b3022');
  fill(32, 20, 8, 12, shirt);
  fill(32, 20, 8, 2, '#285a52');
  fill(32, 32, 8, 4, '#244c43');
  fill(52, 20, variant === 'slim' ? 3 : 4, 12, skin);
  fill(52, 20, variant === 'slim' ? 3 : 4, 2, '#4b3022');
  fill(44, 52, variant === 'slim' ? 3 : 4, 12, skin);
  fill(44, 52, variant === 'slim' ? 3 : 4, 2, '#4b3022');
  fill(12, 20, 4, 12, pants);
  fill(12, 20, 4, 2, '#273a71');
  fill(28, 52, 4, 12, pants);
  fill(28, 52, 4, 2, '#273a71');

  const dataUrl = canvas.toDataURL('image/png');
  defaultSkinCache.set(variant, dataUrl);
  return dataUrl;
}
