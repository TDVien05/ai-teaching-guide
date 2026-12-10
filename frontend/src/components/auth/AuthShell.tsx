import { type ReactNode, useState } from 'react';
import { Link } from 'react-router';
import { Reveal } from '../motion/Reveal';
import SplitText from '../motion/SplitText';
import { TutorIcon } from '../common/TutorIcon';
import { Wordmark } from '../common/Wordmark';
import { FOLK_QUOTES, randomIndex } from './folkQuotes';
import { TutorMascot } from './TutorMascot';

/** Wall lamp above the form with a cone of theme-blue light falling onto it. Decorative and static. */
function Lamp() {
  return (
    <div aria-hidden className="pointer-events-none absolute inset-x-0 top-0 flex justify-center">
      <div className="relative h-[30rem] w-full max-w-[40rem]">
        <div className="absolute left-1/2 top-9 h-full w-full -translate-x-1/2 opacity-90 blur-2xl">
          <div
            className="h-full w-full"
            style={{
              clipPath: 'polygon(40% 0, 60% 0, 92% 100%, 8% 100%)',
              background: 'linear-gradient(to bottom, rgb(41 151 255 / 0.75), rgb(0 113 227 / 0.28) 55%, transparent 90%)',
            }}
          />
        </div>
        <div className="absolute left-1/2 top-6 h-40 w-80 -translate-x-1/2 rounded-full bg-accent-500/50 blur-3xl" />
        <svg viewBox="0 0 140 52" className="absolute left-1/2 top-0 w-36 -translate-x-1/2 drop-shadow-[0_6px_18px_rgba(41,151,255,0.9)]">
          <rect x="52" y="0" width="36" height="8" rx="2" fill="#243049" />
          <path d="M14 8 H126 L112 36 H28 Z" fill="#1b2740" stroke="#0b1220" strokeWidth="3" strokeLinejoin="round" />
          <rect x="26" y="36" width="88" height="7" rx="3.5" fill="#d6ecff" />
        </svg>
      </div>
    </div>
  );
}

/**
 * Sign-in and registration screen: full-bleed dark brand panel on the left, a frosted-glass form on the right
 * with a thin divider between them. On narrow screens only the form is shown.
 */
export function AuthShell({ children }: { children: ReactNode }) {
  // Picked once per page load, so the saying does not change while the student types.
  const [quoteIndex] = useState(() => randomIndex(FOLK_QUOTES.length));
  const quote = FOLK_QUOTES[quoteIndex]!;
  return (
    <div className="keep-light relative isolate flex min-h-dvh overflow-hidden bg-gray-950 text-white">
      <div aria-hidden className="hero-grid absolute inset-0 -z-10" />
      <span aria-hidden className="absolute -left-24 top-10 -z-10 h-80 w-80 rounded-full bg-accent-500/25 blur-3xl" />
      <span aria-hidden className="absolute -bottom-24 left-1/3 -z-10 h-72 w-72 rounded-full bg-[#bf5af2]/20 blur-3xl" />

      <aside className="hidden min-h-dvh flex-1 flex-col justify-between p-12 lg:flex">
        <Link to="/welcome" aria-label="AI Study Guide, trang giới thiệu" className="self-start">
          <Wordmark className="h-8 text-gray-100" />
        </Link>
        <div>
          <TutorMascot className="mb-6 h-auto w-full max-w-[22rem]" />
          <SplitText
            tag="p"
            text="Học Ngữ văn theo cách của em"
            className="max-w-md text-balance text-[44px] font-semibold leading-[1.1] tracking-[-0.03em]"
            textAlign="left"
            splitType="words"
            trigger="load"
            delay={80}
            duration={0.7}
            from={{ opacity: 0, y: 22 }}
            to={{ opacity: 1, y: 0 }}
          />
          <p className="mt-4 max-w-sm text-[17px] leading-7 text-gray-400">Trợ giảng gợi mở từng bước để em tự đọc, tự nghĩ và tự viết.</p>
          <Reveal index={4}>
            <blockquote className="mt-10 max-w-sm border-l-2 border-white/30 pl-4 text-sm italic leading-7 text-gray-300">
              {quote.lines.map((line, index) => (
                <span key={line}>
                  {index > 0 && <br />}
                  {line}
                </span>
              ))}
              <footer className="mt-1 text-xs not-italic text-gray-500">{quote.kind}</footer>
            </blockquote>
          </Reveal>
        </div>
      </aside>

      <div aria-hidden className="absolute inset-y-16 left-1/2 hidden w-px bg-white/60 lg:block" />

      <main id="main" className="relative flex min-h-dvh w-full items-center overflow-hidden justify-center p-5 sm:p-8 lg:w-1/2 lg:flex-none lg:bg-black/35 lg:backdrop-blur-sm">
        <Lamp />
        <div className="relative w-full max-w-sm">
          <Link to="/welcome" aria-label="AI Study Guide, trang giới thiệu" className="mb-6 flex items-center justify-center gap-2 lg:hidden">
            <TutorIcon className="h-9 w-9" />
            <Wordmark className="h-[22px] text-gray-100" />
          </Link>
          <TutorMascot className="mx-auto mb-4 h-32 w-auto lg:hidden" />
          <div className="rounded-[28px] border border-white/10 bg-white/[0.07] p-6 shadow-apple-lg backdrop-blur-2xl sm:p-8">{children}</div>
        </div>
      </main>
    </div>
  );
}
