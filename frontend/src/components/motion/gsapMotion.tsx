import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import { createElement, type HTMLAttributes, type ReactNode, type RefObject, useRef } from 'react';
import { prefersReducedMotion } from './reducedMotion';

gsap.registerPlugin(useGSAP);

/*
 * The app's small GSAP motion vocabulary. Every helper only animates opacity and transform, cleans its inline
 * styles up when done, and does nothing when the user asked to reduce motion, so the UI works fully without it.
 */

export type EnterPreset = 'sheet' | 'panel' | 'fade' | 'pop' | 'message' | 'rise';

const PRESETS: Record<EnterPreset, { from: gsap.TweenVars; to: gsap.TweenVars }> = {
  // Dialogs and full panels rise like an Apple sheet.
  sheet: { from: { opacity: 0, y: 28, scale: 0.98 }, to: { duration: 0.6, ease: 'expo.out' } },
  // Side panels slide in from the right edge.
  panel: { from: { opacity: 0, x: 56 }, to: { duration: 0.55, ease: 'expo.out' } },
  // Overlays and helper text.
  fade: { from: { opacity: 0 }, to: { duration: 0.3, ease: 'power2.out' } },
  // Menus pop out of their trigger.
  pop: { from: { opacity: 0, y: -6, scale: 0.95 }, to: { duration: 0.32, ease: 'back.out(1.6)' } },
  // Chat bubbles grow from their tail.
  message: { from: { opacity: 0, y: 14, scale: 0.96 }, to: { duration: 0.5, ease: 'back.out(1.3)' } },
  // Small content swaps, such as a tab's text.
  rise: { from: { opacity: 0, y: 12 }, to: { duration: 0.45, ease: 'power3.out' } },
};

/** Plays a preset on the given elements. Returns null (and changes nothing) under reduced motion. */
export function animateIn(targets: gsap.TweenTarget, preset: EnterPreset, vars: gsap.TweenVars = {}) {
  if (prefersReducedMotion()) return null;
  const { from, to } = PRESETS[preset];
  return gsap.fromTo(targets, { ...from }, {
    opacity: 1, x: 0, y: 0, scale: 1,
    ...to,
    ...vars,
    clearProps: 'opacity,transform',
  });
}

/** Plays a preset when the element mounts and again whenever one of the dependencies changes. */
export function useEnter(ref: RefObject<HTMLElement | null>, preset: EnterPreset, dependencies: unknown[] = [], vars?: gsap.TweenVars) {
  useGSAP(() => { if (ref.current) animateIn(ref.current, preset, vars); }, { dependencies, revertOnUpdate: true });
}

type EnterProps = HTMLAttributes<HTMLElement> & {
  as?: 'div' | 'li' | 'p' | 'section';
  preset?: EnterPreset;
  delay?: number;
  children?: ReactNode;
};

/** Wrapper element that plays a preset on mount. Not for alerts, errors or live regions. */
export function Enter({ as = 'div', preset = 'sheet', delay = 0, children, ...rest }: EnterProps) {
  const ref = useRef<HTMLElement>(null);
  useEnter(ref, preset, [], { delay });
  return createElement(as, { ...rest, ref }, children);
}

/**
 * Animates chat messages. Switching conversations brings the last few in with a quick stagger; after that only
 * messages appended to the list animate, each growing from its own side (data-mine="true" for the student's).
 */
export function useMessageEnter(listRef: RefObject<HTMLElement | null>, conversationKey: string | null | undefined, count: number) {
  const seen = useRef<{ key: typeof conversationKey; count: number }>({ key: undefined, count: 0 });
  useGSAP(() => {
    const list = listRef.current;
    const previous = seen.current;
    seen.current = { key: conversationKey, count };
    if (!list || count === 0) return;
    const items = Array.from(list.querySelectorAll<HTMLElement>(':scope > [data-message]'));
    if (previous.key !== conversationKey) {
      animateIn(items.slice(-4), 'rise', { stagger: 0.06, duration: 0.4 });
      return;
    }
    const fresh = items.slice(previous.count);
    fresh.forEach((item) => {
      gsap.set(item, { transformOrigin: item.dataset.mine === 'true' ? '100% 100%' : '0% 100%' });
      animateIn(item, 'message');
    });
  }, { dependencies: [conversationKey, count] });
}

/**
 * Slides the mobile sidebar in and out. The CSS classes hold the real open/closed state (and are all there is
 * under reduced motion or on desktop); GSAP only adds a temporary xPercent offset on top, then clears it.
 */
export function useSidebarMotion(
  sidebarRef: RefObject<HTMLElement | null>,
  overlayRef: RefObject<HTMLElement | null>,
  open: boolean,
) {
  const first = useRef(true);
  useGSAP(() => {
    if (first.current) { first.current = false; return; }
    const sidebar = sidebarRef.current;
    if (!sidebar || prefersReducedMotion() || !window.matchMedia('(max-width: 767.98px)').matches) return;
    gsap.killTweensOf(sidebar);
    if (open) {
      // The class already moved it to x = 0: start one panel-width to the left.
      gsap.fromTo(sidebar, { xPercent: -100 }, { xPercent: 0, duration: 0.55, ease: 'expo.out', clearProps: 'transform' });
      if (overlayRef.current) animateIn(overlayRef.current, 'fade');
    } else {
      // The class already moved it to -100% and hid it: keep it visible and slide it there from where it was.
      gsap.fromTo(sidebar, { xPercent: 100, visibility: 'visible' }, { xPercent: 0, duration: 0.4, ease: 'power3.in', clearProps: 'transform,visibility' });
    }
  }, { dependencies: [open] });
}
