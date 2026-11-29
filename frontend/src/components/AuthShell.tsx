import { type ReactNode } from 'react';
import { Reveal } from './motion/Reveal';
import SplitText from './motion/SplitText';
import { TutorIcon } from './TutorIcon';

/** Sign-in and registration layout: the form, plus a welcome panel on wide screens. */
export function AuthShell({ children }: { children: ReactNode }) {
  return (
    <div className="grid items-center gap-10 lg:grid-cols-2 lg:py-6">
      <aside className="hidden self-stretch lg:block">
        <div className="relative flex h-full min-h-[28rem] flex-col justify-between overflow-hidden rounded-3xl bg-gradient-to-br from-teal-800 via-teal-900 to-slate-900 p-10 text-white">
          <span aria-hidden className="absolute -right-16 -top-16 h-56 w-56 rounded-full bg-amber-300/15" />
          <span aria-hidden className="absolute -bottom-20 -left-10 h-64 w-64 rounded-full bg-teal-300/10" />
          <TutorIcon className="relative h-24 w-24" />
          <div className="relative">
            <SplitText
              tag="p"
              text="Học Ngữ văn theo cách của em"
              className="text-balance text-3xl font-bold leading-snug"
              textAlign="left"
              splitType="words"
              trigger="load"
              delay={80}
              duration={0.7}
              from={{ opacity: 0, y: 22 }}
              to={{ opacity: 1, y: 0 }}
            />
            <p className="mt-4 max-w-sm text-sm leading-7 text-teal-50">
              Trợ giảng gợi mở từng bước để em tự đọc, tự nghĩ và tự viết.
            </p>
            <Reveal index={4}>
              <blockquote className="mt-8 border-l-2 border-amber-300 pl-4 text-sm italic leading-7 text-amber-50">
                Công cha như núi Thái Sơn,
                <br />
                Nghĩa mẹ như nước trong nguồn chảy ra.
                <footer className="mt-1 text-xs not-italic text-teal-200">Ca dao</footer>
              </blockquote>
            </Reveal>
          </div>
        </div>
      </aside>
      <div className="mx-auto w-full max-w-md">{children}</div>
    </div>
  );
}
