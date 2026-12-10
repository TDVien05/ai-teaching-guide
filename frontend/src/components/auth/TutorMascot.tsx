/** Cartoon tutor robot reading a book. Static inline SVG: no network, no animation. */
export function TutorMascot({ className }: { className?: string }) {
  const ink = '#0b1220';
  return (
    <svg viewBox="0 0 400 360" role="img" aria-label="Trợ giảng robot đang đọc sách" className={className}>
      {/* soft backdrop */}
      <ellipse cx="200" cy="330" rx="130" ry="14" fill="#000" opacity="0.25" />
      <circle cx="200" cy="190" r="150" fill="#0071e3" opacity="0.18" />
      <circle cx="200" cy="190" r="108" fill="#2997ff" opacity="0.14" />

      {/* floating letters */}
      <g strokeLinejoin="round" stroke={ink} strokeWidth="4">
        <rect x="42" y="92" width="56" height="56" rx="16" fill="#ffcc00" transform="rotate(-12 70 120)" />
        <rect x="306" y="70" width="52" height="52" rx="15" fill="#34c759" transform="rotate(10 332 96)" />
        <rect x="318" y="206" width="46" height="46" rx="14" fill="#ff9f0a" transform="rotate(-8 341 229)" />
      </g>
      <g fontFamily="inherit" fontWeight="700" fill={ink} textAnchor="middle">
        <text x="70" y="132" fontSize="34" transform="rotate(-12 70 120)">A</text>
        <text x="332" y="112" fontSize="32" transform="rotate(10 332 96)">ă</text>
        <text x="341" y="244" fontSize="28" transform="rotate(-8 341 229)">ơ</text>
      </g>

      {/* sparkles */}
      <g fill="#ffd60a" stroke={ink} strokeWidth="3" strokeLinejoin="round">
        <path d="M110 48 l6 14 14 6 -14 6 -6 14 -6 -14 -14 -6 14 -6z" />
        <path d="M262 36 l4 10 10 4 -10 4 -4 10 -4 -10 -10 -4 10 -4z" />
        <path d="M60 232 l4 10 10 4 -10 4 -4 10 -4 -10 -10 -4 10 -4z" />
      </g>

      <g stroke={ink} strokeWidth="5" strokeLinejoin="round" strokeLinecap="round">
        {/* antenna */}
        <path d="M200 104 V76" fill="none" />
        <circle cx="200" cy="66" r="10" fill="#ff453a" />

        {/* ears */}
        <circle cx="112" cy="158" r="15" fill="#0071e3" />
        <circle cx="288" cy="158" r="15" fill="#0071e3" />

        {/* body */}
        <rect x="142" y="212" width="116" height="96" rx="30" fill="#f2f6ff" />
        <circle cx="200" cy="244" r="9" fill="#ffcc00" />

        {/* head */}
        <rect x="118" y="100" width="164" height="118" rx="44" fill="#f2f6ff" />
        <rect x="138" y="120" width="124" height="76" rx="30" fill={ink} />
      </g>

      {/* face */}
      <ellipse cx="172" cy="152" rx="13" ry="16" fill="#5ac8fa" />
      <ellipse cx="228" cy="152" rx="13" ry="16" fill="#5ac8fa" />
      <circle cx="177" cy="146" r="5" fill="#fff" />
      <circle cx="233" cy="146" r="5" fill="#fff" />
      <path d="M184 172 q16 16 32 0" fill="none" stroke="#5ac8fa" strokeWidth="5" strokeLinecap="round" />
      <circle cx="152" cy="174" r="7" fill="#ff6b81" opacity="0.8" />
      <circle cx="248" cy="174" r="7" fill="#ff6b81" opacity="0.8" />

      {/* open book */}
      <g stroke={ink} strokeWidth="5" strokeLinejoin="round" strokeLinecap="round">
        <path d="M88 262 Q144 244 200 270 Q256 244 312 262 V326 Q256 308 200 332 Q144 308 88 326 Z" fill="#0071e3" />
        <path d="M98 262 Q146 248 200 272 V322 Q146 300 98 316 Z" fill="#ffffff" />
        <path d="M302 262 Q254 248 200 272 V322 Q254 300 302 316 Z" fill="#ffffff" />
        <path d="M200 272 V322" fill="none" />
      </g>
      <g stroke="#9bb4d6" strokeWidth="4" strokeLinecap="round" fill="none">
        <path d="M116 276 Q146 268 178 284" />
        <path d="M116 292 Q146 284 178 300" />
        <path d="M222 284 Q254 268 284 276" />
        <path d="M222 300 Q254 284 284 292" />
      </g>

      {/* arms and hands holding the book */}
      <g stroke={ink} strokeWidth="5" strokeLinecap="round" strokeLinejoin="round">
        <path d="M144 240 Q112 252 108 276" fill="none" />
        <path d="M256 240 Q288 252 292 276" fill="none" />
        <circle cx="106" cy="282" r="14" fill="#f2f6ff" />
        <circle cx="294" cy="282" r="14" fill="#f2f6ff" />
      </g>
    </svg>
  );
}
