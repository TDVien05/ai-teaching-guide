/** True when the user asked the system to reduce motion. Every animation in the app must respect this. */
export function prefersReducedMotion(): boolean {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
}
