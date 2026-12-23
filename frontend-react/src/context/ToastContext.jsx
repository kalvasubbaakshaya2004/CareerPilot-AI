import { createContext, useCallback, useContext, useMemo, useState } from 'react';

const ToastStateContext = createContext([]);
const ToastActionsContext = createContext(null);

let toastSeq = 0;

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);

  const dismissToast = useCallback((id) => {
    setToasts((prev) => prev.filter((item) => item.id !== id));
  }, []);

  const addToast = useCallback(
    ({ title, description = '', variant = 'info', duration = 4200 }) => {
      const id = ++toastSeq;
      setToasts((prev) => [...prev, { id, title, description, variant }]);
      if (duration > 0) {
        window.setTimeout(() => {
          dismissToast(id);
        }, duration);
      }
      return id;
    },
    [dismissToast]
  );

  const actions = useMemo(
    () => ({
      addToast,
      dismissToast,
      success: (title, description) => addToast({ title, description, variant: 'success' }),
      error: (title, description) => addToast({ title, description, variant: 'danger' }),
      info: (title, description) => addToast({ title, description, variant: 'info' }),
      warning: (title, description) => addToast({ title, description, variant: 'warning' }),
    }),
    [addToast, dismissToast]
  );

  return (
    <ToastActionsContext.Provider value={actions}>
      <ToastStateContext.Provider value={toasts}>{children}</ToastStateContext.Provider>
    </ToastActionsContext.Provider>
  );
}

export function useToast() {
  const actions = useContext(ToastActionsContext);
  if (!actions) {
    throw new Error('useToast must be used within a ToastProvider');
  }
  return actions;
}

export function useToastState() {
  const actions = useContext(ToastActionsContext);
  if (!actions) {
    throw new Error('useToastState must be used within a ToastProvider');
  }
  return {
    toasts: useContext(ToastStateContext),
    dismissToast: actions.dismissToast,
  };
}
