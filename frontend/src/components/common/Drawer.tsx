import { X } from 'lucide-react';
import { useId, useLayoutEffect, useRef, type ReactNode } from 'react';
import { animateIn } from '../motion/gsapMotion';

/** Right-hand drawer. A native modal dialog keeps focus inside and restores it on close. */
export function Drawer({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const headingId = useId();

  // A layout effect, so close() runs while the dialog is still in the page and focus returns to the opener.
  useLayoutEffect(() => {
    const dialog = dialogRef.current!;
    dialog.showModal();
    animateIn(dialog, 'panel');
    return () => dialog.close();
  }, []);

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={headingId}
      onCancel={(e) => {
        e.preventDefault();
        onClose();
      }}
      // Only a click on the backdrop has the dialog itself as its target.
      onClick={(e) => e.target === e.currentTarget && onClose()}
      className="fixed inset-y-0 left-auto right-0 m-0 h-dvh max-h-none w-full max-w-md border-l border-hairline bg-surface p-0 text-gray-900 shadow-apple-lg backdrop:bg-black/30 backdrop:backdrop-blur-sm"
    >
      <div className="flex h-full flex-col">
        <div className="flex items-center justify-between gap-3 border-b border-hairline px-5 py-4">
          <h2 id={headingId} className="min-w-0 break-words text-[17px] font-semibold tracking-tight">{title}</h2>
          <button type="button" aria-label="Đóng" onClick={onClose} className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-gray-500 transition hover:bg-fill">
            <X aria-hidden className="h-5 w-5" />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto px-5 py-5">{children}</div>
      </div>
    </dialog>
  );
}
