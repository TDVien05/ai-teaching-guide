import { type HTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

function Card({ className, ...props }: HTMLAttributes<HTMLElement>) {
  return (
    <section
      className={cn(
        'surface p-5 sm:p-6',
        className,
      )}
      {...props}
    />
  );
}

export { Card };
