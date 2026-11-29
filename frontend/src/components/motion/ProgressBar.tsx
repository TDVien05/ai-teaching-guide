import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import { useRef } from 'react';
import { prefersReducedMotion } from './reducedMotion';

/** How many roadmap steps the student marked as done; the bar grows from empty. */
export function ProgressBar({ done, total }: { done: number; total: number }) {
  const ref = useRef<HTMLDivElement>(null);
  const percent = total > 0 ? Math.round((done / total) * 100) : 0;

  useGSAP(
    () => {
      if (!ref.current || prefersReducedMotion()) return;
      gsap.fromTo(ref.current, { width: '0%' }, { width: `${percent}%`, duration: 0.8, ease: 'power2.out' });
    },
    { dependencies: [percent] },
  );

  return (
    <div className="mt-5">
      <p className="mb-2 text-xs font-medium text-slate-600">
        {done}/{total} bước hoàn thành
      </p>
      <div
        className="h-2.5 overflow-hidden rounded-full bg-teal-50"
        role="progressbar"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={percent}
        aria-label="Tiến độ lộ trình"
      >
        <div ref={ref} className="h-full rounded-full bg-gradient-to-r from-teal-600 to-emerald-400" style={{ width: `${percent}%` }} />
      </div>
    </div>
  );
}
