// Small DOM toolkit: element builder, icons, toasts, dialogs, a paged and searchable table, badges.
import { PAYMENT_STATUS, STATUS, PAYMENT_METHOD, FULFILLMENT } from '../domain/core.js';

/** h('div', { class: 'x', onclick }, child, 'text', [more]) */
export function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  if (attrs && (typeof attrs !== 'object' || attrs instanceof Node || Array.isArray(attrs))) {
    children.unshift(attrs);
    attrs = null;
  }
  for (const [k, v] of Object.entries(attrs ?? {})) {
    if (v == null || v === false) continue;
    if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2), v);
    else if (k === 'class') el.className = v;
    else if (k === 'html') el.innerHTML = v; // only ever used with our own static SVG markup
    else if (k === 'value') el.value = v;
    else if (k === 'checked' || k === 'disabled' || k === 'selected') el[k] = !!v;
    else if (k === 'dataset') Object.assign(el.dataset, v);
    else el.setAttribute(k, v === true ? '' : v);
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const c of children.flat(Infinity)) {
    if (c == null || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

export function clear(el, ...children) {
  el.replaceChildren();
  append(el, children);
  return el;
}

const ICONS = {
  dashboard: '<path d="M3 13h8V3H3zm0 8h8v-6H3zm10 0h8V11h-8zm0-18v6h8V3z"/>',
  intake: '<path d="M20 8h-3V4H3c-1.1 0-2 .9-2 2v11h2c0 1.66 1.34 3 3 3s3-1.34 3-3h6c0 1.66 1.34 3 3 3s3-1.34 3-3h2v-5zM6 18.5c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5m13.5-9 1.96 2.5H17V9.5zm-1.5 9c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5"/>',
  products: '<path d="M21.41 11.58 12.41 2.58A2 2 0 0 0 11 2H4c-1.1 0-2 .9-2 2v7c0 .55.22 1.05.59 1.42l9 9c.36.36.86.58 1.41.58s1.05-.22 1.41-.59l7-7c.37-.36.59-.86.59-1.41s-.23-1.06-.59-1.42M5.5 7C4.67 7 4 6.33 4 5.5S4.67 4 5.5 4 7 4.67 7 5.5 6.33 7 5.5 7"/>',
  orders: '<path d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2m-7 14H7v-2h5zm5-4H7v-2h10zm0-4H7V7h10z"/>',
  payments: '<path d="M20 4H4c-1.11 0-1.99.89-1.99 2L2 18c0 1.11.89 2 2 2h16c1.11 0 2-.89 2-2V6c0-1.11-.89-2-2-2m0 14H4v-6h16zm0-10H4V6h16z"/>',
  unsold: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2m1 15h-2v-2h2zm0-4h-2V7h2z"/>',
  payouts: '<path d="M11.8 10.9c-2.27-.59-3-1.2-3-2.15 0-1.09 1.01-1.85 2.7-1.85 1.78 0 2.44.85 2.5 2.1h2.21c-.07-1.72-1.12-3.3-3.21-3.81V3h-3v2.16c-1.94.42-3.5 1.68-3.5 3.61 0 2.31 1.91 3.46 4.7 4.13 2.5.6 3 1.48 3 2.41 0 .69-.49 1.79-2.7 1.79-2.06 0-2.87-.92-2.98-2.1h-2.2c.12 2.19 1.76 3.42 3.68 3.83V21h3v-2.15c1.95-.37 3.5-1.5 3.5-3.55 0-2.84-2.43-3.81-4.7-4.4"/>',
  donations: '<path d="m12 21.35-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54z"/>',
  farmers: '<path d="M2 20h20v2H2zM12 2 2 9v2h20V9zm-6 11h2v6H6zm5 0h2v6h-2zm5 0h2v6h-2z"/>',
  customers: '<path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5s-3 1.34-3 3 1.34 3 3 3m-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5 5 6.34 5 8s1.34 3 3 3m0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5m8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5"/>',
  reports: '<path d="M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zm5.6 8H19v6h-2.8z"/>',
  settings: '<path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.488.488 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6"/>',
  community: '<path d="M21 6h-2v9H6v2c0 .55.45 1 1 1h11l4 4V7c0-.55-.45-1-1-1zm-4 6V3c0-.55-.45-1-1-1H3c-.55 0-1 .45-1 1v14l4-4h10c.55 0 1-.45 1-1z"/>',
  flag: '<path d="M14.4 6 14 4H5v17h2v-7h5.6l.4 2h7V6z"/>',
  reviews: '<path d="M12 17.27 18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z"/>',
  couriers: '<path d="M20 8h-3V4H3c-1.1 0-2 .9-2 2v11h2c0 1.66 1.34 3 3 3s3-1.34 3-3h6c0 1.66 1.34 3 3 3s3-1.34 3-3h2v-5zM6 18.5c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5m13.5-9 1.96 2.5H17V9.5zM18 18.5c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5"/>',
  staff: '<path d="M12 1 3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5zm0 10.99h7c-.53 4.12-3.28 7.79-7 8.94V12H5V6.3l7-3.11z"/>',
  search: '<path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14"/>',
  menu: '<path d="M3 18h18v-2H3zm0-5h18v-2H3zm0-7v2h18V6z"/>',
  print: '<path d="M19 8H5c-1.66 0-3 1.34-3 3v6h4v4h12v-4h4v-6c0-1.66-1.34-3-3-3m-3 11H8v-5h8zm3-7c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1m-1-9H6v4h12z"/>',
  download: '<path d="M19 9h-4V3H9v6H5l7 7zM5 18v2h14v-2z"/>',
  close: '<path d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/>',
  back: '<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20z"/>',
  add: '<path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6z"/>',
};

export function icon(name) {
  const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  s.setAttribute('viewBox', '0 0 24 24');
  s.setAttribute('fill', 'currentColor');
  s.setAttribute('aria-hidden', 'true');
  s.innerHTML = ICONS[name] ?? '';
  return s;
}

// ------------------------------------------------------------------ feedback

export function toast(message, kind = 'ok') {
  const t = h('div', { class: `toast ${kind}`, role: kind === 'error' ? 'alert' : 'status' }, message);
  document.getElementById('toast-root').append(t);
  setTimeout(() => t.remove(), kind === 'error' ? 7000 : 3500);
}

/** Plain words for an error from our code or from Firebase. */
export function errorText(e) {
  if (!e) return 'Something went wrong. Try again.';
  if (e.name === 'UserError' || e.constructor?.name === 'UserError') return e.message;
  const code = e.code ?? '';
  const map = {
    'permission-denied': 'That change is not allowed. Your account may be deactivated, or someone changed this record at the same time. Refresh and try again.',
    'unavailable': 'No connection to the database. Check the internet and try again.',
    'aborted': 'Someone else changed this at the same time. Try again.',
    'failed-precondition': 'The database refused this request (failed precondition). Refresh and try again.',
    'auth/invalid-credential': 'Wrong email or password.',
    'auth/wrong-password': 'Wrong email or password.',
    'auth/user-not-found': 'Wrong email or password.',
    'auth/invalid-email': 'That email doesn\'t look right.',
    'auth/too-many-requests': 'Too many tries. Wait a few minutes, then try again.',
    'auth/email-already-in-use': 'An account already uses this email.',
    'auth/weak-password': 'Choose a stronger password (at least 8 characters).',
    'auth/network-request-failed': 'No connection. Check the internet and try again.',
    'auth/requires-recent-login': 'For your security, sign out and sign in again, then retry.',
    'auth/user-disabled': 'This account is turned off.',
  };
  if (map[code]) return map[code];
  return e.message || 'Something went wrong. Try again.';
}

/** Runs an async action from a button: disables it, shows success or the error. */
export async function run(button, action, success) {
  const label = button?.textContent;
  try {
    if (button) { button.disabled = true; button.textContent = 'Working…'; }
    const out = await action();
    if (success) toast(typeof success === 'function' ? success(out) : success);
    return out;
  } catch (e) {
    console.error(e);
    toast(errorText(e), 'error');
    throw e;
  } finally {
    if (button && button.isConnected) { button.disabled = false; button.textContent = label; }
  }
}

// ------------------------------------------------------------------ dialogs

export function openModal({ title, subtitle, body, actions = [], wide = false, onClose }) {
  const root = document.getElementById('modal-root');
  const close = () => { overlay.remove(); document.removeEventListener('keydown', onKey); onClose?.(); };
  const onKey = (e) => { if (e.key === 'Escape') close(); };
  const footer = actions.length ? h('footer', actions.map((a) => {
    const b = h('button', { class: a.class ?? '', type: 'button' }, a.label);
    b.addEventListener('click', async () => {
      if (!a.onClick) { close(); return; }
      try {
        const keep = await run(b, () => a.onClick({ close, button: b }), a.success);
        if (keep !== false && a.closes !== false) close();
      } catch { /* shown as a toast; keep the dialog open */ }
    });
    return b;
  })) : null;
  const modal = h('div', { class: `modal${wide ? ' wide' : ''}`, role: 'dialog', 'aria-modal': 'true', 'aria-label': title },
    h('header', h('div', h('h2', title), subtitle ? h('p', { class: 'muted small' }, subtitle) : null),
      h('button', { class: 'ghost', type: 'button', 'aria-label': 'Close', onclick: close }, icon('close'))),
    h('div', { class: 'body' }, body),
    footer);
  const overlay = h('div', { class: 'overlay', onmousedown: (e) => { if (e.target === overlay) close(); } }, modal);
  root.append(overlay);
  document.addEventListener('keydown', onKey);
  setTimeout(() => modal.querySelector('input, select, textarea')?.focus(), 30);
  return { close, modal };
}

export function confirmDialog({ title, message, confirm = 'Confirm', danger = false, onConfirm, success }) {
  return openModal({
    title, body: [h('p', message)],
    actions: [{ label: 'Back', class: 'secondary' }, { label: confirm, class: danger ? 'danger' : '', onClick: onConfirm, success }],
  });
}

/** A dialog with a single text field (reason, note, reference). */
export function promptDialog({ title, message, label, placeholder = '', confirm = 'Save', danger = false, required = true, multiline = false, onConfirm, success, value = '' }) {
  const input = multiline ? h('textarea', { placeholder, maxlength: 300 }, value) : h('input', { placeholder, value, maxlength: 120 });
  return openModal({
    title,
    body: [message ? h('p', { class: 'muted' }, message) : null, h('label', { class: 'field' }, label, input)],
    actions: [{ label: 'Back', class: 'secondary' }, {
      label: confirm, class: danger ? 'danger' : '', success,
      onClick: () => {
        const v = input.value.trim();
        if (required && !v) { input.focus(); throw Object.assign(new Error(`${label} is required.`), { name: 'UserError' }); }
        return onConfirm(v);
      },
    }],
  });
}

export function field(label, control, hint) {
  return h('label', { class: 'field' }, label, control, hint ? h('span', { class: 'hint' }, hint) : null);
}

export function select(options, value, attrs = {}) {
  return h('select', attrs, options.map((o) => h('option', { value: o.value, selected: o.value === value }, o.label)));
}

// ------------------------------------------------------------------ table

/**
 * A table that pages (25 rows), searches and sorts in the browser. Call .update(rows) when the data
 * changes; the page, search and sort are kept.
 */
export function dataTable({ columns, rows = [], pageSize = 25, search, empty = 'Nothing here yet.', onRow, sort: initialSort }) {
  let all = rows;
  let page = 0;
  let query = '';
  let sort = initialSort ?? null;
  const tbody = h('tbody');
  const info = h('span');
  const prev = h('button', { class: 'secondary small', type: 'button', onclick: () => { page--; draw(); } }, 'Previous');
  const next = h('button', { class: 'secondary small', type: 'button', onclick: () => { page++; draw(); } }, 'Next');
  const headRow = h('tr', columns.map((c) => {
    const th = h('th', { class: [c.num ? 'num' : '', c.sort ? 'sortable' : ''].join(' ') }, c.label);
    if (c.sort) th.addEventListener('click', () => {
      sort = sort?.key === c.key ? { key: c.key, dir: -sort.dir } : { key: c.key, dir: c.num ? -1 : 1 };
      draw();
    });
    return th;
  }));
  const searchInput = search ? h('input', { type: 'search', placeholder: search.placeholder ?? 'Search', 'aria-label': 'Search',
    oninput: (e) => { query = e.target.value.trim().toLowerCase(); page = 0; draw(); } }) : null;
  const searchBox = search ? h('div', { class: 'search' }, icon('search'), searchInput) : null;

  function filtered() {
    let list = all;
    if (query && search) list = list.filter((r) => search.text(r).toLowerCase().includes(query));
    if (sort) {
      const col = columns.find((c) => c.key === sort.key);
      list = [...list].sort((a, b) => {
        const x = col.sort(a); const y = col.sort(b);
        return (x > y ? 1 : x < y ? -1 : 0) * sort.dir;
      });
    }
    return list;
  }

  function draw() {
    const list = filtered();
    const pages = Math.max(1, Math.ceil(list.length / pageSize));
    page = Math.min(Math.max(0, page), pages - 1);
    const slice = list.slice(page * pageSize, page * pageSize + pageSize);
    clear(tbody, slice.length ? slice.map((r) => {
      const tr = h('tr', { class: onRow ? 'clickable' : '' }, columns.map((c) => h('td', { class: c.num ? 'num' : (c.class ?? '') }, c.render(r))));
      if (onRow) tr.addEventListener('click', (e) => { if (!e.target.closest('button, a, input, select')) onRow(r); });
      return tr;
    }) : h('tr', h('td', { colspan: columns.length, class: 'empty' }, query ? 'No matches.' : empty)));
    info.textContent = list.length ? `${page * pageSize + 1}–${Math.min(list.length, (page + 1) * pageSize)} of ${list.length}` : '0 rows';
    prev.disabled = page === 0;
    next.disabled = page >= pages - 1;
  }

  const el = h('div', h('div', { class: 'table-wrap' }, h('table', h('thead', headRow), tbody)),
    h('div', { class: 'pager' }, info, h('div', { class: 'row' }, prev, next)));
  draw();
  return {
    el, searchBox,
    update(newRows) { all = newRows; draw(); },
    rows: () => filtered(),
    reset() { page = 0; draw(); },
  };
}

// ------------------------------------------------------------------ badges and bits

export function statusBadge(status) {
  const cls = { PENDING: 'b-gold', ACCEPTED: 'b-blue', OUT_FOR_DELIVERY: 'b-blue', READY_FOR_PICKUP: 'b-blue',
    COMPLETED: 'b-green', REJECTED: 'b-red', CANCELLED: 'b-gray' }[status] ?? 'b-gray';
  return h('span', { class: `badge ${cls}` }, STATUS[status] ?? status);
}

export function paymentBadge(ps) {
  const cls = { UNPAID: 'b-gray', PAID: 'b-green', REFUND_PENDING: 'b-red', REFUNDED: 'b-blue' }[ps] ?? 'b-gray';
  return h('span', { class: `badge ${cls}` }, PAYMENT_STATUS[ps] ?? ps);
}

export function methodText(m) { return PAYMENT_METHOD[m] ?? m ?? ''; }
export function fulfillmentText(f) { return FULFILLMENT[f] ?? f ?? ''; }

export function badge(text, cls = 'b-gray') {
  return h('span', { class: `badge ${cls}` }, text);
}

export function pageHead(title, subtitle, ...actions) {
  return h('div', { class: 'page-head' }, h('div', h('h1', title), subtitle ? h('p', subtitle) : null),
    actions.length ? h('div', { class: 'row no-print' }, actions) : null);
}

export function download(filename, text, type = 'text/csv;charset=utf-8') {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const a = h('a', { href: url, download: filename });
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/**
 * Reads an image file and shrinks it in the browser until the data URL is under maxChars.
 * Returns a JPEG (or PNG when keepPng) data URL.
 */
/** square: crop the middle square first (profile photos). */
export async function compressImage(file, { maxSide = 900, maxChars = 270000, keepPng = false, square = false } = {}) {
  if (!file.type.startsWith('image/')) throw Object.assign(new Error('Choose an image file (JPG or PNG).'), { name: 'UserError' });
  const url = URL.createObjectURL(file);
  try {
    const img = await new Promise((res, rej) => {
      const i = new Image();
      i.onload = () => res(i);
      i.onerror = () => rej(Object.assign(new Error('That image could not be opened.'), { name: 'UserError' }));
      i.src = url;
    });
    let side = maxSide;
    for (let attempt = 0; attempt < 8; attempt++) {
      const sw = square ? Math.min(img.width, img.height) : img.width;
      const sh = square ? sw : img.height;
      const sx = (img.width - sw) / 2;
      const sy = (img.height - sh) / 2;
      const scale = Math.min(1, side / Math.max(sw, sh));
      const c = document.createElement('canvas');
      c.width = Math.max(1, Math.round(sw * scale));
      c.height = Math.max(1, Math.round(sh * scale));
      const ctx = c.getContext('2d');
      ctx.fillStyle = '#fff';
      ctx.fillRect(0, 0, c.width, c.height);
      ctx.drawImage(img, sx, sy, sw, sh, 0, 0, c.width, c.height);
      const out = keepPng ? c.toDataURL('image/png') : c.toDataURL('image/jpeg', Math.max(0.45, 0.82 - attempt * 0.07));
      if (out.length <= maxChars) return out;
      side = Math.round(side * 0.82);
    }
    throw Object.assign(new Error('That image is too detailed to store. Try a smaller photo.'), { name: 'UserError' });
  } finally {
    URL.revokeObjectURL(url);
  }
}

export function printHtml(title, bodyHtml) {
  const w = window.open('', '_blank', 'width=820,height=900');
  if (!w) { toast('Allow pop-ups for this site to print.', 'error'); return; }
  w.document.write(`<!doctype html><html><head><meta charset="utf-8"><title>${escapeHtml(title)}</title>
  <style>
    body{font-family:"Segoe UI",system-ui,Arial,sans-serif;color:#15201a;margin:32px;font-size:13px}
    header{display:flex;gap:14px;align-items:center;border-bottom:3px solid #1b6b3a;padding-bottom:12px;margin-bottom:16px}
    header img{width:64px;height:52px;object-fit:contain}
    h1{font-size:20px;margin:0;color:#124a28} h2{font-size:15px;margin:18px 0 6px}
    table{width:100%;border-collapse:collapse;margin-top:8px} th,td{padding:6px 8px;border-bottom:1px solid #dce1de;text-align:left}
    th{font-size:11px;text-transform:uppercase;color:#5c6761} .num{text-align:right;white-space:nowrap}
    .kv{display:grid;grid-template-columns:max-content 1fr;gap:4px 16px} .kv span:nth-child(odd){color:#5c6761}
    .total td{font-weight:700;font-size:14px;border-top:2px solid #1b6b3a} .muted{color:#5c6761}
    footer{margin-top:28px;color:#5c6761;font-size:11px;border-top:1px solid #dce1de;padding-top:8px}
    @media print{button{display:none} body{margin:12mm}}
  </style></head><body>${bodyHtml}
  <p><button onclick="window.print()">Print</button></p></body></html>`);
  w.document.close();
  w.focus();
}

export function escapeHtml(s) {
  return String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
