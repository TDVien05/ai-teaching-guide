import { type LabelHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

function Label({ className, ...props }: LabelHTMLAttributes<HTMLLabelElement>) {
  return <label className={cn('text-sm font-medium text-slate-800', className)} {...props} />;
}
Label.displayName = 'Label';

export { Label };
