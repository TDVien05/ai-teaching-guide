import { ChevronDown } from 'lucide-react';
import { type SelectHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';
import { inputClass } from './input';

function Select({ className, ...props }: SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <div className="relative">
      <select className={cn(inputClass, 'peer cursor-pointer appearance-none pr-10', className)} {...props} />
      {/* `:open` follows the native list; browsers without it keep the arrow pointing down. */}
      <ChevronDown
        aria-hidden="true"
        className="pointer-events-none absolute right-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-500 transition-transform duration-200 ease-apple peer-[:open]:rotate-180 peer-disabled:opacity-50"
      />
    </div>
  );
}
Select.displayName = 'Select';

export { Select };
