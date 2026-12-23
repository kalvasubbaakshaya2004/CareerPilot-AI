import { motion, useReducedMotion } from 'framer-motion';

/**
 * Custom warm editorial illustration of a person at a cozy desk
 * with a laptop, career books, study notes, coffee mug, and AI insight cards.
 */
export function HeroWorkspaceIllustration() {
  const prefersReduced = useReducedMotion();

  const floatAnim = (delay = 0, yOffset = 6) =>
    prefersReduced
      ? {}
      : {
          animate: { y: [0, -yOffset, 0] },
          transition: { duration: 4.5, repeat: Infinity, ease: 'easeInOut', delay },
        };

  return (
    <svg
      viewBox="0 0 560 440"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      role="img"
      aria-label="Illustration of a professional planning their career at a warm workspace with a laptop, books, and AI guidance cards"
      style={{ width: '100%', height: 'auto', display: 'block' }}
    >
      {/* Layered Warm Editorial Backdrop */}
      <circle cx="290" cy="215" r="185" fill="#F1D8C7" />
      <path
        d="M84 316C64 252 92 162 162 126C232 90 318 118 370 100C424 82 486 128 494 202C502 276 446 346 364 358C282 370 104 380 84 316Z"
        fill="#E8DDF0"
        opacity="0.72"
      />
      <ellipse cx="280" cy="366" rx="220" ry="22" fill="#493B36" opacity="0.1" />

      {/* Window / Framed Wall Accent */}
      <rect x="116" y="64" width="112" height="132" rx="16" fill="#FFF9F3" stroke="#493B36" strokeWidth="2.5" />
      <line x1="172" y1="64" x2="172" y2="196" stroke="#493B36" strokeWidth="2" opacity="0.25" />
      <line x1="116" y1="130" x2="228" y2="130" stroke="#493B36" strokeWidth="2" opacity="0.25" />
      <circle cx="196" cy="96" r="16" fill="#F1D8C7" />
      <path d="M126 184C144 162 164 156 184 170C198 160 210 166 218 184H126Z" fill="#DDE8D6" />

      {/* Floating Career Cards */}
      <motion.g {...floatAnim(0, 7)}>
        <rect
          x="356"
          y="54"
          width="164"
          height="74"
          rx="16"
          fill="#FFF9F3"
          stroke="#493B36"
          strokeWidth="2.5"
        />
        <circle cx="384" cy="91" r="15" fill="#DDE8D6" />
        <path d="M378 91L382 95L391 86" stroke="#493B36" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
        <rect x="408" y="76" width="88" height="10" rx="5" fill="#493B36" />
        <rect x="408" y="95" width="64" height="8" rx="4" fill="#D86D4E" opacity="0.75" />
      </motion.g>

      <motion.g {...floatAnim(1.1, 6)}>
        <rect
          x="38"
          y="214"
          width="148"
          height="68"
          rx="16"
          fill="#FFF9F3"
          stroke="#493B36"
          strokeWidth="2.5"
        />
        <rect x="54" y="232" width="54" height="18" rx="9" fill="#E8DDF0" />
        <rect x="62" y="238" width="38" height="6" rx="3" fill="#493B36" />
        <rect x="54" y="258" width="114" height="8" rx="4" fill="#493B36" opacity="0.28" />
        <rect x="54" y="258" width="84" height="8" rx="4" fill="#D86D4E" />
      </motion.g>

      {/* Potted Plant on Desk Right */}
      <path d="M446 318L452 348H480L486 318H446Z" fill="#D86D4E" stroke="#493B36" strokeWidth="2.5" strokeLinejoin="round" />
      <path d="M466 318C466 292 446 276 438 282C434 294 446 310 466 318Z" fill="#DDE8D6" stroke="#493B36" strokeWidth="2.2" />
      <path d="M466 318C466 284 486 268 494 276C498 288 486 308 466 318Z" fill="#DDE8D6" stroke="#493B36" strokeWidth="2.2" />
      <path d="M466 318C465 282 465 256 466 250C474 260 476 290 466 318Z" fill="#C7DBBE" stroke="#493B36" strokeWidth="2.2" />

      {/* Stack of Career Books on Desk Left */}
      <rect x="98" y="328" width="90" height="20" rx="5" fill="#D86D4E" stroke="#493B36" strokeWidth="2.5" />
      <rect x="108" y="310" width="76" height="18" rx="5" fill="#DDE8D6" stroke="#493B36" strokeWidth="2.5" />
      <rect x="116" y="294" width="62" height="16" rx="5" fill="#E8DDF0" stroke="#493B36" strokeWidth="2.5" />

      {/* Person at Desk */}
      {/* Chair Back */}
      <rect x="228" y="220" width="84" height="84" rx="22" fill="#E8DDF0" stroke="#493B36" strokeWidth="2.5" />
      {/* Torso / Terracotta Sweater */}
      <path
        d="M214 344C214 290 236 258 272 258C308 258 330 290 330 344H214Z"
        fill="#D86D4E"
        stroke="#493B36"
        strokeWidth="2.5"
      />
      {/* Collar */}
      <path d="M254 260C262 272 282 272 290 260" fill="#F8EBDD" stroke="#493B36" strokeWidth="2.2" />
      {/* Neck & Head */}
      <rect x="261" y="232" width="22" height="28" rx="10" fill="#F1D8C7" stroke="#493B36" strokeWidth="2.5" />
      <circle cx="272" cy="208" r="32" fill="#F1D8C7" stroke="#493B36" strokeWidth="2.5" />
      {/* Hair */}
      <path
        d="M238 206C236 178 256 164 276 166C296 168 308 184 304 206C296 192 284 186 270 188C258 190 246 196 238 206Z"
        fill="#493B36"
      />
      <circle cx="262" cy="209" r="2.6" fill="#493B36" />
      <circle cx="283" cy="209" r="2.6" fill="#493B36" />
      <path d="M266 220C270 224 276 224 280 220" stroke="#493B36" strokeWidth="2.2" strokeLinecap="round" />

      {/* Arms reaching toward laptop */}
      <path
        d="M224 294C214 316 226 334 248 336"
        stroke="#493B36"
        strokeWidth="2.5"
        strokeLinecap="round"
        fill="none"
      />
      <path
        d="M320 294C330 316 318 334 296 336"
        stroke="#493B36"
        strokeWidth="2.5"
        strokeLinecap="round"
        fill="none"
      />

      {/* Laptop */}
      <path
        d="M228 286H320L328 344H220L228 286Z"
        fill="#FFF9F3"
        stroke="#493B36"
        strokeWidth="2.5"
        strokeLinejoin="round"
      />
      <rect x="206" y="344" width="136" height="8" rx="4" fill="#493B36" />
      <circle cx="274" cy="316" r="7" fill="#D86D4E" />

      {/* Coffee Mug with Steam */}
      <rect x="370" y="320" width="28" height="28" rx="6" fill="#FFF9F3" stroke="#493B36" strokeWidth="2.5" />
      <path d="M398 326C406 326 406 340 398 340" stroke="#493B36" strokeWidth="2.5" strokeLinecap="round" />
      <motion.path
        d="M379 312C379 304 385 304 385 296"
        stroke="#D86D4E"
        strokeWidth="2.2"
        strokeLinecap="round"
        {...floatAnim(0.4, 3)}
      />

      {/* Warm Desk Surface */}
      <rect x="64" y="348" width="436" height="16" rx="8" fill="#493B36" />
    </svg>
  );
}
