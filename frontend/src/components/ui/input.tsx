import { type InputHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const inputClass =
  'min-h-11 w-full rounded-lg border border-gray-300 bg-surface px-3 py-1.5 text-base text-gray-900 shadow-xs transition duration-200 ease-apple placeholder:text-gray-400 hover:border-gray-400 focus:border-accent-700 focus:outline-none focus:ring-3 focus:ring-accent-700/30 aria-[invalid=true]:border-[#ff3b30] aria-[invalid=true]:focus:ring-[#ff3b30]/25 disabled:cursor-not-allowed disabled:opacity-50 sm:min-h-9 sm:text-sm';

function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return <input className={cn(inputClass, className)} {...props} />;
}
Input.displayName = 'Input';

export { Input, inputClass };
