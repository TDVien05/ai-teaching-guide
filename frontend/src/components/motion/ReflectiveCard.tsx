import { useRef, type ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { prefersReducedMotion } from './reducedMotion';

/**
 * A card in the style of React Bits' ReflectiveCard: it tilts toward the pointer, a soft glare follows the pointer
 * across a glossy surface, and the edge carries a thin bevel highlight.
 *
 * This is our own CSS-only take on the look. The React Bits original draws a WebGL2 plate and can open the webcam,
 * which this app must not do (children's data, no WebGL per card), so only the visual idea is used.
 * Nothing runs unless the pointer is over the card, mouse only, and nothing moves under reduced motion.
 */
export function ReflectiveCard({
  children,
  className,
  tilt = 6,
}: {
  children: ReactNode;
  className?: string;
  /** Maximum tilt in degrees. */
  tilt?: number;
}) {
  const ref = useRef<HTMLDivElement>(null);

  const move = (event: React.PointerEvent<HTMLDivElement>) => {
    const el = ref.current;
    if (!el || event.pointerType !== 'mouse' || prefersReducedMotion()) return;
    const box = el.getBoundingClientRect();
    const x = (event.clientX - box.left) / box.width;
    const y = (event.clientY - box.top) / box.height;
    el.style.setProperty('--rx', `${((0.5 - y) * tilt * 2).toFixed(2)}deg`);
    el.style.setProperty('--ry', `${((x - 0.5) * tilt * 2).toFixed(2)}deg`);
    el.style.setProperty('--gx', `${(x * 100).toFixed(1)}%`);
    el.style.setProperty('--gy', `${(y * 100).toFixed(1)}%`);
  };

  const leave = () => {
    const el = ref.current;
    if (!el) return;
    el.style.setProperty('--rx', '0deg');
    el.style.setProperty('--ry', '0deg');
  };

  return (
    <div className="[perspective:1000px]">
      <div
        ref={ref}
        onPointerMove={move}
        onPointerLeave={leave}
        style={{ '--rx': '0deg', '--ry': '0deg', '--gx': '50%', '--gy': '0%' } as React.CSSProperties}
        className={cn(
          'group relative isolate h-full overflow-hidden rounded-[24px] border border-hairline bg-gradient-to-br from-surface via-surface to-gray-100 shadow-apple',
          'shadow-[inset_0_1px_0_rgb(255_255_255/0.7),inset_0_0_0_1px_rgb(255_255_255/0.25)] dark:shadow-[inset_0_1px_0_rgb(255_255_255/0.12)]',
          'transition-[transform,box-shadow] duration-200 ease-out [transform:rotateX(var(--rx))_rotateY(var(--ry))] hover:shadow-apple-lg',
          className,
        )}
      >
        {/* Brushed silver plate (dark theme): a diagonal band of light that is always there. */}
        <div
          aria-hidden
          className="pointer-events-none absolute inset-0 -z-10 hidden dark:block"
          style={{
            background:
              'linear-gradient(135deg, rgb(255 255 255 / 0.20) 0%, rgb(255 255 255 / 0.07) 28%, transparent 52%, rgb(255 255 255 / 0.05) 80%, rgb(255 255 255 / 0.10) 100%)',
          }}
        />
        {/* Glossy sheen that slides with the pointer. */}
        <div
          aria-hidden
          className="pointer-events-none absolute inset-0 -z-10 opacity-60 transition-opacity duration-300 group-hover:opacity-100"
          style={{
            background:
              'linear-gradient(115deg, transparent 20%, rgb(255 255 255 / 0.55) 42%, rgb(41 151 255 / 0.10) 52%, transparent 68%)',
            backgroundSize: '220% 100%',
            backgroundPosition: 'var(--gx) 0',
          }}
        />
        {/* Glare under the pointer. */}
        <div
          aria-hidden
          className="pointer-events-none absolute inset-0 -z-10 opacity-0 transition-opacity duration-300 group-hover:opacity-100"
          style={{ background: 'radial-gradient(360px circle at var(--gx) var(--gy), rgb(255 255 255 / 0.65), transparent 60%)' }}
        />
        {children}
      </div>
    </div>
  );
}
