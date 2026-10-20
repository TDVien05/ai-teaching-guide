import { Loader2 } from 'lucide-react';
import { cn } from '../../lib/utils';

function Spinner({ small = false, label, className }: { small?: boolean; label?: string; className?: string }) {
  return (
    <span className={cn('inline-flex items-center gap-2', className)} role={label ? 'status' : undefined}>
      <Loader2 aria-hidden="true" className={cn('animate-spin text-current', small ? 'h-4 w-4' : 'h-8 w-8')} />
      {label && <span className="text-sm text-slate-700">{label}</span>}
    </span>
  );
}

export { Spinner };
