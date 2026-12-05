import microsoftLogoUrl from '../assets/icons/microsoft.svg';

interface MicrosoftMarkProps {
  className?: string;
}

export function MicrosoftMark({ className = 'h-5 w-5' }: MicrosoftMarkProps) {
  return <img src={microsoftLogoUrl} className={className} alt="" aria-hidden="true" />;
}
