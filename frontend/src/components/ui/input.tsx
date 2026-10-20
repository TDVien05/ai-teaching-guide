import { type InputHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

const inputClass =
  'w-full rounded-md border border-slate-200 bg-white px-3 py-2.5 text-base text-slate-900 shadow-sm placeholder:text-slate-400 focus:border-teal-400 focus:outline-none focus:ring-2 focus:ring-teal-100 aria-[invalid=true]:border-rose-600 disabled:cursor-not-allowed disabled:opacity-50';

function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return <input className={cn(inputClass, className)} {...props} />;
}
Input.displayName = 'Input';

export { Input, inputClass };
