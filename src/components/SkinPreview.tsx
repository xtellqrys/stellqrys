import { useEffect, useState, type CSSProperties } from 'react';
import { UserRound } from 'lucide-react';
import type { Account } from '../types';
import { getMinecraftTextureUrl } from '../lib/minecraftSkin';
import { createDefaultSkin } from '../lib/defaultMinecraftSkin';

const PIXEL_SCALE = 8;

interface SkinPreviewProps {
  playerName: string | null;
  accountType?: Account['type'];
  skinUrl?: string;
  variant?: 'classic' | 'slim';
  defaultVariant?: 'classic' | 'slim';
  isLoadingSkin?: boolean;
  onAddAccount: () => void;
}

interface SkinPieceProps {
  skinUrl: string;
  textureHeight: number;
  width: number;
  height: number;
  base: [number, number];
  overlay?: [number, number];
}

function SkinPiece({ skinUrl, textureHeight, width, height, base, overlay }: SkinPieceProps) {
  const layerStyle = (x: number, y: number): CSSProperties => ({
    backgroundImage: `url("${skinUrl}")`,
    backgroundPosition: `-${x * PIXEL_SCALE}px -${y * PIXEL_SCALE}px`,
    backgroundRepeat: 'no-repeat',
    backgroundSize: `${64 * PIXEL_SCALE}px ${textureHeight * PIXEL_SCALE}px`,
    imageRendering: 'pixelated',
  });

  return (
    <div
      aria-hidden="true"
      className="relative shrink-0"
      style={{ width: width * PIXEL_SCALE, height: height * PIXEL_SCALE }}
    >
      <div className="absolute inset-0" style={layerStyle(base[0], base[1])} />
      {overlay && textureHeight >= 64 && (
        <div className="absolute inset-0" style={layerStyle(overlay[0], overlay[1])} />
      )}
    </div>
  );
}

function SkinFigure({
  skinUrl,
  variant,
  textureHeight,
  side,
}: {
  skinUrl: string;
  variant: 'classic' | 'slim';
  textureHeight: number;
  side: 'front' | 'back';
}) {
  const armWidth = variant === 'slim' ? 3 : 4;
  const isBack = side === 'back';

  return (
    <div className="flex flex-col items-center" aria-hidden="true">
      <SkinPiece
        skinUrl={skinUrl}
        textureHeight={textureHeight}
        width={8}
        height={8}
        base={isBack ? [24, 8] : [8, 8]}
        overlay={isBack ? [56, 8] : [40, 8]}
      />
      <div className="flex items-start">
        <SkinPiece
          skinUrl={skinUrl}
          textureHeight={textureHeight}
          width={armWidth}
          height={12}
          base={isBack ? [52, 20] : [44, 20]}
          overlay={isBack ? [52, 36] : [44, 36]}
        />
        <SkinPiece
          skinUrl={skinUrl}
          textureHeight={textureHeight}
          width={8}
          height={12}
          base={isBack ? [32, 20] : [20, 20]}
          overlay={isBack ? [32, 36] : [20, 36]}
        />
        <SkinPiece
          skinUrl={skinUrl}
          textureHeight={textureHeight}
          width={armWidth}
          height={12}
          base={isBack ? [44, 52] : [36, 52]}
          overlay={isBack ? [60, 52] : [52, 52]}
        />
      </div>
      <div className="flex">
        <SkinPiece
          skinUrl={skinUrl}
          textureHeight={textureHeight}
          width={4}
          height={12}
          base={isBack ? [12, 20] : [4, 20]}
          overlay={isBack ? [12, 36] : [4, 36]}
        />
        <SkinPiece
          skinUrl={skinUrl}
          textureHeight={textureHeight}
          width={4}
          height={12}
          base={isBack ? [28, 52] : [20, 52]}
          overlay={isBack ? [12, 52] : [4, 52]}
        />
      </div>
      <span className="mt-2 text-caption capitalize text-text-subtle">{side}</span>
    </div>
  );
}

