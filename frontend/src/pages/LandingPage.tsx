import {
  ArrowRight,
  BarChart3,
  BookOpenCheck,
  ChevronRight,
  FileUp,
  GraduationCap,
  LockKeyhole,
  MessageCircleQuestion,
  PenOff,
  Quote,
  Route,
  Sparkles,
} from 'lucide-react';
import { ChartColumn, ListChecks as ListChecksIcon, MessageCircleQuestion as MessageCircleQuestionIcon, Minus, Plus } from 'lucide';
import { type ReactNode, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import { Link } from 'react-router';
import { ROLE_HOME } from '../app/roles';
import { MorphingIcon } from '../components/motion/MorphingIcon';
import { collapseFaq, expandFaq, useLandingMotion, useTabMotion } from '../components/motion/useLandingMotion';
import { useSmoothScroll } from '../components/motion/useSmoothScroll';
import { TutorIcon } from '../components/TutorIcon';
import { Wordmark } from '../components/Wordmark';
import { buttonVariants } from '../components/ui';
import { useMe } from '../features/auth/api';
import { cn } from '../lib/utils';

function Section({ id, className, children }: { id?: string; className?: string; children: ReactNode }) {
  return (
    <section id={id} data-reveal className={cn('scroll-mt-20', className)}>
      {children}
    </section>
  );
}

function SectionHeading({ eyebrow, title, children, dark = false }: { eyebrow: string; title: string; children?: ReactNode; dark?: boolean }) {
  return (
    <div className="mx-auto max-w-2xl text-center">
      <p className={cn('text-[13px] font-semibold uppercase tracking-[0.08em]', dark ? 'text-accent-500' : 'text-accent-800')}>{eyebrow}</p>
      <h2 className={cn('mt-3 text-balance text-[32px] font-semibold leading-[1.1] tracking-[-0.03em] sm:text-[44px]', dark ? 'text-white' : 'text-gray-900')}>{title}</h2>
      {children && <p className={cn('mt-4 text-pretty text-[17px] leading-7', dark ? 'text-gray-400' : 'text-gray-600')}>{children}</p>}
    </div>
  );
}

const NAV_LINKS = [
  { href: '#tinh-nang', label: 'Tính năng' },
  { href: '#cach-hoc', label: 'Cách học' },
  { href: '#hoi-dap', label: 'Hỏi đáp' },
];

function LandingNav({ signedIn, home }: { signedIn: boolean; home: string }) {
  return (
    <header className="glass-dark fixed inset-x-0 top-0 z-40 border-b border-white/10">
      <nav aria-label="Điều hướng trang giới thiệu" className="mx-auto flex h-14 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
        <Link to="/welcome" className="flex items-center gap-2 text-white">
          <Wordmark className="h-[20px] text-accent-500" />
        </Link>
        <ul className="hidden items-center gap-7 text-[13px] text-gray-300 md:flex">
          {NAV_LINKS.map((link) => (
            <li key={link.href}>
              <a href={link.href} className="transition duration-200 ease-apple hover:text-white">{link.label}</a>
            </li>
          ))}
          <li>
            <Link to="/privacy" className="transition duration-200 ease-apple hover:text-white">Quyền riêng tư</Link>
          </li>
        </ul>
        <div className="flex items-center gap-2">
          {signedIn ? (
            <Link to={home} className={buttonVariants({ variant: 'inverse', size: 'sm' })}>Vào lớp học</Link>
          ) : (
            <>
              <Link to="/login" className="hidden rounded-full px-3.5 py-1.5 text-[13px] font-medium text-gray-300 transition hover:text-white sm:block">Đăng nhập</Link>
              <Link to="/register" className={buttonVariants({ variant: 'inverse', size: 'sm' })}>Bắt đầu</Link>
            </>
          )}
        </div>
      </nav>
    </header>
  );
}

/** A static picture of the tutor at work. It shows the product's rule: guide one step at a time, never hand over the answer. */
function ChatPreview() {
  return (
    <div className="relative mx-auto mt-16 w-full max-w-3xl">
      <div aria-hidden className="absolute -inset-x-10 -top-10 bottom-0 rounded-[48px] bg-accent-700/25 blur-3xl" />
      <figure className="relative overflow-hidden rounded-[28px] border border-white/10 bg-white/[0.04] shadow-apple-lg backdrop-blur-2xl">
        <div className="flex items-center gap-2 border-b border-white/10 px-5 py-3">
          <span aria-hidden className="h-3 w-3 rounded-full bg-[#ff5f57]" />
          <span aria-hidden className="h-3 w-3 rounded-full bg-[#febc2e]" />
          <span aria-hidden className="h-3 w-3 rounded-full bg-[#28c840]" />
          <figcaption className="ml-3 text-[13px] font-medium text-gray-400">Trợ giảng Ngữ văn · ví dụ minh hoạ</figcaption>
        </div>
        <div className="space-y-4 px-5 py-6 text-left text-[15px] leading-6 sm:px-8">
          <div className="flex justify-end">
            <p className="max-w-[80%] rounded-[22px] rounded-br-md bg-accent-700 px-4 py-2.5 text-white">
              Câu “Công cha như núi Thái Sơn” dùng biện pháp tu từ gì ạ? Em chưa nhận ra.
            </p>
          </div>
          <div className="flex items-start gap-3">
            <TutorIcon className="mt-1 h-8 w-8" />
            <div className="max-w-[85%] rounded-[22px] rounded-bl-md bg-white/10 px-4 py-3 text-gray-100">
              <p className="mb-1 text-xs font-semibold uppercase tracking-[0.06em] text-accent-500">Bước 1/3</p>
              <p>Mình cùng tìm nhé. Trong câu có một từ đang nối “công cha” với “núi Thái Sơn”. Em thử tìm từ đó xem. Nó gợi em nghĩ đến biện pháp nào?</p>
            </div>
          </div>
          <div className="flex justify-end">
            <p className="max-w-[80%] rounded-[22px] rounded-br-md bg-accent-700 px-4 py-2.5 text-white">Là từ “như” ạ! Vậy là…</p>
          </div>
        </div>
      </figure>
    </div>
  );
}

function Hero({ signedIn, home }: { signedIn: boolean; home: string }) {
  return (
    <section className="relative overflow-hidden bg-black pb-24 pt-32 text-center sm:pt-40">
      <div aria-hidden className="hero-grid absolute inset-0" />
      {/* A few lit grid cells, as quiet texture. Static. */}
      <div aria-hidden className="absolute inset-0 hidden sm:block">
        <span className="absolute left-[12%] top-[22%] h-16 w-16 bg-white/[0.035]" />
        <span className="absolute right-[16%] top-[30%] h-16 w-16 bg-white/[0.035]" />
        <span className="absolute left-[22%] top-[58%] h-16 w-16 bg-white/[0.025]" />
        <span className="absolute right-[24%] top-[64%] h-16 w-16 bg-white/[0.025]" />
      </div>
      <div aria-hidden data-parallax="160" className="absolute left-1/2 top-24 h-80 w-[46rem] -translate-x-1/2 rounded-full bg-accent-700/20 blur-[120px]" />

      <div className="relative mx-auto max-w-5xl px-4 sm:px-6">
        <div data-hero-copy>
        <Link
          to={signedIn ? home : '/register'}
          data-hero-in
          className="inline-flex items-center gap-2 rounded-full border border-white/10 bg-white/[0.06] py-1.5 pl-2 pr-3 text-[13px] text-gray-300 backdrop-blur transition duration-200 ease-apple hover:border-white/20 hover:text-white"
        >
          <span className="flex h-5 w-5 items-center justify-center rounded-full bg-accent-700 text-white">
            <Sparkles aria-hidden className="h-3 w-3" />
          </span>
          <span className="sm:hidden">Gợi mở từng bước · lớp 6–9</span>
          <span className="hidden sm:inline">Trợ giảng gợi mở từng bước cho học sinh lớp 6–9</span>
          <ChevronRight aria-hidden className="h-3.5 w-3.5" />
        </Link>

        <h1 className="mt-8 text-balance text-[40px] font-semibold leading-[1.08] tracking-[-0.045em] sm:text-[72px] lg:text-[88px]">
          <span data-hero-line className="text-hero inline-block">Học Ngữ văn</span>
          <br />
          <span data-hero-line className="relative inline-block">
            <span className="text-hero">theo cách của em</span>
            <svg aria-hidden viewBox="0 0 600 40" preserveAspectRatio="none" className="absolute -bottom-3 left-0 h-5 w-full sm:-bottom-4 sm:h-7">
              <path
                d="M4 28 C 120 8, 260 6, 380 18 S 560 34, 596 12"
                pathLength={1}
                fill="none"
                stroke="url(#hero-stroke)"
                strokeWidth={5}
                strokeLinecap="round"
                data-hero-underline
              />
              <defs>
                <linearGradient id="hero-stroke" x1="0" x2="1" y1="0" y2="0">
                  <stop offset="0%" stopColor="#2997ff" />
                  <stop offset="100%" stopColor="#bf5af2" />
                </linearGradient>
              </defs>
            </svg>
          </span>
        </h1>

        <p data-hero-in className="mx-auto mt-10 max-w-2xl text-pretty text-[17px] leading-7 text-gray-400 sm:text-[21px] sm:leading-8">
          Trợ giảng AI đặt câu hỏi gợi mở, chia bài thành từng bước nhỏ và chờ em tự nghĩ. Không có bài văn mẫu, không làm hộ.
        </p>

        <div data-hero-in className="mt-9 flex flex-col items-center justify-center gap-3 sm:flex-row">
          {signedIn ? (
            <Link to={home} className={buttonVariants({ variant: 'inverse', className: 'w-56' })}>Vào lớp học <ArrowRight aria-hidden className="h-4 w-4" /></Link>
          ) : (
            <>
              <Link to="/register" className={buttonVariants({ variant: 'inverse', className: 'w-48' })}>Bắt đầu học</Link>
              <Link to="/login" className={buttonVariants({ className: 'w-48' })}>Đăng nhập</Link>
            </>
          )}
        </div>

        <p data-hero-in className="mx-auto mt-6 inline-flex max-w-full items-center gap-3 rounded-2xl border border-white/10 bg-white/[0.04] px-4 py-2.5 text-left text-[14px] text-gray-300">
          <Quote aria-hidden className="h-4 w-4 shrink-0 text-accent-500" />
          <span className="truncate">Công cha như núi Thái Sơn, nghĩa mẹ như nước trong nguồn chảy ra.</span>
          <span className="hidden shrink-0 text-xs text-gray-500 sm:inline">Ca dao</span>
        </p>

        </div>

        <div data-hero-media>
          <div data-hero-in>
            <ChatPreview />
          </div>
        </div>
      </div>
    </section>
  );
}

function GradeStrip() {
  return (
    <div className="border-y border-white/10 bg-black">
      <div className="mx-auto flex max-w-6xl flex-col items-center gap-4 px-4 py-8 sm:flex-row sm:justify-between sm:px-6">
        <p className="text-[13px] text-gray-500">Dành riêng cho môn Ngữ văn THCS</p>
        <ul className="flex flex-wrap items-center justify-center gap-x-10 gap-y-3">
          {[6, 7, 8, 9].map((grade) => (
            <li key={grade} className="flex items-center gap-2 text-[17px] font-semibold tracking-tight text-gray-300">
              <GraduationCap aria-hidden className="h-5 w-5 text-gray-500" /> Lớp {grade}
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

const FEATURES = [
  { icon: MessageCircleQuestion, title: 'Câu hỏi gợi mở', text: 'Trợ giảng hỏi lại, gợi ý dần dần để em tự tìm ra ý, thay vì đưa sẵn đáp án.' },
  { icon: Route, title: 'Lộ trình từng bước', text: 'Mỗi đề bài được chia thành các bước nhỏ. Em làm xong bước này rồi mới sang bước sau.' },
  { icon: FileUp, title: 'Tải đề bằng ảnh hoặc PDF', text: 'Chụp đề trong sách hoặc tải tệp PDF. Em kiểm tra lại nội dung trước khi bắt đầu.' },
  { icon: BarChart3, title: 'Thống kê học tập', text: 'Xem số bài đã thêm, số bước em tự hoàn thành, số lần xin gợi ý và số ngày học gần đây.' },
  { icon: PenOff, title: 'Không viết bài hộ', text: 'Không có đoạn văn hay bài văn mẫu để chép. Trợ giảng chỉ giúp em tự viết.' },
  { icon: LockKeyhole, title: 'Tôn trọng quyền riêng tư', text: 'Lịch sử trò chuyện chung được lưu trên trình duyệt của em. Xem chi tiết ở trang Quyền riêng tư.' },
];

function Features() {
  return (
    <Section id="tinh-nang" className="bg-gray-100 py-24 sm:py-32">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <SectionHeading eyebrow="Tính năng" title="Mọi thứ em cần để tự học Ngữ văn">
          Từ đọc hiểu đến tập làm văn, trợ giảng đồng hành cùng em ở từng bước, theo đúng nhịp của em.
        </SectionHeading>
        <ul className="mt-16 grid gap-px overflow-hidden rounded-[28px] border border-hairline bg-[rgb(0_0_0/0.08)] shadow-apple sm:grid-cols-2 lg:grid-cols-3">
          {FEATURES.map(({ icon: Icon, title, text }) => (
            <li key={title} data-reveal-item className="group bg-white p-8 transition-colors duration-300 ease-apple hover:bg-gray-50">
              <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-accent-700/10 text-accent-700 transition duration-300 ease-apple group-hover:scale-105 group-hover:bg-accent-700 group-hover:text-white">
                <Icon aria-hidden className="h-5 w-5" />
              </span>
              <h3 className="mt-5 text-[19px] font-semibold tracking-tight text-gray-900">{title}</h3>
              <p className="mt-2 text-[15px] leading-6 text-gray-600">{text}</p>
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}

const STEPS = [
  {
    key: 'hoi',
    label: 'Đặt câu hỏi',
    image: '/landing/chat.webp',
    alt: 'Màn hình trò chuyện: trợ giảng gợi mở từng bước về biện pháp so sánh trong bài ca dao.',
    icon: MessageCircleQuestionIcon,
    title: 'Hỏi bất cứ điều gì về bài Ngữ văn',
    text: 'Em gõ câu hỏi như đang nói chuyện với thầy cô: một từ khó, một biện pháp tu từ, hay cách mở bài. Trợ giảng sẽ hỏi lại để hiểu em đang vướng ở đâu.',
    points: ['Trò chuyện ngay, không cần tải đề', 'Lịch sử được giữ lại để em xem lại', 'Câu trả lời bằng tiếng Việt, xưng hô thân thiện'],
  },
  {
    key: 'buoc',
    label: 'Làm theo từng bước',
    image: '/landing/roadmap.webp',
    alt: 'Màn hình lộ trình bài tập: mục tiêu, thanh tiến độ và các bước em tự đánh dấu hoàn thành.',
    icon: ListChecksIcon,
    title: 'Mỗi bài là một lộ trình nhỏ',
    text: 'Em thêm đề bài, kiểm tra lại nội dung, rồi trợ giảng chia bài thành các bước. Ở mỗi bước, em tự làm và nhận gợi ý khi cần.',
    points: ['Đề bài nhập bằng chữ, ảnh hoặc PDF', 'Xin gợi ý khi cần, không có đáp án sẵn', 'Em tự đánh dấu khi xong một bước'],
  },
  {
    key: 'tien-do',
    label: 'Theo dõi tiến độ',
    image: '/landing/stats.webp',
    alt: 'Màn hình thống kê học tập: số bài, số bước đã hoàn thành, số lần xin gợi ý và số ngày học.',
    icon: ChartColumn,
    title: 'Thấy rõ mình đã đi được bao xa',
    text: 'Trang thống kê cho em biết em đã thêm bao nhiêu bài, tự hoàn thành bao nhiêu bước và học bao nhiêu ngày trong 30 ngày qua.',
    points: ['Thanh tiến độ cho từng lộ trình', 'Số bước em tự hoàn thành', 'Số ngày học trong 30 ngày qua'],
  },
];

function HowItWorks() {
  const [active, setActive] = useState(0);
  const step = STEPS[active];
  const tabsRef = useRef<HTMLDivElement>(null);
  const shotsRef = useRef<HTMLDivElement>(null);
  const copyRef = useRef<HTMLDivElement>(null);
  useTabMotion(tabsRef, shotsRef, copyRef, active);
  return (
    <Section id="cach-hoc" className="bg-white py-24 sm:py-32">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <SectionHeading eyebrow="Cách học" title="Ba bước, theo nhịp của em" />
        <div ref={tabsRef} role="tablist" aria-label="Các bước học" className="relative mx-auto mt-12 flex w-fit max-w-full gap-1 overflow-x-auto rounded-full bg-fill p-1">
          {/* The white pill slides between tabs with GSAP; without motion it simply jumps. */}
          <span aria-hidden data-tab-indicator className="absolute inset-y-1 left-0 rounded-full bg-white shadow-apple" />
          {STEPS.map((item, index) => (
            <button
              key={item.key}
              id={`tab-${item.key}`}
              type="button"
              role="tab"
              aria-selected={index === active}
              aria-controls={`panel-${item.key}`}
              onClick={() => setActive(index)}
              className={cn(
                'relative whitespace-nowrap rounded-full px-4 py-2 text-[14px] font-medium transition-colors duration-300 ease-apple sm:px-5',
                index === active ? 'text-gray-900' : 'text-gray-600 hover:text-gray-900',
              )}
            >
              {item.label}
            </button>
          ))}
        </div>
        <div
          id={`panel-${step.key}`}
          role="tabpanel"
          aria-labelledby={`tab-${step.key}`}
          className="mt-10 grid items-center gap-10 rounded-[28px] bg-gray-100 p-5 sm:p-8 lg:grid-cols-[1.25fr_1fr] lg:gap-12 lg:p-10"
        >
          {/* Real screens of the app, captured with sample data. All three stay mounted so switching tabs cross-fades. */}
          <div className="relative overflow-hidden rounded-[24px] bg-gradient-to-b from-gray-950 to-gray-900 p-4 shadow-apple-lg sm:p-8">
            <div aria-hidden className="absolute left-1/2 top-1/3 h-56 w-[80%] -translate-x-1/2 rounded-full bg-accent-700/30 blur-[90px]" />
            <figure className="relative overflow-hidden rounded-xl border border-white/10 bg-white shadow-[0_30px_80px_-20px_rgb(0_0_0/0.8)]">
              <div className="flex items-center gap-1.5 border-b border-hairline bg-gray-100 px-3 py-2">
                <span aria-hidden className="h-2.5 w-2.5 rounded-full bg-[#ff5f57]" />
                <span aria-hidden className="h-2.5 w-2.5 rounded-full bg-[#febc2e]" />
                <span aria-hidden className="h-2.5 w-2.5 rounded-full bg-[#28c840]" />
                <figcaption className="mx-auto pr-10 text-[11px] font-medium text-gray-500">{step.label}</figcaption>
              </div>
              <div ref={shotsRef} className="relative aspect-[760/640]">
                {STEPS.map((item, index) => (
                  <img
                    key={item.key}
                    src={item.image}
                    alt={index === active ? item.alt : ''}
                    aria-hidden={index !== active || undefined}
                    width={760}
                    height={640}
                    loading={index === 0 ? 'eager' : 'lazy'}
                    className={cn(
                      'absolute inset-0 h-full w-full object-cover object-left-top',
                      index === active ? 'opacity-100' : 'opacity-0',
                    )}
                  />
                ))}
              </div>
            </figure>
          </div>
          <div>
            <span className="flex h-12 w-12 items-center justify-center rounded-[16px] bg-accent-700 text-white shadow-[0_14px_36px_-10px_rgb(0_113_227/0.7)]">
              <MorphingIcon icon={step.icon} size={24} spring="bouncy" />
            </span>
            <div ref={copyRef}>
            <p className="mt-5 text-[13px] font-semibold uppercase tracking-[0.08em] text-accent-800">Bước {active + 1}</p>
            <h3 className="mt-2 text-[28px] font-semibold leading-tight tracking-[-0.03em] text-gray-900">{step.title}</h3>
            <p className="mt-4 text-[17px] leading-7 text-gray-600">{step.text}</p>
            <ul className="mt-6 space-y-3">
              {step.points.map((point) => (
                <li key={point} data-step-point className="flex items-start gap-3 text-[15px] text-gray-800">
                  <BookOpenCheck aria-hidden className="mt-0.5 h-5 w-5 shrink-0 text-accent-700" /> {point}
                </li>
              ))}
            </ul>
            </div>
          </div>
        </div>
      </div>
    </Section>
  );
}

const PRINCIPLES: { value?: number; text?: string; label: string; note: string }[] = [
  { value: 4, label: 'khối lớp', note: 'Từ lớp 6 đến lớp 9' },
  { value: 1, label: 'môn học', note: 'Chỉ Ngữ văn, để làm thật tốt một việc' },
  { value: 0, label: 'bài văn mẫu', note: 'Em tự viết, trợ giảng chỉ gợi ý' },
  { text: '1/N', label: 'mỗi lượt một bước', note: 'Chờ em trả lời rồi mới gợi ý tiếp' },
];

function Principles() {
  return (
    <Section className="bg-black py-24 sm:py-32">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <SectionHeading eyebrow="Nguyên tắc" title="Những con số nói lên cách chúng tôi dạy" dark>
          Trợ giảng được xây dựng để em hiểu bài, không phải để làm bài thay em.
        </SectionHeading>
        <ul className="mt-16 grid gap-px overflow-hidden rounded-[28px] border border-white/10 bg-white/10 sm:grid-cols-2 lg:grid-cols-4">
          {PRINCIPLES.map((item) => (
            <li key={item.label} data-reveal-item className="bg-black p-8">
              <p className="text-[56px] font-semibold leading-none tracking-[-0.04em] text-white">
                {item.value !== undefined ? (
                  <>
                    <span aria-hidden="true" data-count={item.value}>{item.value}</span>
                    <span className="sr-only">{item.value}</span>
                  </>
                ) : (
                  item.text
                )}
              </p>
              <p className="mt-3 text-[17px] font-semibold text-gray-200">{item.label}</p>
              <p className="mt-1 text-[14px] leading-6 text-gray-500">{item.note}</p>
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}

const FAQ = [
  { q: 'Trợ giảng có viết bài văn hộ em không?', a: 'Không. Trợ giảng không viết đoạn văn hay bài văn để chép, cũng không chấm điểm hay sửa lại bài của em. Trợ giảng chỉ đặt câu hỏi và gợi ý để em tự viết.' },
  { q: 'Em hỏi được những môn nào?', a: 'Chỉ môn Ngữ văn lớp 6 đến lớp 9: đọc hiểu, tiếng Việt và tập làm văn. Với câu hỏi môn khác, trợ giảng sẽ nhẹ nhàng từ chối.' },
  { q: 'Em có thể tải đề bài lên không?', a: 'Có. Em nhập đề bằng chữ hoặc tải ảnh, tệp PDF. Em kiểm tra lại nội dung đề rồi mới bắt đầu lộ trình.' },
  { q: 'Nếu trợ giảng nói sai thì sao?', a: 'AI có thể mắc lỗi. Em hãy đối chiếu với sách giáo khoa và hỏi lại thầy cô khi chưa chắc chắn.' },
  { q: 'Thông tin của em được dùng thế nào?', a: 'Em có thể xem chi tiết ở trang Quyền riêng tư.' },
];

function Faq() {
  const [open, setOpen] = useState<Record<string, boolean>>({});
  return (
    <Section id="hoi-dap" className="bg-gray-100 py-24 sm:py-32">
      <div className="mx-auto max-w-3xl px-4 sm:px-6">
        <SectionHeading eyebrow="Hỏi đáp" title="Câu hỏi thường gặp" />
        <div className="mt-12 overflow-hidden rounded-[28px] bg-white shadow-apple">
          {FAQ.map((item) => (
            <details
              key={item.q}
              className="group border-b border-hairline last:border-b-0"
              onToggle={(event) => {
                const isOpen = event.currentTarget.open;
                setOpen((state) => ({ ...state, [item.q]: isOpen }));
                if (isOpen) expandFaq(event.currentTarget);
              }}
            >
              <summary
                onClick={(event) => {
                  const details = event.currentTarget.parentElement as HTMLDetailsElement;
                  if (details.open && collapseFaq(details)) {
                    event.preventDefault();
                    setOpen((state) => ({ ...state, [item.q]: false }));
                  }
                }}
                className="flex cursor-pointer list-none items-center justify-between gap-4 px-6 py-5 text-[17px] font-medium text-gray-900 transition hover:bg-gray-50 [&::-webkit-details-marker]:hidden">
                {item.q}
                <MorphingIcon icon={open[item.q] ? Minus : Plus} size={20} className="shrink-0 text-gray-400" />
              </summary>
              <div data-faq-body className="overflow-hidden">
              <p className="px-6 pb-5 text-[15px] leading-7 text-gray-600">
                {item.a}
                {item.q.startsWith('Thông tin') && (
                  <>
                    {' '}
                    <Link to="/privacy" className="font-medium text-accent-800 hover:underline">Mở trang Quyền riêng tư</Link>
                  </>
                )}
              </p>
              </div>
            </details>
          ))}
        </div>
      </div>
    </Section>
  );
}

function FinalCta({ signedIn, home }: { signedIn: boolean; home: string }) {
  return (
    <Section className="bg-gray-100 pb-24 sm:pb-32">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <div className="relative overflow-hidden rounded-[32px] bg-black px-6 py-16 text-center sm:px-12 sm:py-20">
          <div aria-hidden className="hero-grid absolute inset-0" />
          <div aria-hidden className="absolute left-1/2 top-0 h-64 w-[36rem] -translate-x-1/2 rounded-full bg-accent-700/25 blur-[100px]" />
          <div className="relative">
            <Wordmark className="mx-auto h-9 text-accent-500 sm:h-11" />
            <h2 className="mt-6 text-balance text-[32px] font-semibold leading-tight tracking-[-0.03em] text-white sm:text-[48px]">
              Sẵn sàng tự học Ngữ văn?
            </h2>
            <p className="mx-auto mt-4 max-w-xl text-[17px] leading-7 text-gray-400">Tạo tài khoản và bắt đầu với câu hỏi đầu tiên của em ngay hôm nay.</p>
            <div className="mt-8 flex justify-center">
              <Link to={signedIn ? home : '/register'} className={buttonVariants({ variant: 'inverse', className: 'w-52' })}>
                {signedIn ? 'Vào lớp học' : 'Tạo tài khoản'} <ArrowRight aria-hidden className="h-4 w-4" />
              </Link>
            </div>
          </div>
        </div>
      </div>
    </Section>
  );
}

function LandingFooter() {
  return (
    <footer className="border-t border-hairline bg-gray-100">
      <div className="mx-auto flex max-w-6xl flex-col gap-3 px-4 py-8 text-[12px] text-gray-500 sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <p>AI Study Guide giúp em tự học Ngữ văn, không thay thế thầy cô và không viết bài hộ.</p>
        <div className="flex gap-5">
          <Link to="/privacy" className="hover:text-gray-900">Quyền riêng tư</Link>
          <Link to="/login" className="hover:text-gray-900">Đăng nhập</Link>
        </div>
      </div>
    </footer>
  );
}

/** Public landing page. The hero borrows a dark, gridded "developer product" look; everything else uses the Apple-style kit. */
/** Lenis also handles the in-page links (#tinh-nang…), stopping below the fixed navigation bar. */
const LENIS_OPTIONS = { anchors: { offset: -72 }, lerp: 0.085 };

export function LandingPage() {
  const me = useMe();
  const location = useLocation();
  const pageRef = useRef<HTMLDivElement>(null);
  const contentRef = useRef<HTMLElement>(null);
  useSmoothScroll('window', pageRef, contentRef, location.pathname, LENIS_OPTIONS);
  useLandingMotion(pageRef);
  const signedIn = Boolean(me.data);
  const home = me.data ? ROLE_HOME[me.data.role] : '/';
  return (
    <div ref={pageRef} className="min-h-dvh bg-black">
      <LandingNav signedIn={signedIn} home={home} />
      <main id="main" ref={contentRef}>
        <Hero signedIn={signedIn} home={home} />
        <GradeStrip />
        <Features />
        <HowItWorks />
        <Principles />
        <Faq />
        <FinalCta signedIn={signedIn} home={home} />
      </main>
      <LandingFooter />
    </div>
  );
}
