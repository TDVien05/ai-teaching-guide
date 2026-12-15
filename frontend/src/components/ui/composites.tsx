import { BookOpen, Eye, EyeOff } from 'lucide-react';
import { type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes, useId, useState } from 'react';
import { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput, InputGroupTextarea } from './input-group';
import { Label } from './label';
import { Select } from './select';
import { Spinner } from './spinner';

interface FieldShellProps {
  label: string;
  hint?: ReactNode;
  error?: string;
  children: (ids: { id: string; describedBy?: string }) => ReactNode;
}

function FieldShell({ label, hint, error, children }: FieldShellProps) {
  const id = useId();
  const hintId = hint ? `${id}-hint` : undefined;
  const errorId = error ? `${id}-error` : undefined;
  const describedBy = [hintId, errorId].filter(Boolean).join(' ') || undefined;
  return (
    <div className="flex flex-col gap-1">
      <Label htmlFor={id}>{label}</Label>
      {children({ id, describedBy })}
      {hint && (
        <p id={hintId} className="text-xs text-gray-500">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} className="text-[13px] text-[#d70015] dark:text-[#ff8a80]">
          {error}
        </p>
      )}
    </div>
  );
}

/**
 * A labelled text field built as an input group. `start` and `end` are addons (an icon, text); a password field gets a
 * show/hide button at the end by itself.
 */
export function TextField({
  label,
  hint,
  error,
  start,
  end,
  type,
  ...rest
}: Omit<InputHTMLAttributes<HTMLInputElement>, 'size'> & { label: string; hint?: ReactNode; error?: string; start?: ReactNode; end?: ReactNode }) {
  const [shown, setShown] = useState(false);
  const password = type === 'password';
  return (
    <FieldShell label={label} hint={hint} error={error}>
      {({ id, describedBy }) => (
        <InputGroup>
          <InputGroupInput id={id} type={password && shown ? 'text' : type} aria-describedby={describedBy} aria-invalid={error ? true : undefined} {...rest} />
          {start && <InputGroupAddon>{start}</InputGroupAddon>}
          {(end || password) && (
            <InputGroupAddon align="inline-end">
              {end}
              {password && (
                <InputGroupButton size="icon" aria-label={shown ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'} aria-pressed={shown} onClick={() => setShown((value) => !value)} className="h-8 w-8 sm:h-7 sm:w-7">
                  {shown ? <EyeOff aria-hidden className="h-4 w-4" /> : <Eye aria-hidden className="h-4 w-4" />}
                </InputGroupButton>
              )}
            </InputGroupAddon>
          )}
        </InputGroup>
      )}
    </FieldShell>
  );
}

/** A labelled textarea as an input group; with a `maxLength` the footer shows how many characters are used. */
export function TextArea({
  label,
  hint,
  error,
  ...rest
}: TextareaHTMLAttributes<HTMLTextAreaElement> & { label: string; hint?: ReactNode; error?: string }) {
  const used = typeof rest.value === 'string' ? rest.value.length : undefined;
  return (
    <FieldShell label={label} hint={hint} error={error}>
      {({ id, describedBy }) => (
        <InputGroup>
          <InputGroupTextarea id={id} aria-describedby={describedBy} aria-invalid={error ? true : undefined} className="min-h-40" {...rest} />
          {rest.maxLength !== undefined && used !== undefined && (
            <InputGroupAddon align="block-end" className="justify-end text-xs tabular-nums">
              {used}/{rest.maxLength}
            </InputGroupAddon>
          )}
        </InputGroup>
      )}
    </FieldShell>
  );
}

export function SelectField({
  label,
  hint,
  error,
  ...rest
}: SelectHTMLAttributes<HTMLSelectElement> & { label: string; hint?: ReactNode; error?: string }) {
  return (
    <FieldShell label={label} hint={hint} error={error}>
      {({ id, describedBy }) => (
        <Select id={id} aria-describedby={describedBy} aria-invalid={error ? true : undefined} {...rest} />
      )}
    </FieldShell>
  );
}

export function LoadingBlock({ label = 'Đang tải...' }: { label?: string }) {
  return (
    <div className="flex justify-center py-12 text-gray-400">
      <Spinner label={label} />
    </div>
  );
}

export function EmptyState({ title, children, action }: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <div className="surface px-6 py-14 text-center">
      <span className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-lg bg-accent-700/10 text-accent-700">
        <BookOpen aria-hidden="true" className="h-7 w-7" />
      </span>
      <p className="text-[17px] font-semibold tracking-tight text-gray-900">{title}</p>
      {children && <div className="mx-auto mt-2 max-w-md text-[15px] leading-6 text-gray-600">{children}</div>}
      {action && <div className="mt-4 flex justify-center">{action}</div>}
    </div>
  );
}

export function PageHeader({ title, description, action }: { title: string; description?: ReactNode; action?: ReactNode }) {
  return (
    <div className="mb-8 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
      <div>
        <h1 className="text-[28px] font-semibold leading-tight tracking-[-0.03em] text-gray-900 sm:text-[34px]">{title}</h1>
        {description && <p className="mt-2 max-w-2xl text-[15px] leading-6 text-gray-600">{description}</p>}
      </div>
      {action}
    </div>
  );
}
