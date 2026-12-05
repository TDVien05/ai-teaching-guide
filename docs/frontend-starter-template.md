# Mẫu triển khai frontend: GSAP + Lenis + Apple / React Bits

> Rút ra từ AI Study Guide và ThayCoAI (12/2026). Mỗi repo frontend mới thì sao chép file này vào repo, **điền hết các ô `[ ]` và `____` ở phần A**, rồi mới bắt đầu code. Phần B trở đi là phần cố định, chỉ cần làm theo.

---

## A. Điền trước khi triển khai

### A1. Thông tin dự án

| Mục | Giá trị |
|---|---|
| Tên sản phẩm | ____ |
| Repo / thư mục | ____ |
| Framework | [ ] Vite + React  [ ] Next.js (App Router)  [ ] Khác: ____ |
| Ngôn ngữ giao diện | [ ] Tiếng Việt  [ ] English  [ ] Khác: ____ |
| Người dùng chính | ____ (ví dụ: học sinh lớp 6–9) |
| Font | ____ (tự host bằng `@fontsource/*`, không dùng CDN) |
| Icon | [ ] lucide-react  [ ] morphicons + lucide (icon biến hình)  [ ] Khác: ____ |

### A2. Thư viện component (bắt buộc chọn một)

- [ ] **Apple-style**: tự viết các primitive kiểu shadcn trong `src/components/ui/` (mỗi file một component), dùng token Apple ở mục A3. Nút dạng pill, kính mờ (`.glass`), bo góc lớn, bóng mềm, viền mảnh (hairline). Hợp với app dùng hằng ngày, cần gọn và dễ đọc.
- [ ] **React Bits**: thêm từng component từ reactbits.dev bằng shadcn CLI vào `src/components/motion/` (hoặc `src/components/bits/`), sau đó coi là code của mình. Hợp với landing page, portfolio, trang cần hiệu ứng nổi bật.
- [ ] **Kết hợp**: Apple-style cho toàn bộ UI, React Bits chỉ dùng cho các khối có chuyển động (tiêu đề tách chữ, số đếm, card spotlight...).

Các component React Bits dự định dùng (nếu có): ____

Quy tắc khi dùng React Bits: đọc source trước khi thêm, không dùng nền WebGL/canvas, không dùng hiệu ứng lặp vô hạn, và mọi component phải tôn trọng chế độ giảm chuyển động.

### A3. Theme màu toàn cục

Điền mã màu, sau đó chép vào khối `@theme` ở mục B3. Cột "Apple mặc định" là giá trị đang dùng ở AI Study Guide.

| Token | Vai trò | Apple mặc định | Giá trị dự án |
|---|---|---|---|
| `accent-500` | Màu nhấn trên nền tối, logo | `#2997ff` | ____ |
| `accent-700` | Nút chính | `#0071e3` | ____ |
| `accent-800` | Link | `#0066cc` | ____ |
| `gray-100` | Nền trang | `#f5f5f7` | ____ |
| `gray-600` | Chữ phụ | `#6e6e73` | ____ |
| `gray-900` | Chữ chính | `#1d1d1f` | ____ |
| `surface` | Nền card | `#ffffff` | ____ |
| `glass` | Thanh điều hướng kính mờ | `rgb(255 255 255 / 0.72)` | ____ |
| `hairline` | Viền mảnh | `rgb(0 0 0 / 0.08)` | ____ |
| `fill` | Nền nút phụ, tab | `rgb(120 120 128 / 0.12)` | ____ |
| `danger` | Lỗi, xoá | `#ff3b30` | ____ |
| `success` | Thành công | `#34c759` | ____ |

Thang `accent-50 … accent-950` và `gray-50 … gray-950`: tạo đủ 11 bậc từ màu gốc (ví dụ dùng uicolors.app), ghi lại ở đây: ____

### A4. Theme theo từng trang

