import { cva, type VariantProps } from 'class-variance-authority';
import { type ComponentProps, type MouseEvent } from 'react';
import { cn } from '../../lib/utils';
import { Button } from './button';

/*
 * shadcn's Input Group: one bordered box that owns the border, the focus ring and the invalid and disabled states, with
 * a borderless control inside and addons (icon, text, button) around it. Put an addon AFTER the control in the DOM and
 * place it with `align`, so focus order stays natural. A custom control only needs `data-slot="input-group-control"`.
 */

const CONTROL = '[data-slot=input-group-control]';

function InputGroup({ className, ...props }: ComponentProps<'div'>) {
  return (
    <div
      role="group"
      data-slot="input-group"
      className={cn(
        'group/input-group relative flex w-full flex-wrap items-center rounded-lg border border-gray-300 bg-surface shadow-xs transition-[border-color,box-shadow] duration-200 ease-apple hover:border-gray-400',
        'has-[[data-slot=input-group-control]:focus-visible]:border-accent-700 has-[[data-slot=input-group-control]:focus-visible]:ring-3 has-[[data-slot=input-group-control]:focus-visible]:ring-accent-700/30',
        'has-[[aria-invalid=true]]:border-[#ff3b30] has-[[aria-invalid=true]:focus-visible]:ring-[#ff3b30]/25',
        'has-[[data-slot=input-group-control]:disabled]:cursor-not-allowed has-[[data-slot=input-group-control]:disabled]:opacity-50',
        className,
      )}
      {...props}
    />
  );
}

const addonVariants = cva(
  'flex shrink-0 cursor-text select-none items-center gap-2 text-sm text-gray-500 [&>svg]:h-4 [&>svg]:w-4',
  {
    variants: {
      align: {
        'inline-start': 'order-first pl-3',
        'inline-end': 'order-last pr-2',
        'block-start': 'order-first w-full justify-start px-3 pt-2.5',
        'block-end': 'order-last w-full justify-between px-3 pb-2.5',
      },
    },
    defaultVariants: { align: 'inline-start' },
  },
);

function InputGroupAddon({ className, align = 'inline-start', onClick, ...props }: ComponentProps<'div'> & VariantProps<typeof addonVariants>) {
  const focusControl = (event: MouseEvent<HTMLDivElement>) => {
    onClick?.(event);
    // A click on a button inside the addon is that button's own; anything else puts the cursor in the control.
    if (!(event.target as HTMLElement).closest('button')) event.currentTarget.parentElement?.querySelector<HTMLElement>(CONTROL)?.focus();
  };
  return <div role="group" data-slot="input-group-addon" data-align={align} className={cn(addonVariants({ align }), className)} onClick={focusControl} {...props} />;
}

function InputGroupInput({ className, ...props }: ComponentProps<'input'>) {
  return (
    <input
      data-slot="input-group-control"
      className={cn(
        'h-11 min-w-0 flex-1 bg-transparent px-3 text-base text-gray-900 outline-none placeholder:text-gray-400 disabled:cursor-not-allowed sm:h-9 sm:text-sm',
        'group-has-[[data-align=inline-start]]/input-group:pl-2 group-has-[[data-align=inline-end]]/input-group:pr-2',
        className,
      )}
      {...props}
    />
  );
}

function InputGroupTextarea({ className, ...props }: ComponentProps<'textarea'>) {
  return (
    <textarea
      data-slot="input-group-control"
      className={cn(
        'min-h-16 w-full flex-1 resize-y bg-transparent px-3 py-2.5 text-base leading-relaxed text-gray-900 outline-none placeholder:text-gray-400 disabled:cursor-not-allowed sm:text-sm',
        className,
      )}
      {...props}
    />
  );
}

function InputGroupText({ className, ...props }: ComponentProps<'span'>) {
  return <span className={cn('flex items-center gap-2 text-sm text-gray-500 [&>svg]:h-4 [&>svg]:w-4', className)} {...props} />;
}

/** A small button inside the group: no border, no shadow, so it reads as part of the field. */
function InputGroupButton({ className, size = 'sm', ...props }: ComponentProps<typeof Button>) {
  return <Button type="button" variant="secondary" size={size} className={cn('border-transparent bg-transparent shadow-none', className)} {...props} />;
}

export { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput, InputGroupText, InputGroupTextarea };
