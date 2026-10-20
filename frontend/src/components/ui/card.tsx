import { type HTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

function Card({ className, ...props }: HTMLAttributes<HTMLElement>) {
  return (
    <section
      className={cn(
        'rounded-2xl border border-teal-900/10 bg-white p-4 shadow-[0_10px_32px_-26px_rgba(15,78,76,0.5)] sm:p-6',
        className,
      )}
      {...props}
    />
  );
}

export { Card };
