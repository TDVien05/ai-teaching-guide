import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { TextArea, TextField } from './composites';

describe('input group fields', () => {
  it('shows and hides a password, keeping the label on the input', async () => {
    render(<TextField label="Mật khẩu lớp" type="password" defaultValue="ca-dao-2026" />);
    const input = screen.getByLabelText('Mật khẩu lớp');
    expect(input).toHaveAttribute('type', 'password');
    await userEvent.click(screen.getByRole('button', { name: 'Hiện mật khẩu' }));
    expect(input).toHaveAttribute('type', 'text');
    await userEvent.click(screen.getByRole('button', { name: 'Ẩn mật khẩu' }));
    expect(input).toHaveAttribute('type', 'password');
  });

  it('counts the characters of a textarea that has a limit', () => {
    render(<TextArea label="Góp ý" maxLength={1000} value="Công cha" onChange={() => {}} />);
    expect(screen.getByText('8/1000')).toBeInTheDocument();
  });
});
