import { useEffect, useMemo, useState, type CSSProperties } from 'react';
import type { Account } from '../types';
import { createDefaultSkin } from '../lib/defaultMinecraftSkin';
import {
  getMinecraftSkinHead,
  MINECRAFT_SKIN_HEAD_REFRESH_EVENT,
  normalizeMinecraftUuid,
} from '../lib/minecraftSkin';

interface MinecraftSkinHeadProps {
  account?: Account;
  size?: number;
  className?: string;
}

interface SkinHeadRefreshDetail {
  uuid: string;
  head: string;
}

export function MinecraftSkinHead({ account, size = 32, className = '' }: MinecraftSkinHeadProps) {
  const uuid = normalizeMinecraftUuid(account?.uuid);
  const fallbackSkin = useMemo(
    () => createDefaultSkin(account?.skinVariant ?? account?.profile?.skins[0]?.variant ?? 'classic'),
    [account?.skinVariant, account?.profile?.skins],
  );
  const [skinTexture, setSkinTexture] = useState<string>();

  useEffect(() => {
    let cancelled = false;
    setSkinTexture(undefined);
    if (!uuid || account?.type === 'offline') return;

    void getMinecraftSkinHead(uuid, account?.profile?.skins[0]?.url)
      .then((head) => {
        if (!cancelled) setSkinTexture(head);
      })
      .catch((error: unknown) => {
        console.warn('Could not load a Minecraft account head; using the default head.', error);
      });

    return () => {
      cancelled = true;
    };
  }, [account?.profile?.skins, account?.type, uuid]);

  useEffect(() => {
    if (!uuid) return;
    const handleRefresh = (event: Event) => {
      const detail = (event as CustomEvent<SkinHeadRefreshDetail>).detail;
      if (detail?.uuid === uuid) setSkinTexture(detail.head);
    };
    window.addEventListener(MINECRAFT_SKIN_HEAD_REFRESH_EVENT, handleRefresh);
    return () => window.removeEventListener(MINECRAFT_SKIN_HEAD_REFRESH_EVENT, handleRefresh);
  }, [uuid]);

  const displayTexture = skinTexture ?? fallbackSkin;
  const baseLayerStyle: CSSProperties = {
    backgroundImage: `url("${displayTexture}")`,
    backgroundPosition: `-${size}px -${size}px`,
    backgroundRepeat: 'no-repeat',
    backgroundSize: `${size * 8}px ${size * 8}px`,
    imageRendering: 'pixelated',
  };
  const overlayLayerStyle: CSSProperties = {
    ...baseLayerStyle,
    backgroundPosition: `-${size * 5}px -${size}px`,
  };

  return (
    <span
      className={`relative inline-block shrink-0 overflow-hidden rounded-md bg-surface-elevated ${className}`}
      style={{ width: size, height: size }}
      role="img"
      aria-label={account ? `${account.username}'s Minecraft skin head` : 'Default Minecraft skin head'}
    >
      <span className="absolute inset-0" style={baseLayerStyle} aria-hidden="true" />
      <span className="absolute inset-0" style={overlayLayerStyle} aria-hidden="true" />
    </span>
  );
}
