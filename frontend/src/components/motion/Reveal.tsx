import { type ReactNode } from 'react';
import AnimatedContent from './AnimatedContent';

/**
 * The app's one entrance animation (React Bits AnimatedContent with calm settings).
 * It plays on mount: a scroll trigger would watch the window, but signed-in pages scroll inside <main>.
 * Use it for cards and lists, never for forms, alerts or live regions.
 */
export function Reveal({ children, index = 0, className }: { children: ReactNode; index?: number; className?: string }) {
  return (
    <AnimatedContent
      trigger="mount"
      distance={18}
      duration={0.45}
      delay={Math.min(index, 8) * 0.06}
      className={className}
    >
      {children}
    </AnimatedContent>
  );
}
