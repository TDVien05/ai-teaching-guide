import { cva, type VariantProps } from 'class-variance-authority';
import { Loader2 } from 'lucide-react';
import { type ButtonHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const buttonVariants = cva(
  'inline-flex select-none items-center justify-center gap-2 rounded-full text-[15px] font-medium tracking-[-0.01em] transition-all duration-200 ease-apple active:scale-[0.97] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-accent-700/30 disabled:cursor-not-allowed disabled:active:scale-100',
  {
    variants: {
      variant: {
        primary: 'bg-accent-700 text-white hover:bg-accent-600 disabled:opacity-40',
        secondary: 'bg-fill text-gray-900 hover:bg-gray-200 disabled:text-gray-400',
        danger: 'bg-[#ff3b30] text-white hover:brightness-95 disabled:opacity-40',
        ghost: 'text-accent-800 hover:bg-fill disabled:text-gray-400',
        inverse: 'bg-white text-gray-900 hover:bg-gray-200 disabled:opacity-40',
      },
      size: {
        default: 'min-h-11 px-5 py-2',
        sm: 'min-h-8 px-3.5 py-1 text-[13px]',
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
