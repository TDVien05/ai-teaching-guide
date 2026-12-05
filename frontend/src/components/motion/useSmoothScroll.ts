import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import Lenis, { type LenisOptions } from 'lenis';
import 'lenis/dist/lenis.css';
import { useEffect, useRef, type RefObject } from 'react';
import { prefersReducedMotion } from './reducedMotion';

gsap.registerPlugin(ScrollTrigger);

/**
 * Which element scrolls depends on the layout:
 * `element` = signed-in pages scroll inside <main>; `window` = signed-out pages;
 * `none` = the chat home, which manages its own panel (it auto-scrolls to new messages).
 */
export type ScrollMode = 'element' | 'window' | 'none';

export function useSmoothScroll(
  mode: ScrollMode,
  wrapperRef: RefObject<HTMLElement | null>,
  contentRef: RefObject<HTMLElement | null>,
  routeKey: string,
  /** Extra Lenis settings, e.g. `anchors` on the landing page. Keep the object stable (module constant). */
  options?: Partial<LenisOptions>,
) {
  const lenisRef = useRef<Lenis | null>(null);

  useEffect(() => {
    if (mode === 'none' || prefersReducedMotion()) return;
    const wrapper = wrapperRef.current;
    const content = contentRef.current;
    if (mode === 'element' && (!wrapper || !content)) return;

    const lenis = new Lenis({
      ...(mode === 'element' ? { wrapper: wrapper!, content: content! } : {}),
      // Text areas, tables and code blocks inside the page keep their own scrolling.
      allowNestedScroll: true,
      autoRaf: false,
      ...options,
    });
    lenisRef.current = lenis;

    // GSAP's ticker drives Lenis so scrolling and animations share one frame loop.
    const tick = (time: number) => lenis.raf(time * 1000);
    gsap.ticker.add(tick);
    gsap.ticker.lagSmoothing(0);
    const stopSync = lenis.on('scroll', ScrollTrigger.update);

    return () => {
      stopSync();
      gsap.ticker.remove(tick);
      lenis.destroy();
      lenisRef.current = null;
    };
  }, [mode, wrapperRef, contentRef, options]);

  // A new page starts at the top. Without this, <main> keeps the previous page's scroll position.
  useEffect(() => {
    if (lenisRef.current) {
      lenisRef.current.scrollTo(0, { immediate: true });
      return;
    }
    const element = mode === 'element' ? wrapperRef.current : document.documentElement;
    if (element) element.scrollTop = 0;
  }, [routeKey, mode, wrapperRef]);
}
