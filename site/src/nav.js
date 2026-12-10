// Moving between pages (hash routes). Kept apart from main.js so pages can import it.
export function go(path) {
  const next = `#/${String(path).replace(/^#?\/?/, '')}`;
  if (location.hash === next) window.dispatchEvent(new Event('reroute'));
  else location.hash = next;
}

/** The ?next= page after signing in, limited to this site's own routes. */
export function nextFrom(query, fallback = '') {
  const n = query.get('next') ?? '';
  if (!n) return fallback;
  return /^[a-z0-9/_?=&%.-]*$/i.test(n) && !n.startsWith('/') && !n.includes('//') ? n : fallback;
}
