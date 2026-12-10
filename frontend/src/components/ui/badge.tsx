import { cva, type VariantProps } from 'class-variance-authority';
import { type HTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const badgeVariants = cva('inline-flex shrink-0 items-center whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium tracking-normal', {
  variants: {
    tone: {
      slate: 'bg-fill text-gray-700',
      teal: 'bg-accent-700/10 text-accent-800',
      amber: 'bg-[#ff9500]/12 text-[#8a4b00] dark:text-[#ffb340]',
      emerald: 'bg-[#34c759]/12 text-[#1d7a36] dark:text-[#6fdc8c]',
    },
  },
  defaultVariants: { tone: 'slate' },
});

type BadgeProps = HTMLAttributes<HTMLSpanElement> & VariantProps<typeof badgeVariants>;

function Badge({ tone = 'slate', className, ...props }: BadgeProps) {
  return <span className={cn(badgeVariants({ tone }), className)} {...props} />;
}

export { Badge, badgeVariants };
