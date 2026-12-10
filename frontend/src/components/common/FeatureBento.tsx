import {
  BarChart3,
  BookOpenText,
  Camera,
  Check,
  ChevronRight,
  EllipsisVertical,
  FileText,
  Lightbulb,
  LockKeyhole,
  MessageCircle,
  MessageCircleQuestion,
  Plus,
  Route,
  Trash2,
  Type,
  Upload,
} from 'lucide-react';
import { type ComponentType, type ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { TutorIcon } from './TutorIcon';

/*
 * The landing page's feature bento: separate white cards, each topped by a small, static mock of the app's UI.
 * The mocks are decoration (aria-hidden); the title and text below carry the meaning.
 */

type Feature = {
  icon: ComponentType<{ className?: string; 'aria-hidden'?: boolean }>;
  title: string;
  text: string;
  art: ReactNode;
  wide?: boolean;
};

/** Soft blue halo behind each mock, as in Apple's feature tiles. */
function Stage({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <div aria-hidden className={cn('relative flex h-60 items-center justify-center overflow-hidden', className)}>
      <div className="absolute left-1/2 top-1/2 h-56 w-56 -translate-x-1/2 -translate-y-1/2 rounded-full bg-accent-100/60 blur-2xl" />
      <div className="relative w-full transition duration-500 ease-apple group-hover:-translate-y-1">{children}</div>
    </div>
  );
}

const tile = 'rounded-2xl border border-hairline bg-surface shadow-[0_8px_24px_-12px_rgb(0_0_0/0.18)]';

function StudentDot() {
  return <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-accent-700 text-[11px] font-semibold text-white">Em</span>;
}

/** Stacked chat rows: the tutor asks, the student answers. */
function ChatArt() {
  const rows: { tutor: boolean; text: string; className: string }[] = [
    { tutor: true, text: 'Từ nào nối hai sự vật?', className: 'ml-6 mr-2' },
    { tutor: false, text: 'Là từ “như” ạ!', className: 'mr-12 -ml-2' },
    { tutor: true, text: 'Vì sao lại là núi Thái Sơn?', className: 'ml-6 mr-2' },
  ];
  return (
    <Stage>
      <div className="mx-auto flex max-w-[17rem] flex-col gap-3">
        {rows.map((row) => (
          <div key={row.text} className={cn(tile, 'flex items-center gap-2.5 px-3 py-2.5', row.className)}>
            {row.tutor ? <TutorIcon className="h-7 w-7" /> : <StudentDot />}
            <div className="min-w-0 flex-1">
              <p className="truncate text-[12px] font-medium text-gray-800">{row.text}</p>
              <span className="mt-1.5 block h-1.5 w-2/3 rounded-full bg-accent-200" />
            </div>
          </div>
        ))}
      </div>
    </Stage>
  );
}

/** A progress card with two cards stacked behind it and an action button. */
function StatsArt() {
  return (
    <Stage>
      <div className="mx-auto max-w-[17rem]">
        <div className="relative">
          <div className={cn(tile, 'absolute inset-x-6 -bottom-4 h-full opacity-60')} />
          <div className={cn(tile, 'absolute inset-x-3 -bottom-2 h-full opacity-80')} />
          <div className={cn(tile, 'relative p-4')}>
            <p className="text-[12px] font-medium text-gray-800">Bước em tự hoàn thành</p>
            <div className="mt-2 flex items-center gap-2">
              <span className="text-[22px] font-semibold tracking-tight text-gray-900">71%</span>
              <span className="rounded-md bg-accent-700/10 px-1.5 py-0.5 text-[10px] font-semibold text-accent-800">↗ 12%</span>
            </div>
            <div className="mt-3 h-1.5 rounded-full bg-gray-200">
              <div className="relative h-full w-[71%] rounded-full bg-accent-500">
                <span className="absolute -right-1.5 -top-1 h-3.5 w-3.5 rounded-full border border-hairline bg-white shadow" />
              </div>
            </div>
            <p className="mt-3 text-[10.5px] text-gray-500">17 trên 24 bước, tuần này.</p>
          </div>
        </div>
        <div className="mt-7 flex justify-center">
          <span className="inline-flex items-center gap-1.5 rounded-lg bg-accent-700 px-5 py-1.5 text-[12px] font-medium text-white shadow-[0_8px_20px_-8px_rgb(0_113_227/0.8)]">
            Học tiếp <Plus className="h-3.5 w-3.5" />
          </span>
        </div>
      </div>
    </Stage>
  );
}

/** Three ways to add an assignment, as list rows. */
function UploadArt() {
  const rows = [
    { icon: Camera, title: 'Chụp ảnh đề', note: 'Ảnh trong sách giáo khoa' },
    { icon: FileText, title: 'Tệp PDF', note: 'Tải đề có sẵn từ máy' },
    { icon: Type, title: 'Gõ đề bài', note: 'Dán hoặc nhập nội dung' },
  ];
  return (
    <Stage>
      <div className="mx-auto flex max-w-[17rem] flex-col gap-2.5">
        {rows.map(({ icon: Icon, title, note }) => (
          <div key={title} className={cn(tile, 'flex items-center gap-3 px-3 py-2.5')}>
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-accent-700/10 text-accent-700">
              <Icon className="h-4 w-4" />
            </span>
            <span className="min-w-0">
              <span className="block text-[12.5px] font-medium text-gray-900">{title}</span>
              <span className="block truncate text-[10.5px] text-gray-500">{note}</span>
            </span>
          </div>
        ))}
      </div>
    </Stage>
  );
}

/** A roadmap card with its steps and an open action menu. */
function RoadmapArt() {
  const steps = [
    { title: 'Đọc kĩ bài ca dao', done: true },
    { title: 'Tìm biện pháp tu từ', done: true },
    { title: 'Hiểu ý nghĩa hình ảnh', done: false },
  ];
  return (
    <Stage>
      <div className="relative mx-auto max-w-md">
        <div className={cn(tile, 'overflow-hidden')}>
          <div className="flex items-center gap-3 border-b border-hairline px-4 py-3">
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-accent-700/10 text-accent-700"><BookOpenText className="h-4 w-4" /></span>
            <span className="min-w-0 flex-1">
              <span className="block truncate text-[13px] font-medium text-gray-900">Cảm nhận bài ca dao</span>
              <span className="block text-[10.5px] text-gray-500">Lộ trình 5 bước</span>
            </span>
            <EllipsisVertical className="h-4 w-4 text-gray-500" />
          </div>
          {steps.map((step, index) => (
            <div key={step.title} className={cn('flex items-center gap-3 px-4 py-2.5', !step.done && 'bg-accent-50/70')}>
              <span className={cn('flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[11px] font-semibold', step.done ? 'bg-accent-700 text-white' : 'border border-accent-500 text-accent-800')}>
                {step.done ? <Check className="h-3.5 w-3.5" /> : index + 1}
              </span>
              <span className={cn('text-[12.5px]', step.done ? 'text-gray-500 line-through decoration-gray-300' : 'font-medium text-gray-900')}>{step.title}</span>
              {!step.done && <ChevronRight className="ml-auto h-4 w-4 text-gray-400" />}
            </div>
          ))}
        </div>
        <div className={cn(tile, 'absolute right-0 top-10 w-40 p-1 text-[11px]')}>
          <span className="flex items-center gap-2 rounded-lg bg-accent-50 px-2 py-1.5 font-medium text-accent-800"><Lightbulb className="h-3.5 w-3.5" /> Xin gợi ý</span>
          <span className="flex items-center gap-2 px-2 py-1.5 text-gray-700"><MessageCircle className="h-3.5 w-3.5" /> Hỏi trợ giảng</span>
          <span className="flex items-center gap-2 px-2 py-1.5 text-gray-700"><Check className="h-3.5 w-3.5" /> Xong bước này</span>
        </div>
      </div>
    </Stage>
  );
}

/** The student's data orbiting a "stays on your device" chip. */
function PrivacyArt() {
  const orbit = [
    { icon: MessageCircle, className: 'left-[14%] top-[34%]' },
    { icon: BookOpenText, className: 'left-[30%] top-[10%]' },
    { icon: BarChart3, className: 'left-1/2 top-0 -translate-x-1/2' },
    { icon: Upload, className: 'right-[30%] top-[10%]' },
    { icon: Route, className: 'right-[14%] top-[34%]' },
  ];
  return (
    <Stage>
      <div className="relative mx-auto h-52 max-w-md">
        <div className="absolute inset-x-[10%] top-[28%] bottom-[-40%] rounded-t-full border border-dashed border-accent-300/70" />
        {orbit.map(({ icon: Icon, className }, index) => (
          <span key={index} className={cn('absolute flex h-11 w-11 items-center justify-center rounded-full border-2 border-white bg-accent-100 text-accent-700 shadow-[0_8px_20px_-8px_rgb(0_0_0/0.3)]', className)}>
            <Icon className="h-5 w-5" />
          </span>
        ))}
        <span className="absolute left-[22%] top-[62%] h-2.5 w-2.5 rotate-45 rounded-[3px] bg-accent-300" />
        <span className="absolute right-[22%] top-[62%] h-2.5 w-2.5 rotate-45 rounded-[3px] bg-accent-300" />
        <div className="absolute left-1/2 top-[56%] flex -translate-x-1/2 flex-col items-center gap-3">
          <span className={cn(tile, 'flex items-center gap-2 whitespace-nowrap px-3.5 py-2 text-[13px] font-medium text-gray-900')}>
            <LockKeyhole className="h-4 w-4 text-accent-700" /> Trên máy của em
          </span>
          <span className="inline-flex items-center gap-1 rounded-md bg-accent-700 px-2.5 py-1 text-[11px] font-medium text-white">
            <Trash2 className="h-3 w-3" /> Xoá lịch sử
          </span>
        </div>
      </div>
    </Stage>
  );
}

const FEATURES: Feature[] = [
  {
    icon: MessageCircleQuestion,
    title: 'Câu hỏi gợi mở',
    text: 'Trợ giảng hỏi lại, gợi ý dần dần để em tự tìm ra ý. Không đưa sẵn đáp án, không viết bài hộ.',
    art: <ChatArt />,
  },
  {
    icon: BarChart3,
    title: 'Thống kê học tập',
    text: 'Xem số bài đã thêm, số bước em tự hoàn thành, số lần xin gợi ý và số ngày học gần đây.',
    art: <StatsArt />,
  },
  {
    icon: Upload,
    title: 'Tải đề bằng ảnh hoặc PDF',
    text: 'Chụp đề trong sách hoặc tải tệp PDF. Em kiểm tra lại nội dung trước khi bắt đầu.',
    art: <UploadArt />,
  },
  {
    icon: Route,
    title: 'Lộ trình từng bước',
    text: 'Mỗi đề bài được chia thành các bước nhỏ. Em làm xong bước này rồi mới sang bước sau, và xin gợi ý khi cần.',
    art: <RoadmapArt />,
    wide: true,
  },
  {
    icon: LockKeyhole,
    title: 'Tôn trọng quyền riêng tư',
    text: 'Lịch sử trò chuyện chung được lưu trên trình duyệt của em, và em có thể xoá bất cứ lúc nào.',
    art: <PrivacyArt />,
    wide: true,
  },
];

export function FeatureBento() {
  return (
    <ul className="mt-16 grid gap-4 lg:grid-cols-6">
      {FEATURES.map(({ icon: Icon, title, text, art, wide }) => (
        <li
          key={title}
          data-reveal-item
          className={cn(
            'group flex flex-col rounded-[24px] border border-hairline bg-surface p-6 shadow-apple transition-shadow duration-300 ease-apple hover:shadow-apple-lg sm:p-7',
            wide ? 'lg:col-span-3' : 'lg:col-span-2',
          )}
        >
          {art}
          <div className="mt-6 flex items-center gap-3">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-accent-700/10 text-accent-700 transition duration-300 ease-apple group-hover:bg-accent-700 group-hover:text-white">
              <Icon aria-hidden className="h-[18px] w-[18px]" />
            </span>
            <h3 className="text-[19px] font-semibold tracking-tight text-gray-900">{title}</h3>
          </div>
          <p className="mt-3 text-[15px] leading-6 text-gray-600">{text}</p>
        </li>
      ))}
    </ul>
  );
}
