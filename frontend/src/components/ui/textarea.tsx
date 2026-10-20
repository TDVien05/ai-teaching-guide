import { type TextareaHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';
import { inputClass } from './input';

function Textarea({ className, ...props }: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return <textarea className={cn(inputClass, 'min-h-40 leading-relaxed', className)} {...props} />;
}
Textarea.displayName = 'Textarea';

export { Textarea };