Mỗi trang ghi rõ chế độ sáng/tối và màu chính. Để trống ô nào thì trang đó dùng theme toàn cục.

| Trang / route | Chế độ | Nền | Bề mặt (card) | Chữ | Màu nhấn | Ghi chú |
|---|---|---|---|---|---|---|
| Landing `/____` | [ ] sáng [ ] tối | ____ | ____ | ____ | ____ | ví dụ: hero đen + lưới, logo `accent-500` |
| Đăng nhập / đăng ký | [ ] sáng [ ] tối | ____ | ____ | ____ | ____ | |
| Trang chính sau đăng nhập | [ ] sáng [ ] tối | ____ | ____ | ____ | ____ | |
| ____ | [ ] sáng [ ] tối | ____ | ____ | ____ | ____ | |
| ____ | [ ] sáng [ ] tối | ____ | ____ | ____ | ____ | |

Cách áp theme riêng cho một trang: bọc trang trong `<div data-theme="ten-theme">` và khai báo biến ở mục B3 (phần "theme theo trang").

### A5. Mức độ chuyển động

- Cường độ: [ ] Nhẹ (app làm việc hằng ngày)  [ ] Vừa  [ ] Mạnh (landing, giới thiệu sản phẩm)
- Smooth scroll bằng Lenis bật ở: [ ] Landing  [ ] Mọi trang công khai  [ ] Cả trang sau đăng nhập  [ ] Tắt ở: ____ (ví dụ: trang chat tự cuộn)
- Hiệu ứng theo cuộn (ScrollTrigger) dùng ở: ____

---

## B. Phần cố định

### B1. Stack chuyển động

| Việc | Thư viện | Ghi chú |
|---|---|---|
| Animation | `gsap` + `@gsap/react` (`useGSAP`) | Mọi animation đều qua GSAP, không dùng `@keyframes` cho hiệu ứng xuất hiện |
| Theo cuộn | `gsap/ScrollTrigger` | Đồng bộ với Lenis |
| Cuộn mượt | `lenis` | Do ticker của GSAP điều khiển, không dùng `autoRaf` |
| Tách chữ | `gsap/SplitText` (qua component SplitText của React Bits) | Chỉ dùng cho tiêu đề tĩnh |

```bash
npm i gsap @gsap/react lenis
# nếu chọn icon biến hình:
npm i morphicons lucide
```

### B2. Cấu trúc thư mục

```text
src/
├── index.css                 # @theme tokens, .glass, .surface, reduced-motion fallback
├── components/
│   ├── ui/                   # Apple-style primitives (button, input, card...), re-exported via index.ts
│   └── motion/
│       ├── reducedMotion.ts  # prefersReducedMotion()
│       ├── useSmoothScroll.ts# the only place that creates Lenis
│       ├── gsapMotion.tsx    # presets: animateIn, <Enter>, useMessageEnter, useSidebarMotion
│       ├── usePageEnter.ts   # route change fade-and-rise
│       ├── useLandingMotion.ts # data-attribute driven ScrollTrigger effects
│       └── (React Bits components: SplitText, CountUp, AnimatedContent...)
└── pages/
```

### B3. Token màu (Tailwind v4)

