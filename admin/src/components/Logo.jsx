/** Logo "FA" de Fahmi Accessoires (même dessin que l'icône de l'app Android). */
export default function Logo({ size = 40, title = "Fahmi Accessoires" }) {
  return (
    <svg width={size} height={size} viewBox="0 0 108 108" role="img" aria-label={title} className="logo">
      <rect width="108" height="108" rx="22" fill="#121212" />
      <g transform="translate(54 54) scale(0.9) translate(-54 -54)">
        <path d="M40 78 L56 30 L72 78" fill="none" stroke="#F2C200" strokeWidth="9" strokeLinejoin="miter" />
        <path d="M45 63 L67 63" stroke="#F2C200" strokeWidth="6" />
        <path d="M27 32.5 L55.2 32.5 L52.9 39.5 L24.7 39.5 Z" fill="#F2C200" />
        <path d="M30 47 L50.3 47 L48 54 L27.7 54 Z" fill="#F2C200" />
        <path d="M38 86 L74 86" stroke="#D32F2F" strokeWidth="3.5" />
      </g>
    </svg>
  );
}
