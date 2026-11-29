import { cva, type VariantProps } from 'class-variance-authority';
import { type HTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const badgeVariants = cva('inline-flex shrink-0 items-center whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium', {
  variants: {
    tone: {
      slate: 'bg-slate-100 text-slate-700',
      teal: 'bg-teal-100 text-teal-800',
      amber: 'bg-amber-100 text-amber-900',
      emerald: 'bg-emerald-100 text-emerald-800',
    },
  },
  defaultVariants: { tone: 'slate' },
});

type BadgeProps = HTMLAttributes<HTMLSpanElement> & VariantProps<typeof badgeVariants>;

function Badge({ tone = 'slate', className, ...props }: BadgeProps) {
  return <span className={cn(badgeVariants({ tone }), className)} {...props} />;
}

export { Badge, badgeVariants };