```css
@import "tailwindcss";

@theme {
  --font-sans: -apple-system, BlinkMacSystemFont, "SF Pro Text", "Be Vietnam Pro", "Segoe UI", sans-serif;

  /* Fill these from section A3. */
  --color-accent-500: #2997ff;
  --color-accent-700: #0071e3;
  --color-accent-800: #0066cc;
  /* ...accent-50 to accent-950, gray-50 to gray-950 */

  --color-surface: #ffffff;
  --color-glass: rgb(255 255 255 / 0.72);
  --color-hairline: rgb(0 0 0 / 0.08);
  --color-fill: rgb(120 120 128 / 0.12);

  --shadow-apple: 0 1px 2px rgb(0 0 0 / 0.04), 0 8px 28px rgb(0 0 0 / 0.06);
  --shadow-apple-lg: 0 2px 6px rgb(0 0 0 / 0.04), 0 24px 60px rgb(0 0 0 / 0.12);
  --ease-apple: cubic-bezier(0.25, 0.1, 0.25, 1);
  --ease-spring: cubic-bezier(0.32, 0.72, 0, 1);
}

/* Per-page themes from section A4: override the same variables inside a wrapper. */
[data-theme="landing-dark"] {
  --color-surface: #000000;
  --color-glass: rgb(0 0 0 / 0.6);
  --color-hairline: rgb(255 255 255 / 0.1);
}

.glass {
  background-color: var(--color-glass);
  backdrop-filter: saturate(180%) blur(20px);
}

.surface {
  @apply rounded-3xl border border-hairline bg-surface;
  box-shadow: var(--shadow-apple);
}

/* CSS transitions (hover, colors) still exist: make them instant for reduced motion. */
@media (prefers-reduced-motion: reduce) {
  *, *::before, *::after { transition-duration: 0.01ms !important; animation-duration: 0.01ms !important; }
}
```

### B4. Giảm chuyển động

```ts
// src/components/motion/reducedMotion.ts
/** True when the user asked the system to reduce motion. Every animation must respect this. */
export function prefersReducedMotion(): boolean {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
}
```

Trong test (`src/test/setup.ts`), giả lập `matchMedia` trả về `reduce: true` để test chạy không có animation.

### B5. Lenis + ScrollTrigger

```ts
// src/components/motion/useSmoothScroll.ts
import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import Lenis, { type LenisOptions } from 'lenis';
import 'lenis/dist/lenis.css';
import { useEffect, useRef, type RefObject } from 'react';
import { prefersReducedMotion } from './reducedMotion';

gsap.registerPlugin(ScrollTrigger);

/** `element` = scroll inside a container (app shell), `window` = public pages, `none` = page handles its own scroll. */
export type ScrollMode = 'element' | 'window' | 'none';

export function useSmoothScroll(
  mode: ScrollMode,
  wrapperRef: RefObject<HTMLElement | null>,
  contentRef: RefObject<HTMLElement | null>,
  routeKey: string,
  options?: Partial<LenisOptions>, // keep it a module constant, e.g. { anchors: { offset: -72 }, lerp: 0.085 }
) {
  const lenisRef = useRef<Lenis | null>(null);

  useEffect(() => {
    if (mode === 'none' || prefersReducedMotion()) return;
    const wrapper = wrapperRef.current;
    const content = contentRef.current;
    if (mode === 'element' && (!wrapper || !content)) return;

    const lenis = new Lenis({
      ...(mode === 'element' ? { wrapper: wrapper!, content: content! } : {}),
      allowNestedScroll: true, // textareas, tables and code blocks keep their own scrolling
      autoRaf: false,
      ...options,
    });
    lenisRef.current = lenis;

    // GSAP's ticker drives Lenis so scrolling and animations share one frame loop.
    const tick = (time: number) => lenis.raf(time * 1000);
    gsap.ticker.add(tick);
    gsap.ticker.lagSmoothing(0);
    const stopSync = lenis.on('scroll', ScrollTrigger.update);

    return () => { stopSync(); gsap.ticker.remove(tick); lenis.destroy(); lenisRef.current = null; };
  }, [mode, wrapperRef, contentRef, options]);

  // Each route starts at the top.
  useEffect(() => {
    if (lenisRef.current) { lenisRef.current.scrollTo(0, { immediate: true }); return; }
    const element = mode === 'element' ? wrapperRef.current : document.documentElement;
    if (element) element.scrollTop = 0;
  }, [routeKey, mode, wrapperRef]);
}
```

