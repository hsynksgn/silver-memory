/** Ürün işareti: eşleşme halkası + ad. */
export function Logo({ className = '' }: { className?: string }) {
  return (
    <p className={`flex items-center gap-2 font-display text-xl font-bold tracking-tight ${className}`}>
      <svg aria-hidden width="26" height="26" viewBox="0 0 26 26">
        <circle
          cx="13"
          cy="13"
          r="10"
          fill="none"
          stroke="currentColor"
          strokeOpacity="0.2"
          strokeWidth="4"
        />
        <path
          d="M13 3 A10 10 0 1 1 4.3 18"
          fill="none"
          stroke="#4fb3ff"
          strokeWidth="4"
          strokeLinecap="round"
        />
      </svg>
      AI-Hire
    </p>
  )
}
