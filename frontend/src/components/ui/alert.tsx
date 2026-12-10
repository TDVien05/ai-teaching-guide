import { cva, type VariantProps } from 'class-variance-authority';
import { AlertTriangle, CheckCircle2, Info, XCircle } from 'lucide-react';
import { type ReactNode } from 'react';
import { cn } from '../../lib/utils';

const ICONS = { error: XCircle, info: Info, success: CheckCircle2, warning: AlertTriangle };

const alertVariants = cva('flex gap-3 rounded-2xl px-4 py-3 text-sm', {
  variants: {
    tone: {
      error: 'bg-[#ff3b30]/10 text-[#b3261e] dark:text-[#ff8a80]',
      info: 'bg-accent-700/10 text-accent-900',
      success: 'bg-[#34c759]/12 text-[#1d7a36] dark:text-[#6fdc8c]',
      warning: 'bg-[#ff9500]/12 text-[#8a4b00] dark:text-[#ffb340]',
    },
  },
  defaultVariants: { tone: 'info' },
});

type AlertProps = VariantProps<typeof alertVariants> & {
  title?: string;
  children?: ReactNode;
  className?: string;
};

function Alert({ tone = 'info', title, children, className }: AlertProps) {
  const Icon = ICONS[tone ?? 'info'];
  return (
    <div role={tone === 'error' ? 'alert' : 'status'} className={cn(alertVariants({ tone }), className)}>
      <Icon aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
      <div className="min-w-0 flex-1">
        {title && <p className="font-semibold">{title}</p>}
        {children && <div className={title ? 'mt-1' : ''}>{children}</div>}
      </div>
    </div>
  );
}

export { Alert, alertVariants };
