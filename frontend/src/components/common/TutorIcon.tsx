/** The app icon: the wordmark's open-book mark and "AI" on a sky-blue Apple-style app-icon tile. */
const LOGO = '/logo.svg';

export function TutorIcon({ className = 'h-8 w-8' }: { className?: string }) {
  return <img src={LOGO} alt="" aria-hidden="true" className={`shrink-0 object-contain ${className}`} />;
}
