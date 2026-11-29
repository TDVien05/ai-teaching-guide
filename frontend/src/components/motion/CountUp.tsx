import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import { useRef } from 'react';
import { prefersReducedMotion } from './reducedMotion';

/** Counts up to a number. Screen readers only get the final value. */
export function CountUp({ value }: { value: number }) {
  const ref = useRef<HTMLSpanElement>(null);

  useGSAP(
    () => {
      const element = ref.current;
      if (!element || prefersReducedMotion()) return;
      const state = { current: 0 };
      gsap.to(state, {
        current: value,
        duration: 0.9,
        ease: 'power2.out',
        onUpdate: () => {
          element.textContent = String(Math.round(state.current));
        },
        onComplete: () => {
          element.textContent = String(value);
        },
      });
    },
    { dependencies: [value], revertOnUpdate: true },
  );

  return (
    <>
      <span ref={ref} aria-hidden="true">
        {value}
      </span>
      <span className="sr-only">{value}</span>
    </>
  );
}
