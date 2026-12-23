/**
 * Editorial career growth illustration used in the How It Works & Onboarding sections.
 */
export function CareerGrowthIllustration() {
  return (
    <svg
      viewBox="0 0 460 320"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      role="img"
      aria-label="Illustration of ascending career milestones, skills badges, and readiness chart"
      style={{ width: '100%', height: 'auto', display: 'block' }}
    >
      <rect x="18" y="20" width="424" height="280" rx="28" fill="#FFF9F3" stroke="#493B36" strokeWidth="2.5" />
      <circle cx="358" cy="94" r="68" fill="#F1D8C7" />
      <circle cx="118" cy="224" r="56" fill="#E8DDF0" opacity="0.85" />

      {/* Step Blocks */}
      <rect x="64" y="208" width="76" height="58" rx="14" fill="#DDE8D6" stroke="#493B36" strokeWidth="2.5" />
      <rect x="156" y="164" width="76" height="102" rx="14" fill="#F1D8C7" stroke="#493B36" strokeWidth="2.5" />
      <rect x="248" y="118" width="76" height="148" rx="14" fill="#E8DDF0" stroke="#493B36" strokeWidth="2.5" />
      <rect x="340" y="72" width="66" height="194" rx="14" fill="#D86D4E" stroke="#493B36" strokeWidth="2.5" />

      {/* Ascending Path Line */}
      <path
        d="M102 184L194 138L286 92L372 48"
        stroke="#493B36"
        strokeWidth="3"
        strokeLinecap="round"
        strokeDasharray="6 6"
      />
      <circle cx="102" cy="184" r="9" fill="#FFF9F3" stroke="#493B36" strokeWidth="2.5" />
      <circle cx="194" cy="138" r="9" fill="#FFF9F3" stroke="#493B36" strokeWidth="2.5" />
      <circle cx="286" cy="92" r="9" fill="#FFF9F3" stroke="#493B36" strokeWidth="2.5" />
      <circle cx="372" cy="48" r="12" fill="#DDE8D6" stroke="#493B36" strokeWidth="2.5" />
      <path d="M367 48L371 52L378 44" stroke="#493B36" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />

      {/* Decorative Milestone Labels */}
      <rect x="78" y="226" width="48" height="8" rx="4" fill="#493B36" opacity="0.65" />
      <rect x="170" y="182" width="48" height="8" rx="4" fill="#493B36" opacity="0.65" />
      <rect x="262" y="136" width="48" height="8" rx="4" fill="#493B36" opacity="0.65" />
      <rect x="352" y="92" width="42" height="8" rx="4" fill="#FFF9F3" />
    </svg>
  );
}
