import { motion } from 'framer-motion';

export function PageTransition({ children, className = '' }) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0, y: -6 }}
      transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
      className={className}
    >
      {children}
    </motion.div>
  );
}

export function BrandMark({ size = 34 }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 40 40"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <rect width="40" height="40" rx="12" fill="#D86D4E" />
      <path
        d="M20 8L24.5 17.5L32 20L24.5 22.5L20 32L15.5 22.5L8 20L15.5 17.5L20 8Z"
        fill="#F8EBDD"
      />
      <circle cx="20" cy="20" r="3" fill="#493B36" />
    </svg>
  );
}
