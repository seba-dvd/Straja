// Applies the saved theme before the first paint. A separate file because the CSP forbids inline scripts.
(function () {
  try {
    var theme = localStorage.getItem('straja.theme');
    if (theme === 'light' || theme === 'dark') document.documentElement.dataset.theme = theme;
  } catch (e) {
    /* Storage blocked: follow the system theme. */
  }
})();
