import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { type RefObject, useEffect, useRef } from 'react';
import { prefersReducedMotion } from './reducedMotion';

gsap.registerPlugin(ScrollTrigger);

/**
 * Scroll-linked motion for the public landing page. It runs on GSAP ScrollTrigger, which Lenis keeps in sync
 * (see useSmoothScroll), so every animation follows the smoothed scroll position. Markers in the markup:
 * - `data-reveal`: rises in once when it scrolls into view; `data-reveal-item` children follow in a short stagger.
 * - `data-parallax="<px>"`: drifts by that many pixels while it crosses the screen (scrubbed, so no lag).
 * - `data-hero-copy`, `data-hero-media`: the hero copy fades back and the product picture settles as the page scrolls.
 * - `data-count="<n>"`: counts up to n the first time it is seen.
 * - `data-hero-in`, `data-hero-line`, `data-hero-underline`: the hero's entrance timeline on load.
 * With reduced motion nothing animates and everything is shown as is. No loops, nothing runs while idle.
 */
export function useLandingMotion(scope: RefObject<HTMLElement | null>) {
  useGSAP(
    () => {
      if (prefersReducedMotion()) return;

      // Hero entrance: pill, headline lines, the underline drawing itself, then copy, buttons and the product.
      const hero = gsap.timeline({ defaults: { ease: 'expo.out' } });
      const [pill, ...rest] = gsap.utils.toArray<HTMLElement>('[data-hero-in]');
      if (pill) hero.from(pill, { opacity: 0, y: -12, scale: 0.96, duration: 0.8 });
      hero.from('[data-hero-line]', { opacity: 0, yPercent: 40, filter: 'blur(8px)', duration: 1.1, stagger: 0.12, clearProps: 'filter' }, '-=0.55');
      hero.fromTo('[data-hero-underline]', { strokeDasharray: 1, strokeDashoffset: 1 }, { strokeDashoffset: 0, duration: 1.2, ease: 'power3.inOut' }, '-=0.6');
      if (rest.length) hero.from(rest, { opacity: 0, y: 24, duration: 0.9, stagger: 0.09 }, '-=1.0');

      gsap.utils.toArray<HTMLElement>('[data-reveal]').forEach((section) => {
        const items = section.querySelectorAll<HTMLElement>('[data-reveal-item]');
        const timeline = gsap.timeline({ scrollTrigger: { trigger: section, start: 'top 82%', once: true } });
        timeline.from(section, { autoAlpha: 0, y: 48, duration: 1.1, ease: 'expo.out' });
        if (items.length) {
          timeline.from(items, { autoAlpha: 0, y: 28, duration: 0.9, ease: 'expo.out', stagger: 0.07 }, '-=0.85');
        }
      });

      gsap.utils.toArray<HTMLElement>('[data-parallax]').forEach((element) => {
        const distance = Number(element.dataset.parallax) || 60;
        gsap.fromTo(
          element,
          { y: -distance / 2 },
          { y: distance / 2, ease: 'none', scrollTrigger: { trigger: element, start: 'top bottom', end: 'bottom top', scrub: true } },
        );
      });

      const heroCopy = scope.current?.querySelector('[data-hero-copy]');
      if (heroCopy) {
        gsap.to(heroCopy, {
          y: -90, autoAlpha: 0.15, scale: 0.97, ease: 'none',
          scrollTrigger: { trigger: heroCopy, start: 'top top+=80', end: 'bottom top', scrub: true },
        });
      }
      const heroMedia = scope.current?.querySelector('[data-hero-media]');
      if (heroMedia) {
        gsap.fromTo(
          heroMedia,
          { y: 80, scale: 0.92, rotateX: 12, transformPerspective: 1200, transformOrigin: '50% 0%' },
          { y: 0, scale: 1, rotateX: 0, ease: 'none', scrollTrigger: { trigger: heroMedia, start: 'top bottom', end: 'top 35%', scrub: true } },
        );
      }

      gsap.utils.toArray<HTMLElement>('[data-count]').forEach((element) => {
        const target = Number(element.dataset.count) || 0;
        const state = { value: 0 };
        element.textContent = '0';
        gsap.to(state, {
          value: target, duration: 1.4, ease: 'expo.out',
          scrollTrigger: { trigger: element, start: 'top 88%', once: true },
          onUpdate: () => { element.textContent = String(Math.round(state.value)); },
          onComplete: () => { element.textContent = String(target); },
        });
      });
    },
    { scope },
  );
}

