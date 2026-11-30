// Applies the saved (or system) theme before first paint to avoid a flash.
// Kept as a separate file because the server's CSP forbids inline scripts.
try {
  var t = localStorage.getItem('cp_theme');
  if (!t) t = matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  document.documentElement.dataset.theme = t;
} catch (e) { /* ignore */ }
