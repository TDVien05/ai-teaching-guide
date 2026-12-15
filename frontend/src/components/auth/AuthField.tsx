import { Eye, EyeOff, type LucideIcon } from 'lucide-react';
import { useId, useState, type InputHTMLAttributes, type ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { InputGroup, InputGroupAddon, InputGroupInput } from '../ui';

type AuthFieldProps = InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  icon: LucideIcon;
  hint?: ReactNode;
  error?: string;
};

/** Input group for the dark auth screens: translucent field, trailing icon, and a show/hide button on password fields. */
export function AuthField({ label, icon: Icon, hint, error, type = 'text', className, ...rest }: AuthFieldProps) {
  const id = useId();
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  const [shown, setShown] = useState(false);
  const isPassword = type === 'password';

  return (
    <div className="flex flex-col gap-1.5">
      {/* The placeholder acts as the visible label; the real label stays for screen readers. */}
      <label htmlFor={id} className="sr-only">{label}</label>
      <InputGroup className="min-h-12 border-[#fffff0]/45 bg-white/10 shadow-none hover:border-[#fffff0]/70 has-[[data-slot=input-group-control]:focus-visible]:border-[#fffff0] has-[[data-slot=input-group-control]:focus-visible]:bg-white/15 has-[[data-slot=input-group-control]:focus-visible]:ring-[#fffff0]/20 has-[[aria-invalid=true]]:border-[#ff6b61]">
        <InputGroupInput
          id={id}
          type={isPassword && shown ? 'text' : type}
          aria-describedby={[hint ? hintId : '', error ? errorId : ''].filter(Boolean).join(' ') || undefined}
          aria-invalid={error ? true : undefined}
          className={cn('h-12 pl-5 text-base text-[#fffff0] placeholder:text-[#fffff0]/75 sm:h-12 sm:text-base', className)}
          {...rest}
        />
        <InputGroupAddon align="inline-end" className="gap-1 pr-3 text-[#fffff0]">
          {isPassword && (
            <button
              type="button"
              aria-label={shown ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
              aria-pressed={shown}
              onClick={() => setShown((value) => !value)}
              className="flex h-8 w-8 cursor-pointer items-center justify-center rounded-lg text-[#fffff0]/80 transition hover:bg-white/15 hover:text-[#fffff0] focus-visible:outline-2 focus-visible:outline-[#fffff0]"
            >
              {shown ? <EyeOff aria-hidden className="h-[18px] w-[18px]" /> : <Eye aria-hidden className="h-[18px] w-[18px]" />}
            </button>
          )}
          <Icon aria-hidden className="h-[18px] w-[18px]" />
        </InputGroupAddon>
      </InputGroup>
      {hint && !error && <p id={hintId} className="px-4 text-[13px] leading-5 text-gray-300">{hint}</p>}
      {error && <p id={errorId} className="px-4 text-[13px] leading-5 text-[#ff8a80]">{error}</p>}
    </div>
  );
}
