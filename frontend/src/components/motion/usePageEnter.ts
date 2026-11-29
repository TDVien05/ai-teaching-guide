import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import { type RefObject } from 'react';
import { prefersReducedMotion } from './reducedMotion';

/**
 * Short fade-and-rise when the route changes. It animates the existing wrapper instead of remounting the page,
 * so page state survives. Only opacity and transform change, so content stays focusable and readable by screen readers.
 */
export function usePageEnter(ref: RefObject<HTMLElement | null>, pathname: string) {
  useGSAP(
    () => {
      if (!ref.current || prefersReducedMotion()) return;
      gsap.fromTo(
        ref.current,
        { opacity: 0, y: 12 },
        { opacity: 1, y: 0, duration: 0.4, ease: 'power2.out', clearProps: 'opacity,transform' },
      );
    },
    { dependencies: [pathname], revertOnUpdate: true },
  );
}
