import { Eye, EyeOff, type LucideIcon } from 'lucide-react';
import { useId, useState, type InputHTMLAttributes, type ReactNode } from 'react';
import { cn } from '../../lib/utils';

type AuthFieldProps = InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  icon: LucideIcon;
  hint?: ReactNode;
  error?: string;
};

/** Pill input for the dark auth screens: translucent field, trailing icon, and a show/hide button on password fields. */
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
      <div className="relative">
        <input
          id={id}
          type={isPassword && shown ? 'text' : type}
          aria-describedby={[hint ? hintId : '', error ? errorId : ''].filter(Boolean).join(' ') || undefined}
          aria-invalid={error ? true : undefined}
          className={cn(
            'min-h-12 w-full rounded-full border border-[#fffff0]/45 bg-white/10 py-2.5 pl-5 text-base text-[#fffff0] transition duration-200 ease-apple placeholder:text-[#fffff0]/75 hover:border-[#fffff0]/70 focus:border-[#fffff0] focus:bg-white/15 focus:outline-none focus:ring-4 focus:ring-[#fffff0]/20 aria-[invalid=true]:border-[#ff6b61] aria-[invalid=true]:focus:ring-[#ff3b30]/25',
            isPassword ? 'pr-20' : 'pr-12',
            className,
          )}
          {...rest}
        />
        <Icon aria-hidden className="pointer-events-none absolute right-4 top-1/2 h-[18px] w-[18px] -translate-y-1/2 text-[#fffff0]" />
        {isPassword && (
          <button
            type="button"
            aria-label={shown ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
            aria-pressed={shown}
            onClick={() => setShown((value) => !value)}
            className="absolute right-10 top-1/2 flex h-8 w-8 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full text-[#fffff0]/80 transition hover:bg-white/15 hover:text-[#fffff0] focus-visible:outline-2 focus-visible:outline-[#fffff0]"
          >
            {shown ? <EyeOff aria-hidden className="h-[18px] w-[18px]" /> : <Eye aria-hidden className="h-[18px] w-[18px]" />}
          </button>
        )}
      </div>
      {hint && !error && <p id={hintId} className="px-4 text-[13px] leading-5 text-gray-300">{hint}</p>}
      {error && <p id={errorId} className="px-4 text-[13px] leading-5 text-[#ff8a80]">{error}</p>}
    </div>
  );
}