/**
 * The "Cách học" tabs: a white pill slides to the selected tab, the screenshots cross-fade with a slight zoom,
 * and the step text rises in line by line. Under reduced motion the pill just moves and nothing else animates.
 */
export function useTabMotion(
  tabs: RefObject<HTMLElement | null>,
  shots: RefObject<HTMLElement | null>,
  copy: RefObject<HTMLElement | null>,
  active: number,
) {
  const previous = useRef(active);

  const placeIndicator = (animate: boolean) => {
    const list = tabs.current;
    const indicator = list?.querySelector<HTMLElement>('[data-tab-indicator]');
    const tab = list?.querySelectorAll<HTMLElement>('[role="tab"]')[active];
    if (!indicator || !tab) return;
    const vars = { x: tab.offsetLeft, width: tab.offsetWidth };
    if (animate && !prefersReducedMotion()) gsap.to(indicator, { ...vars, duration: 0.5, ease: 'expo.out' });
    else gsap.set(indicator, vars);
  };

  useGSAP(() => {
    const from = previous.current;
    previous.current = active;
    placeIndicator(from !== active);
    if (from === active || prefersReducedMotion()) return;

    const images = shots.current?.querySelectorAll<HTMLElement>('img');
    if (images?.[active]) gsap.fromTo(images[active], { opacity: 0, scale: 1.04 }, { opacity: 1, scale: 1, duration: 0.7, ease: 'expo.out', clearProps: 'opacity,transform' });
    if (images?.[from]) gsap.fromTo(images[from], { opacity: 1 }, { opacity: 0, duration: 0.4, ease: 'power2.out', clearProps: 'opacity' });

    const lines = copy.current ? Array.from(copy.current.children).flatMap((child) => child.tagName === 'UL' ? Array.from(child.children) : [child]) : [];
    gsap.fromTo(lines, { opacity: 0, y: 14 }, { opacity: 1, y: 0, duration: 0.55, ease: 'expo.out', stagger: 0.05, clearProps: 'opacity,transform' });
  }, { dependencies: [active] });

  // Keep the pill on its tab when fonts load or the window resizes.
  useEffect(() => {
    const onResize = () => placeIndicator(false);
    window.addEventListener('resize', onResize);
    void document.fonts?.ready.then(onResize);
    return () => window.removeEventListener('resize', onResize);
  });
}

/** Opens an FAQ answer by growing its height. Called after the native <details> has opened. */
export function expandFaq(details: HTMLDetailsElement) {
  const body = details.querySelector<HTMLElement>('[data-faq-body]');
  if (!body || prefersReducedMotion()) return;
  gsap.fromTo(body, { height: 0, opacity: 0 }, { height: 'auto', opacity: 1, duration: 0.5, ease: 'expo.out', clearProps: 'height,opacity' });
}

/** Closes an FAQ answer smoothly, then closes the <details>. Returns false when it did not animate (reduced motion). */
export function collapseFaq(details: HTMLDetailsElement): boolean {
  const body = details.querySelector<HTMLElement>('[data-faq-body]');
  if (!body || prefersReducedMotion()) return false;
  gsap.to(body, {
    height: 0, opacity: 0, duration: 0.35, ease: 'power2.inOut',
    onComplete: () => { details.open = false; gsap.set(body, { clearProps: 'height,opacity' }); },
  });
  return true;
}