Lưu ý:
- Lenis chỉ được tạo trong hook này.
- Nếu trang cuộn trong một container (không phải `window`), mọi `ScrollTrigger` phải đặt `scroller` là container đó.
- Trang có khung chat tự cuộn xuống tin mới thì để `mode = 'none'`.

### B6. Bộ preset GSAP dùng chung

```tsx
// src/components/motion/gsapMotion.tsx (shortened)
import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import { createElement, type HTMLAttributes, type RefObject, useRef } from 'react';
import { prefersReducedMotion } from './reducedMotion';

gsap.registerPlugin(useGSAP);

export type EnterPreset = 'sheet' | 'panel' | 'fade' | 'pop' | 'message' | 'rise';

const PRESETS: Record<EnterPreset, { from: gsap.TweenVars; to: gsap.TweenVars }> = {
  sheet:   { from: { opacity: 0, y: 28, scale: 0.98 }, to: { duration: 0.6, ease: 'expo.out' } },      // dialogs, panels
  panel:   { from: { opacity: 0, x: 56 },              to: { duration: 0.55, ease: 'expo.out' } },     // side sheets
  fade:    { from: { opacity: 0 },                     to: { duration: 0.3, ease: 'power2.out' } },    // overlays
  pop:     { from: { opacity: 0, y: -6, scale: 0.95 }, to: { duration: 0.32, ease: 'back.out(1.6)' } },// menus
  message: { from: { opacity: 0, y: 14, scale: 0.96 }, to: { duration: 0.5, ease: 'back.out(1.3)' } },// chat bubbles
  rise:    { from: { opacity: 0, y: 12 },              to: { duration: 0.45, ease: 'power3.out' } },   // small swaps
};

/** Plays a preset. Only opacity and transform change; inline styles are cleared afterwards. */
export function animateIn(targets: gsap.TweenTarget, preset: EnterPreset, vars: gsap.TweenVars = {}) {
  if (prefersReducedMotion()) return null;
  const { from, to } = PRESETS[preset];
  return gsap.fromTo(targets, { ...from }, { opacity: 1, x: 0, y: 0, scale: 1, ...to, ...vars, clearProps: 'opacity,transform' });
}

export function useEnter(ref: RefObject<HTMLElement | null>, preset: EnterPreset, deps: unknown[] = [], vars?: gsap.TweenVars) {
  useGSAP(() => { if (ref.current) animateIn(ref.current, preset, vars); }, { dependencies: deps, revertOnUpdate: true });
}

/** <Enter preset="sheet"> ... </Enter> plays on mount. Not for alerts, errors or aria-live regions. */
export function Enter({ as = 'div', preset = 'sheet', delay = 0, children, ...rest }:
  HTMLAttributes<HTMLElement> & { as?: 'div' | 'li' | 'p' | 'section'; preset?: EnterPreset; delay?: number }) {
  const ref = useRef<HTMLElement>(null);
  useEnter(ref, preset, [], { delay });
  return createElement(as, { ...rest, ref }, children);
}
```

Mẫu sử dụng:
- Menu mở bằng `<details>`: `onToggle={(e) => e.currentTarget.open && animateIn(menuEl, 'pop')}`.
- `<dialog>`: gọi `dialog.showModal()` rồi `animateIn(dialog, 'panel')`. Chỉ animate `opacity`, không dùng `autoAlpha`, để focus trong dialog không bị mất.
- Tin nhắn chat: chỉ animate tin **mới thêm vào** (so sánh số lượng trước và sau), không animate lại cả lịch sử.
- Sidebar di động: class CSS giữ trạng thái thật (`translate-x-0` / `-translate-x-full`), GSAP chỉ cộng thêm `xPercent` tạm thời rồi `clearProps`. Nhờ vậy desktop và chế độ giảm chuyển động vẫn đúng.
- Accordion: khi mở, chờ `<details>` mở xong rồi animate `height: 0 → 'auto'`. Khi đóng, chặn `click`, animate về `0` rồi mới đặt `open = false`.

