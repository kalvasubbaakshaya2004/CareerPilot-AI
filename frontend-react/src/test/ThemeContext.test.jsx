import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ThemeToggle } from '../components/ui/ThemeToggle';

describe('ThemeProvider & ThemeToggle', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  it('defaults to warm light mode and persists dark mode toggle', async () => {
    const user = userEvent.setup();
    render(
      <ThemeProvider>
        <ThemeToggle />
      </ThemeProvider>
    );

    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
    const toggleBtn = screen.getByRole('button', { name: /switch to warm dark theme/i });
    await user.click(toggleBtn);

    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(window.localStorage.getItem('careerpilot_theme')).toBe('dark');
    expect(
      screen.getByRole('button', { name: /switch to warm light theme/i })
    ).toBeInTheDocument();
  });
});
