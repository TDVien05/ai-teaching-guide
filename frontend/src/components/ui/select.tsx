import { type SelectHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';
import { inputClass } from './input';

function Select({ className, ...props }: SelectHTMLAttributes<HTMLSelectElement>) {
  return <select className={cn(inputClass, className)} {...props} />;
}
Select.displayName = 'Select';

export { Select };