function SkinAvatar({ skinUrl, variant }: { skinUrl: string; variant: 'classic' | 'slim' }) {
  const [textureHeight, setTextureHeight] = useState(64);

  return (
    <>
      <img
        src={skinUrl}
        alt=""
        aria-hidden="true"
        className="hidden"
        onLoad={(event) => {
          setTextureHeight(event.currentTarget.naturalHeight === 32 ? 32 : 64);
        }}
      />
      <div className="flex items-start gap-5" role="img" aria-label={`${variant} Minecraft skin, front and back`}>
        <SkinFigure skinUrl={skinUrl} variant={variant} textureHeight={textureHeight} side="front" />
        <SkinFigure skinUrl={skinUrl} variant={variant} textureHeight={textureHeight} side="back" />
      </div>
    </>
  );
}

export function SkinPreview({
  playerName,
  accountType,
  skinUrl,
  variant = 'classic',
  defaultVariant = 'classic',
  isLoadingSkin = false,
  onAddAccount,
}: SkinPreviewProps) {
  const secureSkinUrl = getMinecraftTextureUrl(skinUrl);
  const [loadedSkinUrl, setLoadedSkinUrl] = useState<string>();
  const [failedSkinUrl, setFailedSkinUrl] = useState<string>();
  const [fallbackSkinUrl, setFallbackSkinUrl] = useState('');

  useEffect(() => {
    setLoadedSkinUrl(undefined);
    setFailedSkinUrl(undefined);
  }, [secureSkinUrl]);

  useEffect(() => {
    setFallbackSkinUrl(createDefaultSkin(defaultVariant));
  }, [defaultVariant]);

  const skinLoaded = secureSkinUrl !== undefined && loadedSkinUrl === secureSkinUrl;
  const skinFailed = secureSkinUrl !== undefined && failedSkinUrl === secureSkinUrl;
  const showingDefault = !skinLoaded;
  const displayedSkinUrl = playerName
    ? skinLoaded && secureSkinUrl ? secureSkinUrl : fallbackSkinUrl
    : '';
  const displayedVariant = showingDefault ? defaultVariant : variant;

  return (
    <section className="skin-preview-panel rounded-lg border border-border bg-surface p-4">
      <div className="mb-3 flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <span className="sidebar-account-avatar">
            <UserRound className="h-5 w-5" aria-hidden="true" />
            {secureSkinUrl && (
              <span
                className="minecraft-skin-head absolute inset-0"
                style={{ backgroundImage: `url("${secureSkinUrl}")` }}
                aria-hidden="true"
              />
            )}
          </span>
          <span className="min-w-0">
          <h2 className="text-title font-semibold">Skin Preview</h2>
          <p className="mt-1 truncate text-caption text-text-muted" title={playerName || 'No account selected'}>
            {playerName || 'No account selected'}
          </p>
          <p className="truncate text-small text-text-subtle">
            {accountType === 'microsoft' ? 'Microsoft account' : accountType === 'offline' ? 'Offline account' : 'Account'}
          </p>
          </span>
        </div>
        {fallbackSkinUrl && <span className="badge shrink-0">{displayedVariant}</span>}
      </div>

      <div className="flex min-h-[190px] items-center justify-center overflow-hidden rounded-md border border-border bg-surface-elevated px-4 py-5">
        {displayedSkinUrl ? (
          <SkinAvatar skinUrl={displayedSkinUrl} variant={displayedVariant} />
        ) : (
          <div className="flex flex-col items-center gap-3 text-center" role="status">
            <UserRound className="h-8 w-8 text-text-muted" aria-hidden="true" />
            <p className="text-caption text-text-muted">Select or add an account to see a skin preview.</p>
          </div>
        )}
        {secureSkinUrl && (
          <img
            src={secureSkinUrl}
            alt=""
            aria-hidden="true"
            className="hidden"
            onLoad={() => setLoadedSkinUrl(secureSkinUrl)}
            onError={() => setFailedSkinUrl(secureSkinUrl)}
          />
        )}
      </div>

      <div className="mt-3 flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2 text-caption text-text-muted">
          <UserRound className="h-4 w-4 shrink-0 text-primary" />
          <span className="truncate">
            {showingDefault
              ? !playerName
                ? 'No account selected'
                : isLoadingSkin
                  ? 'Checking account · showing default skin'
                  : skinFailed
                    ? 'Skin unavailable · showing default skin'
                    : 'Showing default skin'
              : 'Current account skin'}
          </span>
        </div>
        {!playerName && (
          <button type="button" onClick={onAddAccount} className="btn-secondary shrink-0 px-3 py-1.5 text-caption">
            Add account
          </button>
        )}
      </div>
    </section>
  );
}