### B7. Hiệu ứng theo cuộn bằng data-attribute (landing)

Gắn attribute vào markup, một hook `useLandingMotion(pageRef)` sẽ tìm và chạy:

| Attribute | Hiệu ứng |
|---|---|
| `data-reveal` | Section trồi lên một lần khi cuộn tới (`start: 'top 82%'`, `once: true`) |
| `data-reveal-item` | Phần tử con xuất hiện nối nhau (stagger 0.07s) |
| `data-parallax="160"` | Trôi 160px theo cuộn (`scrub: true`) |
| `data-hero-in` | Chuỗi xuất hiện của hero khi tải trang |
| `data-hero-line` | Từng dòng tiêu đề, hiện từ mờ (`blur`) sang rõ |
| `data-hero-underline` | Đường SVG tự vẽ (`pathLength={1}`, animate `strokeDashoffset 1 → 0`) |
| `data-hero-copy` / `data-hero-media` | Chữ hero lùi lại, ảnh sản phẩm nghiêng rồi về vị trí khi cuộn |
| `data-count="4"` | Số tự đếm lên khi cuộn tới (thêm `<span className="sr-only">` chứa số thật) |

```ts
useGSAP(() => {
  if (prefersReducedMotion()) return; // everything stays visible, nothing moves
  gsap.utils.toArray<HTMLElement>('[data-reveal]').forEach((section) => {
    const tl = gsap.timeline({ scrollTrigger: { trigger: section, start: 'top 82%', once: true } });
    tl.from(section, { autoAlpha: 0, y: 48, duration: 1.1, ease: 'expo.out' });
    const items = section.querySelectorAll('[data-reveal-item]');
    if (items.length) tl.from(items, { autoAlpha: 0, y: 28, duration: 0.9, ease: 'expo.out', stagger: 0.07 }, '-=0.85');
  });
}, { scope: pageRef });
```

### B8. Quy tắc chuyển động

1. Mọi animation phải kiểm tra `prefersReducedMotion()`. Khi tắt chuyển động, giao diện vẫn phải hiển thị đầy đủ và dùng được.
2. Chỉ animate `opacity` và `transform` (cùng `height` cho accordion). Xong thì `clearProps`.
3. Không có animation lặp vô hạn hay nền chuyển động. Chuyển động ngắn và êm: 0.3–0.6s cho UI, tối đa khoảng 1.2s cho hero.
4. Không animate form, thông báo lỗi hay vùng `aria-live` (trừ hiệu ứng xuất hiện nhẹ của cả khối).
5. SplitText chỉ dùng cho tiêu đề tĩnh, không dùng cho nội dung do người dùng hoặc AI viết.
6. Dùng `useGSAP` (có `scope` hoặc `dependencies`) thay cho `useEffect`, để GSAP tự dọn khi component unmount.
7. Easing chuẩn: `expo.out` khi xuất hiện, `power3.in` khi rời đi, `back.out(1.3–1.6)` cho thứ cần nảy nhẹ (menu, bong bóng chat).

### B9. Checklist hoàn thành

- [ ] Đã điền đủ phần A (component, theme toàn cục, theme từng trang, mức chuyển động)
- [ ] Token trong `@theme` khớp với bảng A3, theme từng trang khớp với A4
- [ ] Lenis chạy ở đúng các trang đã chọn và tắt khi giảm chuyển động
- [ ] Link neo (`#section`) cuộn mượt, không bị thanh điều hướng che (`anchors.offset`)
- [ ] Bật "giảm chuyển động" trong hệ điều hành: không còn gì chuyển động, nội dung vẫn hiện đủ
- [ ] `typecheck`, `test`, `build` đều qua; đã kiểm tra hiệu ứng trên trình duyệt thật (test chạy ở chế độ giảm chuyển động)
- [ ] Font tự host, không có CDN font; icon thống nhất một bộ
