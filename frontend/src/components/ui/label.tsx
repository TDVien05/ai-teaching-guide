import { type LabelHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

function Label({ className, ...props }: LabelHTMLAttributes<HTMLLabelElement>) {
  return <label className={cn('text-[13px] font-medium text-gray-700', className)} {...props} />;
}
Label.displayName = 'Label';

export { Label };
