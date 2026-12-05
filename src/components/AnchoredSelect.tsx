import { Check, ChevronDown } from 'lucide-react';
import { useRef } from 'react';
import type { ReactNode } from 'react';
import { AnchoredPopover } from './AnchoredPopover';
import { useAppStore } from '../stores/appStore';

export type SelectOption = {
  value: string;
  label: string;
  icon?: ReactNode;
  ariaLabel?: string;
};

type AnchoredSelectProps = {
  id: string;
  label: string;
  value: string;
  options: SelectOption[];
  onChange: (value: string) => void;
  className?: string;
  disabled?: boolean;
};

export function AnchoredSelect({
  id,
  label,
  value,
  options,
  onChange,
  className = '',
  disabled = false,
}: AnchoredSelectProps) {
  const triggerRef = useRef<HTMLButtonElement>(null);
  const { activePopoverId, setActivePopover } = useAppStore();
  const open = activePopoverId === id;
  const selected = options.find((option) => option.value === value);

  return (
    <>
      <button
        ref={triggerRef}
        type="button"
        className={`input flex items-center justify-between gap-3 text-left ${className}`}
        onClick={() => setActivePopover(open ? null : id)}
        disabled={disabled}
        aria-label={label}
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={`${id}-popover`}
        title={selected?.label || value}
      >
        {selected?.icon}
        <span className="min-w-0 flex-1 truncate">{selected?.label || value || 'Select an option'}</span>
        <ChevronDown className={`h-4 w-4 shrink-0 text-text-subtle transition-transform duration-fast ${open ? 'rotate-180' : ''}`} aria-hidden="true" />
      </button>
      <AnchoredPopover
        id={`${id}-popover`}
        label={`${label} options`}
        anchor={triggerRef.current}
        open={open}
        onClose={() => setActivePopover(null)}
        align="left"
        className="max-h-72 space-y-1 p-2"
      >
        <div role="listbox" aria-label={`${label} options`}>
          {options.map((option) => {
            const isSelected = option.value === value;
            return (
              <button
                key={option.value}
                type="button"
                role="option"
                aria-selected={isSelected}
                data-popover-item="true"
                onClick={() => {
                  onChange(option.value);
                  setActivePopover(null);
                }}
                className={`flex w-full items-center gap-2 rounded-md px-3 py-2 text-left text-body focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                  isSelected ? 'bg-primary/10 text-text' : 'text-text-muted hover:bg-surface-elevated'
                }`}
                title={option.label}
                aria-label={option.ariaLabel}
              >
                {option.icon}
                <span className="min-w-0 flex-1 truncate">{option.label}</span>
                {isSelected && <Check className="h-4 w-4 shrink-0 text-primary" aria-hidden="true" />}
              </button>
            );
          })}
        </div>
      </AnchoredPopover>
    </>
  );
}
