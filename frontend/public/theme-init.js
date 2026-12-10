// Runs before first paint (loaded as a classic script in <head>, so the CSP `script-src 'self'` allows it).
// Keep the storage key and logic in sync with src/lib/theme.ts.
(function () {
  try {
    var mode = localStorage.getItem('study-guide-theme');
    var dark = mode === 'dark' || ((mode === null || mode === 'system') && window.matchMedia('(prefers-color-scheme: dark)').matches);
    if (dark) document.documentElement.classList.add('dark');
  } catch (e) { /* storage blocked: stay on the light theme */ }
})();
