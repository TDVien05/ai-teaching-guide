import { cva, type VariantProps } from 'class-variance-authority';
import { Loader2 } from 'lucide-react';
import { type ButtonHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

// shadcn's outline button. Variants differ only in text colour; 44px tall on phones for touch.
const buttonVariants = cva(
  'inline-flex select-none items-center justify-center gap-2 rounded-lg border border-gray-300 bg-surface text-sm font-medium shadow-xs transition-colors duration-200 ease-apple hover:bg-fill active:translate-y-px focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-accent-700/30 disabled:cursor-not-allowed disabled:opacity-50 disabled:active:translate-y-0',
  {
    variants: {
      variant: {
        primary: 'text-gray-900',
        secondary: 'text-gray-900',
        danger: 'text-[#d70015] dark:text-[#ff8a80]',
        ghost: 'text-accent-800',
        inverse: 'text-gray-900',
      },
      size: {
        default: 'min-h-11 px-3.5 py-1.5 sm:min-h-9',
        sm: 'min-h-8 px-2.5 py-1 text-[13px]',
        icon: 'h-11 w-11 sm:h-9 sm:w-9',
      },
    },
    defaultVariants: {
      variant: 'primary',
      size: 'default',
    },
  },
);

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> &
  VariantProps<typeof buttonVariants> & {
    loading?: boolean;
  };

function Button({ className, variant, size, loading = false, disabled, children, ...props }: ButtonProps) {
  return (
    <button
      className={cn(buttonVariants({ variant, size }), className)}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      {...props}
    >
      {loading && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
      {children}
    </button>
  );
}
Button.displayName = 'Button';

export { Button, buttonVariants };
export type { ButtonProps };
