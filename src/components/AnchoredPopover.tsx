import { createPortal } from 'react-dom';
import { useLayoutEffect, useRef, useState } from 'react';

type AnchoredPopoverProps = {
  id: string;
  open: boolean;
  anchor: HTMLElement | null;
  onClose: () => void;
  children: React.ReactNode;
  width?: number;
  align?: 'left' | 'right' | 'center';
  label: string;
  className?: string;
};

type Position = {
  left: number;
  top: number;
  width: number;
  maxHeight: number;
  visible: boolean;
};

const VIEWPORT_GAP = 12;
const ANCHOR_GAP = 8;

export function AnchoredPopover({
  id,
  open,
  anchor,
  onClose,
  children,
  width,
  align = 'left',
  label,
  className = '',
}: AnchoredPopoverProps) {
  const panelRef = useRef<HTMLDivElement>(null);
  const [position, setPosition] = useState<Position>({
    left: 0,
    top: 0,
    width: 0,
    maxHeight: 0,
    visible: false,
  });

  useLayoutEffect(() => {
    if (!open || !anchor) return;

    const updatePosition = () => {
      const rect = anchor.getBoundingClientRect();
      const panelHeight = panelRef.current?.getBoundingClientRect().height ?? 360;
      const maxWidth = Math.max(1, window.innerWidth - VIEWPORT_GAP * 2);
      const panelWidth = Math.min(maxWidth, Math.max(rect.width, width ?? rect.width));
      const left = align === 'right'
        ? rect.right - panelWidth
        : align === 'center'
          ? rect.left + (rect.width - panelWidth) / 2
          : rect.left;
      const boundedLeft = Math.min(
        Math.max(VIEWPORT_GAP, left),
        Math.max(VIEWPORT_GAP, window.innerWidth - panelWidth - VIEWPORT_GAP),
      );
      const below = Math.max(0, window.innerHeight - rect.bottom - ANCHOR_GAP - VIEWPORT_GAP);
      const above = Math.max(0, rect.top - ANCHOR_GAP - VIEWPORT_GAP);
      const flipAbove = panelHeight > below && above > below;
      const availableHeight = flipAbove ? above : below;
      const maxHeight = Math.max(96, Math.min(window.innerHeight - VIEWPORT_GAP * 2, availableHeight));
      const visibleHeight = Math.min(panelHeight, maxHeight);
      const top = flipAbove
        ? Math.max(VIEWPORT_GAP, rect.top - ANCHOR_GAP - visibleHeight)
        : Math.min(rect.bottom + ANCHOR_GAP, window.innerHeight - visibleHeight - VIEWPORT_GAP);

      setPosition({ left: boundedLeft, top, width: panelWidth, maxHeight, visible: true });
    };

    updatePosition();
    const observer = new ResizeObserver(updatePosition);
    observer.observe(anchor);
    if (panelRef.current) observer.observe(panelRef.current);
    window.addEventListener('resize', updatePosition);
    window.addEventListener('scroll', updatePosition, true);
    window.visualViewport?.addEventListener('resize', updatePosition);

    return () => {
      observer.disconnect();
      window.removeEventListener('resize', updatePosition);
      window.removeEventListener('scroll', updatePosition, true);
      window.visualViewport?.removeEventListener('resize', updatePosition);
    };
  }, [align, anchor, open, width]);

  useLayoutEffect(() => {
    if (!open || !anchor) return;
    const handlePointerDown = (event: PointerEvent) => {
      const target = event.target;
      if (!(target instanceof Node)
        || (!panelRef.current?.contains(target) && !anchor.contains(target))) {
        onClose();
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onClose();
        anchor.focus();
        return;
      }
      if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
        const items = panelRef.current?.querySelectorAll<HTMLElement>('[data-popover-item="true"]');
        if (!items?.length || event.target instanceof HTMLInputElement || event.target instanceof HTMLSelectElement) return;
        event.preventDefault();
        const current = Array.from(items).indexOf(document.activeElement as HTMLElement);
        const direction = event.key === 'ArrowDown' ? 1 : -1;
        items[(current + direction + items.length) % items.length].focus();
        return;
      }
      if (event.key !== 'Tab') return;
      const focusable = panelRef.current?.querySelectorAll<HTMLElement>(
        'a[href], button:not(:disabled), input:not(:disabled), select:not(:disabled), [tabindex]:not([tabindex="-1"])',
      );
      if (!focusable?.length) {
        event.preventDefault();
        panelRef.current?.focus();
        return;
      }
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };
    document.addEventListener('pointerdown', handlePointerDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('pointerdown', handlePointerDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [anchor, onClose, open]);

  useLayoutEffect(() => {
    if (!open) return;
    const firstItem = panelRef.current?.querySelector<HTMLElement>(
      '[data-popover-item="true"], button:not(:disabled), input:not(:disabled), select:not(:disabled)',
    );
    firstItem?.focus();
  }, [open]);

  if (!open || !anchor || typeof document === 'undefined') return null;

  return createPortal(
    <div
      ref={panelRef}
      id={id}
      role="dialog"
      aria-label={label}
      tabIndex={-1}
      className={`glass-dropdown anchored-popover ${className}`}
      style={{
        left: position.left,
        top: position.top,
        width: position.width || undefined,
        maxHeight: position.maxHeight || undefined,
        visibility: position.visible ? 'visible' : 'hidden',
      }}
    >
      {children}
    </div>,
    document.body,
  );
}
