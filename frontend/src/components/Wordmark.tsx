/**
 * The "STUDY" wordmark: thin rounded strokes, an open book as the closing mark and a small "AI" where a ™ would sit.
 * Drawn with `currentColor`, so set the colour with a text class.
 */
export function Wordmark({ className = 'h-5' }: { className?: string }) {
  return (
    <svg viewBox="-8 -12 676 124" role="img" aria-label="AI Study Guide" className={`w-auto shrink-0 ${className}`}>
      <g fill="none" stroke="currentColor" strokeWidth={10} strokeLinecap="round" strokeLinejoin="round">
        <path d="M62 14 C54 4 42 0 31 0 C15 0 5 9 5 24 C5 40 19 45 34 49 C51 53 65 59 65 76 C65 92 53 100 35 100 C22 100 10 95 2 84" />
        <path transform="translate(92 0)" d="M0 0 H64 M32 0 V100" />
        <path transform="translate(184 0)" d="M0 0 V60 C0 86 15 100 34 100 C53 100 68 86 68 60 V0" />
        <path transform="translate(280 0)" d="M0 0 V100 H26 C58 100 76 80 76 50 C76 20 58 0 26 0 Z" />
        <path transform="translate(382 0)" d="M0 0 L34 48 L68 0 M34 48 V100" />
        <path transform="translate(482 0)" d="M60 100 C45 85 22 82 4 86 V20 C22 13 45 16 60 34 C75 16 98 13 116 20 V86 C98 82 75 85 60 100 Z M60 34 V100" />
        <path transform="translate(616 -4)" d="M0 26 L11 0 L22 26 M4.5 17 H17.5 M31 0 V26" strokeWidth={5} />
      </g>
    </svg>
  );
}
