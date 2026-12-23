import { CheckCircle2, AlertTriangle, Info, X, XCircle } from 'lucide-react';
import { AnimatePresence, motion } from 'framer-motion';
import { useToastState } from '../../context/ToastContext';
import './ui.css';

const ICONS = {
  success: CheckCircle2,
  danger: XCircle,
  warning: AlertTriangle,
  info: Info,
};

export function ToastViewport() {
  const { toasts, dismissToast } = useToastState();

  return (
    <div className="cp-toast-stack" aria-live="polite" aria-label="Notifications">
      <AnimatePresence>
        {toasts.map((toast) => {
          const Icon = ICONS[toast.variant] || Info;
          return (
            <motion.div
              key={toast.id}
              initial={{ opacity: 0, y: 14, scale: 0.97 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 10, scale: 0.97 }}
              transition={{ duration: 0.2 }}
              className={`cp-toast cp-toast--${toast.variant}`}
              role="status"
            >
              <Icon size={18} aria-hidden="true" style={{ marginTop: 2, flexShrink: 0 }} />
              <div className="cp-toast__body">
                <div className="cp-toast__title">{toast.title}</div>
                {toast.description && <div className="cp-toast__desc">{toast.description}</div>}
              </div>
              <button
                type="button"
                className="cp-toast__close"
                onClick={() => dismissToast(toast.id)}
                aria-label="Dismiss notification"
              >
                <X size={16} />
              </button>
            </motion.div>
          );
        })}
      </AnimatePresence>
    </div>
  );
}
