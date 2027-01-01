export type SceneState = 'idle' | 'focused' | 'submitting' | 'success';

interface StaticCompressionFallbackProps {
  state: SceneState;
}

export function StaticCompressionFallback({ state }: StaticCompressionFallbackProps) {
  const isMint = state === 'success';
  const beamColor = isMint ? '#2DE2C5' : '#5B52E8';

  return (
    <svg
      viewBox="0 0 420 220"
      className="scene-fallback-svg"
      role="img"
      aria-label="Long links compressed into a short link across an edge network"
    >
      <path
        d="M16 54 C 70 12, 105 140, 165 110 C 125 68, 70 175, 16 156"
        fill="none"
        stroke="#A9B2CC"
        strokeOpacity="0.45"
        strokeWidth="2"
        strokeDasharray="4 4"
      />
      <path
        d="M18 96 C 65 162, 115 44, 175 110"
        fill="none"
        stroke="#5B52E8"
        strokeOpacity="0.65"
        strokeWidth="2"
      />
      <circle cx="180" cy="110" r="7" fill={beamColor} />
      <line x1="186" y1="110" x2="262" y2="110" stroke={beamColor} strokeWidth="3" strokeLinecap="round" />
      <circle cx="332" cy="110" r="56" fill="none" stroke="#2A3352" strokeWidth="1.5" />
      <ellipse cx="332" cy="110" rx="28" ry="56" fill="none" stroke="#2A3352" strokeWidth="1.2" />
      <ellipse cx="332" cy="110" rx="56" ry="22" fill="none" stroke="#2A3352" strokeWidth="1.2" />
      <line x1="262" y1="110" x2="306" y2="76" stroke="#2DE2C5" strokeOpacity="0.7" strokeWidth="1.5" />
      <line x1="262" y1="110" x2="356" y2="92" stroke="#2DE2C5" strokeOpacity="0.7" strokeWidth="1.5" />
      <line x1="262" y1="110" x2="322" y2="148" stroke="#2DE2C5" strokeOpacity="0.7" strokeWidth="1.5" />
      <circle cx="306" cy="76" r="4" fill="#2DE2C5" />
      <circle cx="356" cy="92" r="4" fill="#2DE2C5" />
      <circle cx="322" cy="148" r="4" fill="#2DE2C5" />
    </svg>
  );
}
