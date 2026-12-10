import { type InputHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const inputClass =
  'min-h-11 w-full rounded-xl border border-gray-300 bg-surface px-3.5 py-2.5 text-base text-gray-900 transition duration-200 ease-apple placeholder:text-gray-400 hover:border-gray-400 focus:border-accent-700 focus:outline-none focus:ring-4 focus:ring-accent-700/15 aria-[invalid=true]:border-[#ff3b30] aria-[invalid=true]:focus:ring-[#ff3b30]/15 disabled:cursor-not-allowed disabled:opacity-50';

function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return <input className={cn(inputClass, className)} {...props} />;
}
Input.displayName = 'Input';

export { Input, inputClass };
