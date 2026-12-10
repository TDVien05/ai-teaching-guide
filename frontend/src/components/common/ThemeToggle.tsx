import { Monitor, Moon, Sun, type LucideIcon } from 'lucide-react';
import { useTheme, type ThemeMode } from '../../lib/theme';
import { cn } from '../../lib/utils';

const NEXT: Record<ThemeMode, ThemeMode> = { light: 'dark', dark: 'system', system: 'light' };
const LABEL: Record<ThemeMode, string> = { light: 'Sáng', dark: 'Tối', system: 'Theo hệ thống' };
const ICON: Record<ThemeMode, LucideIcon> = { light: Sun, dark: Moon, system: Monitor };

/** One button that cycles light, dark and system. The label always names the current mode and what a click does. */
export function ThemeToggle({ className }: { className?: string }) {
  const { mode, setMode } = useTheme();
  const Icon = ICON[mode];
  const label = `Giao diện: ${LABEL[mode]}. Bấm để chuyển sang ${LABEL[NEXT[mode]]}`;

  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={() => setMode(NEXT[mode])}
      className={cn('flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-full text-gray-500 transition hover:bg-fill hover:text-gray-900', className)}
    >
      <Icon aria-hidden className="h-4 w-4" />
    </button>
  );
}
