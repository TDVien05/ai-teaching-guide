import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import { ThemeToggle } from '../components/common/ThemeToggle';

describe('theme toggle', () => {
  beforeEach(() => {
    localStorage.clear();
    document.documentElement.classList.remove('dark');
  });

  it('cycles light, dark and system, sets the dark class and remembers the choice', async () => {
    render(<ThemeToggle />);
    // Starts on "system"; the test environment does not prefer dark.
    await userEvent.click(screen.getByRole('button', { name: /Theo hệ thống/ }));
    expect(localStorage.getItem('study-guide-theme')).toBe('light');
    expect(document.documentElement.classList.contains('dark')).toBe(false);

    await userEvent.click(screen.getByRole('button', { name: /Giao diện: Sáng/ }));
    expect(localStorage.getItem('study-guide-theme')).toBe('dark');
    expect(document.documentElement.classList.contains('dark')).toBe(true);

    await userEvent.click(screen.getByRole('button', { name: /Giao diện: Tối/ }));
    expect(localStorage.getItem('study-guide-theme')).toBeNull();
    expect(document.documentElement.classList.contains('dark')).toBe(false);
  });
});
