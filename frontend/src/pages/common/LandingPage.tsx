import {
  ArrowRight,
  BookOpen,
  BookOpenCheck,
  Feather,
  Heart,
  Lightbulb,
  PenLine,
  Star,
  Quote,
} from 'lucide-react';
import { ChartColumn, ListChecks as ListChecksIcon, MessageCircleQuestion as MessageCircleQuestionIcon, Minus, Plus } from 'lucide';
import { lazy, type ReactNode, Suspense, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import { useIsDark } from '../../lib/theme';
import { Link } from 'react-router';
import { ROLE_HOME } from '../../app/roles';
import { MorphingIcon } from '../../components/motion/MorphingIcon';
import SpecularButton, { type SpecularButtonProps } from '../../components/motion/SpecularButton';
import { ReflectiveCard } from '../../components/motion/ReflectiveCard';
import SplitText from '../../components/motion/SplitText';
import { collapseFaq, expandFaq, useLandingMotion, useTabMotion } from '../../components/motion/useLandingMotion';
import { useSmoothScroll } from '../../components/motion/useSmoothScroll';
import { FeatureBento } from '../../components/common/FeatureBento';
import { ThemeToggle } from '../../components/common/ThemeToggle';
import { Wordmark } from '../../components/common/Wordmark';
import { useMe } from '../../features/auth/api';
import { cn } from '../../lib/utils';

/** WebGL light streaks behind the hero. Loaded on demand; it pauses off screen and stays still under reduced motion. */
const Lightfall = lazy(() => import('../../components/motion/Lightfall'));

/** The landing page's button: white glass on dark, solid blue on light. */
function ThemedButton(props: SpecularButtonProps) {
  const dark = useIsDark();
  return <SpecularButton {...(dark ? {} : { tint: '#0071e3', tintOpacity: 0.92, textColor: '#ffffff' })} {...props} />;
}

function Section({ id, className, children }: { id?: string; className?: string; children: ReactNode }) {
  return (
    <section id={id} data-reveal className={cn('scroll-mt-20', className)}>
      {children}
    </section>
  );
}

function SectionHeading({ eyebrow, title, children }: { eyebrow: string; title: string; children?: ReactNode }) {
  return (
    <div className="mx-auto max-w-2xl text-center">
      <p className={'text-[13px] font-semibold uppercase tracking-[0.08em] text-accent-800'}>{eyebrow}</p>
      <h2 className="mt-3 text-balance text-[32px] font-semibold leading-[1.1] tracking-[-0.03em] text-gray-900 sm:text-[44px]">{title}</h2>
      {children && <p className="mt-4 text-pretty text-[17px] leading-7 text-gray-600">{children}</p>}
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
    <header className="fixed inset-x-0 top-0 z-40 border-b border-transparent bg-surface/5 backdrop-blur-[3px]">
      <nav aria-label="Điều hướng trang giới thiệu" className="relative flex h-14 items-center justify-between gap-4 px-4 sm:px-8 lg:px-12">
        <Link to="/welcome" className="flex items-center gap-2 text-gray-900">
          <Wordmark className="h-[20px] text-accent-500" />
        </Link>
        <ul className="hidden items-center gap-7 text-[13px] text-gray-700 md:absolute md:left-1/2 md:flex md:-translate-x-1/2">
          {NAV_LINKS.map((link) => (
            <li key={link.href}>
              <a href={link.href} className="transition duration-200 ease-apple hover:text-gray-900">{link.label}</a>
            </li>
          ))}
          <li>
            <Link to="/privacy" className="transition duration-200 ease-apple hover:text-gray-900">Quyền riêng tư</Link>
          </li>
        </ul>
        <div className="flex items-center gap-2">
          <ThemeToggle className="text-gray-700 hover:text-gray-900" />
          {signedIn ? (
            <ThemedButton to={home} size="sm">Vào lớp học</ThemedButton>
          ) : (
            <>
              <Link to="/login" className="hidden rounded-full px-3.5 py-1.5 text-[13px] font-medium text-gray-700 transition hover:text-gray-900 sm:block">Đăng nhập</Link>
              <ThemedButton to="/register" size="sm">Bắt đầu</ThemedButton>
            </>
          )}
        </div>
      </nav>
    </header>
  );
}

const HERO_SPLIT = {
  className: 'text-gray-900',
  splitType: 'chars',
  effect: 'wave',
  ease: 'back.out(2.6)',
  trigger: 'load',
  delay: 40,
  duration: 1.1,
} as const;

const DOODLES = [
  { Icon: BookOpen, pos: 'left-[9%] top-[24%]', tone: 'text-sky-500 bg-sky-100', size: 'h-14 w-14', rotate: '-rotate-12' },
  { Icon: Lightbulb, pos: 'right-[11%] top-[20%]', tone: 'text-amber-500 bg-amber-100', size: 'h-14 w-14', rotate: 'rotate-12' },
  { Icon: PenLine, pos: 'left-[17%] top-[62%]', tone: 'text-violet-500 bg-violet-100', size: 'h-12 w-12', rotate: 'rotate-6' },
  { Icon: Heart, pos: 'right-[16%] top-[60%]', tone: 'text-rose-400 bg-rose-100', size: 'h-12 w-12', rotate: '-rotate-6' },
  { Icon: Feather, pos: 'left-[4%] top-[44%]', tone: 'text-emerald-500 bg-emerald-100', size: 'h-10 w-10', rotate: 'rotate-12' },
  { Icon: Star, pos: 'right-[5%] top-[42%]', tone: 'text-yellow-500 bg-yellow-100', size: 'h-10 w-10', rotate: '-rotate-12' },
] as const;

/** Soft pastel icons behind the hero. Light theme only, static, and hidden on narrow screens so they never crowd the text. */
function HeroDoodles() {
  return (
    <div aria-hidden className="pointer-events-none absolute inset-0 hidden sm:block dark:sm:hidden">
      {DOODLES.map(({ Icon, pos, tone, size, rotate }) => (
        <span
          key={pos}
          className={cn('absolute flex items-center justify-center rounded-[22px] shadow-[0_10px_24px_-12px_rgb(0_0_0/0.25)] ring-1 ring-white/70', pos, tone, size, rotate)}
        >
          <Icon className="h-1/2 w-1/2" strokeWidth={2} />
        </span>
      ))}
    </div>
  );
}

function Hero({ signedIn, home }: { signedIn: boolean; home: string }) {
  const dark = useIsDark();
  return (
    <section className="relative flex min-h-[100svh] flex-col justify-center overflow-hidden bg-surface pb-16 pt-24 text-center">
      <div aria-hidden className="absolute inset-0 [mask-image:linear-gradient(to_bottom,#000_50%,transparent_100%)]">
        {!dark && <div className="absolute inset-0 bg-[radial-gradient(ellipse_60%_50%_at_50%_0%,rgb(41_151_255/0.22),transparent_70%)]" />}
        {dark && <Suspense fallback={null}>
          <Lightfall
            colors={['#2997ff', '#0071e3', '#8fc2fa']}
            backgroundColor="#0a1a33"
            speed={0.25}
            streakCount={2}
            density={0.6}
            backgroundGlow={0.18}
            opacity={0.85}
            mouseInteraction={false}
            holdToWarp={false}
          />
        </Suspense>}
      </div>
      <div aria-hidden className="hero-grid-themed absolute inset-0" />
      <HeroDoodles />
      <div aria-hidden data-parallax="160" className="absolute left-1/2 top-24 h-80 w-[46rem] -translate-x-1/2 rounded-full bg-accent-700/20 blur-[120px]" />

      <div className="relative mx-auto max-w-5xl px-4 sm:px-6">
        <div data-hero-copy>
        <h1 className="text-balance text-[40px] font-semibold leading-[1.08] tracking-[-0.045em] sm:text-[72px] lg:text-[88px]">
          <SplitText tag="span" text="Học Ngữ văn" {...HERO_SPLIT} accentColor={dark ? '#8fd0ff' : '#2997ff'} />
          <br />
          <span className="relative inline-block">
            <SplitText tag="span" text="theo cách của em" {...HERO_SPLIT} accentColor={dark ? '#8fd0ff' : '#2997ff'} delay={35} />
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

        <p data-hero-in className="mx-auto mt-10 max-w-2xl text-pretty text-[17px] leading-7 text-gray-600 sm:text-[21px] sm:leading-8">
          Trợ giảng AI đặt câu hỏi gợi mở, chia bài thành từng bước nhỏ và chờ em tự nghĩ. Không có bài văn mẫu, không làm hộ.
        </p>

        <div data-hero-in className="mt-9 flex flex-col items-center justify-center gap-3 sm:flex-row">
          {signedIn ? (
            <ThemedButton to={home} size="md" className="w-56">Vào lớp học <ArrowRight aria-hidden className="h-4 w-4" /></ThemedButton>
          ) : (
            <>
              <ThemedButton to="/register" size="md" className="w-48">Bắt đầu học</ThemedButton>
              <ThemedButton to="/login" size="md" className="w-48">Đăng nhập</ThemedButton>
            </>
          )}
        </div>

        <p data-hero-in className="mx-auto mt-6 inline-flex max-w-full items-center gap-3 rounded-2xl border border-hairline bg-fill px-4 py-2.5 text-left text-[14px] text-gray-700">
          <Quote aria-hidden className="h-4 w-4 shrink-0 text-accent-500" />
          <span className="truncate">Công cha như núi Thái Sơn, nghĩa mẹ như nước trong nguồn chảy ra.</span>
          <span className="hidden shrink-0 text-xs text-gray-500 sm:inline">Ca dao</span>
        </p>

        </div>
      </div>
    </section>
  );
}

function Features() {
  return (
    <Section id="tinh-nang" className="bg-gray-100 py-24 sm:py-32">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <SectionHeading eyebrow="Tính năng" title="Mọi thứ em cần để tự học Ngữ văn">
          Từ đọc hiểu đến tập làm văn, trợ giảng đồng hành cùng em ở từng bước, theo đúng nhịp của em.
        </SectionHeading>
        <FeatureBento />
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
    <Section id="cach-hoc" className="border-t border-hairline bg-gray-100 py-24 sm:py-32">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <SectionHeading eyebrow="Cách học" title="Ba bước, theo nhịp của em" />
        <div ref={tabsRef} role="tablist" aria-label="Các bước học" className="relative mx-auto mt-12 flex w-fit max-w-full gap-1 overflow-x-auto rounded-full bg-fill p-1">
          {/* The white pill slides between tabs with GSAP; without motion it simply jumps. */}
          <span aria-hidden data-tab-indicator className="absolute inset-y-1 left-0 rounded-full bg-surface shadow-apple" />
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
          className="mt-10"
        >
          <ReflectiveCard tilt={2} className="grid items-center gap-10 p-5 sm:p-8 lg:grid-cols-[1.25fr_1fr] lg:gap-12 lg:p-10">
          {/* Real screens of the app, captured with sample data. All three stay mounted so switching tabs cross-fades. */}
          <div className="relative overflow-hidden rounded-2xl p-2 sm:p-4">
            <div aria-hidden className="absolute left-1/2 top-1/2 h-64 w-[80%] -translate-x-1/2 -translate-y-1/2 rounded-full bg-accent-100/60 blur-2xl" />
            <figure className="relative overflow-hidden rounded-2xl border border-hairline bg-surface shadow-[0_8px_24px_-12px_rgb(0_0_0/0.18)] transition duration-500 ease-apple group-hover:-translate-y-1">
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
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-accent-700/10 text-accent-700 transition duration-300 ease-apple group-hover:bg-accent-700 group-hover:text-white">
              <MorphingIcon icon={step.icon} size={20} spring="bouncy" />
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
          </ReflectiveCard>
        </div>
      </div>
    </Section>
  );
}

type Metric = { label: string; value: number; suffix?: string; percent: number };

const SCOPE_METRICS: Metric[] = [
  { label: 'Khối lớp', value: 4, percent: 100 },
  { label: 'Môn học', value: 1, percent: 100 },
];

const PROMISE_METRICS: Metric[] = [
  { label: 'Bài văn mẫu', value: 0, percent: 0 },
  { label: 'Bước mỗi lượt', value: 1, suffix: '/N', percent: 22 },
];

const PRINCIPLE_NOTES = [
  'Từ lớp 6 đến lớp 9',
  'Chỉ Ngữ văn, để làm thật tốt một việc',
  'Em tự viết, trợ giảng chỉ gợi ý',
  'Chờ em trả lời rồi mới gợi ý tiếp',
];

/** A small uppercase heading with a short accent underline. Used instead of pill-shaped labels. */
function UnderlinedHeading({ children }: { children: ReactNode }) {
  return (
    <h3 className="inline-block border-b-2 border-accent-500 pb-1 text-[13px] font-semibold uppercase tracking-[0.08em] text-gray-900">{children}</h3>
  );
}

/** One metric: its label, a slider line with a knob at the value, and the number itself. */
function MetricRow({ metric }: { metric: Metric }) {
  return (
    <li className="grid grid-cols-[6.5rem_1fr_3rem] items-center gap-4 text-[14px] text-gray-800">
      <span>{metric.label}</span>
      <span aria-hidden className="relative block h-px bg-gray-300">
        <span className="absolute inset-y-0 left-0 block bg-accent-500" style={{ width: `${metric.percent}%`, height: 2, top: -0.5 }} />
        <span
          className="absolute top-1/2 h-3 w-3 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-accent-500 bg-surface"
          style={{ left: `${metric.percent}%` }}
        />
      </span>
      <span className="text-right text-[20px] font-semibold tabular-nums tracking-tight text-gray-900">
        <span aria-hidden="true" data-count={metric.value}>{metric.value}</span>
        <span className="sr-only">{metric.value}</span>
        {metric.suffix && <span className="text-[13px] font-medium text-gray-500">{metric.suffix}</span>}
      </span>
    </li>
  );
}

function Principles() {
  return (
    <Section className="border-y border-hairline bg-surface py-24 sm:py-32">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <div className="max-w-2xl">
          <UnderlinedHeading>Nguyên tắc</UnderlinedHeading>
          <h2 className="mt-5 text-balance text-[32px] font-semibold leading-[1.15] tracking-[-0.03em] text-gray-900 sm:text-[44px]">
            Những con số nói lên cách chúng tôi dạy
          </h2>
          <p className="mt-4 text-pretty text-[17px] leading-7 text-gray-600">Trợ giảng được xây dựng để em hiểu bài, không phải để làm bài thay em.</p>
        </div>
        <div data-reveal-item className="mt-12">
          <ReflectiveCard tilt={2} className="grid gap-10 p-6 sm:p-10 lg:grid-cols-3 lg:gap-14">
            <div>
              <UnderlinedHeading>Phạm vi</UnderlinedHeading>
              <ul className="mt-8 space-y-6">
                {SCOPE_METRICS.map((metric) => <MetricRow key={metric.label} metric={metric} />)}
              </ul>
            </div>
            <div>
              <UnderlinedHeading>Cam kết</UnderlinedHeading>
              <ul className="mt-8 space-y-6">
                {PROMISE_METRICS.map((metric) => <MetricRow key={metric.label} metric={metric} />)}
              </ul>
            </div>
            <div>
              <UnderlinedHeading>Cách dạy</UnderlinedHeading>
              <ul className="mt-8 space-y-3 text-[14px] leading-6 text-gray-600">
                {PRINCIPLE_NOTES.map((note) => <li key={note}>{note}</li>)}
              </ul>
            </div>
          </ReflectiveCard>
        </div>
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
        <div className="mt-12 overflow-hidden rounded-[28px] bg-surface shadow-apple">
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
        <div className="relative overflow-hidden rounded-[32px] border border-hairline bg-surface px-6 py-16 shadow-apple text-center sm:px-12 sm:py-20">
          <div aria-hidden className="hero-grid-themed absolute inset-0" />
          <div aria-hidden className="absolute left-1/2 top-0 h-64 w-[36rem] -translate-x-1/2 rounded-full bg-accent-700/25 blur-[100px]" />
          <div className="relative">
            <Wordmark className="mx-auto h-9 text-accent-500 sm:h-11" />
            <h2 className="mt-6 text-balance text-[32px] font-semibold leading-tight tracking-[-0.03em] text-gray-900 sm:text-[48px]">
              Sẵn sàng tự học Ngữ văn?
            </h2>
            <p className="mx-auto mt-4 max-w-xl text-[17px] leading-7 text-gray-600">Tạo tài khoản và bắt đầu với câu hỏi đầu tiên của em ngay hôm nay.</p>
            <div className="mt-8 flex justify-center">
              <ThemedButton to={signedIn ? home : '/register'} size="md" className="w-52">
                {signedIn ? 'Vào lớp học' : 'Tạo tài khoản'} <ArrowRight aria-hidden className="h-4 w-4" />
              </ThemedButton>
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
    <div ref={pageRef} className="min-h-dvh bg-surface">
      <LandingNav signedIn={signedIn} home={home} />
      <main id="main" ref={contentRef}>
        <Hero signedIn={signedIn} home={home} />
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
