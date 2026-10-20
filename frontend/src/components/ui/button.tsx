import { cva, type VariantProps } from 'class-variance-authority';
import { Loader2 } from 'lucide-react';
import { type ButtonHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const buttonVariants = cva(
  'inline-flex items-center justify-center gap-2 rounded-md text-sm font-semibold transition disabled:cursor-not-allowed',
  {
    variants: {
      variant: {
        primary: 'bg-teal-700 text-white shadow-sm hover:bg-teal-800 disabled:bg-teal-700/50',
        secondary: 'border border-teal-900/10 bg-white text-slate-800 shadow-sm hover:bg-teal-50/60 disabled:text-slate-400',
        danger: 'bg-rose-700 text-white shadow-sm hover:bg-rose-800 disabled:bg-rose-700/50',
        ghost: 'text-teal-800 hover:bg-teal-50 disabled:text-slate-400',
      },
      size: {
        default: 'min-h-11 px-4 py-2',
        sm: 'min-h-8 px-3 py-1 text-xs',
        icon: 'h-10 w-10',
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
