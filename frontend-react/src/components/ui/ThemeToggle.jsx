import { Moon, Sun } from 'lucide-react';
import { useTheme } from '../../context/ThemeContext';
import './ui.css';

export function ThemeToggle({ className = '' }) {
  const { isDark, toggleTheme } = useTheme();
  return (
    <button
      type="button"
      className={`cp-icon-btn ${className}`.trim()}
      onClick={toggleTheme}
      aria-label={isDark ? 'Switch to warm light theme' : 'Switch to warm dark theme'}
      title={isDark ? 'Switch to warm light theme' : 'Switch to warm dark theme'}
    >
      {isDark ? <Sun size={18} /> : <Moon size={18} />}
    </button>
  );
}
