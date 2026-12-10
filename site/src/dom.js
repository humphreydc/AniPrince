// Tiny DOM helpers: element builder, icons, toasts, dialogs, busy buttons, error text.
import { ICONS, GOOGLE } from './icons.js';
import { t } from './i18n.js';

const SVG = 'http://www.w3.org/2000/svg';

/**
 * h('a', { href: '#/shop', class: 'btn' }, 'Shop', child, [more]) builds an element.
 * Attributes: on* functions become listeners, `class`, `style` (string), booleans toggle,
 * null/undefined/false are skipped. Children: strings, nodes, arrays, null.
 */
export function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  if (attrs && (typeof attrs !== 'object' || attrs instanceof Node || Array.isArray(attrs))) {
    children.unshift(attrs);
    attrs = null;
  }
  for (const [k, v] of Object.entries(attrs ?? {})) {
    if (v == null || v === false) continue;
    if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'class') el.className = v;
    else if (k === 'dataset') Object.assign(el.dataset, v);
    else if (k === 'value' && 'value' in el) el.value = v;
    else if (v === true) el.setAttribute(k, '');
    else el.setAttribute(k, String(v));
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const c of children.flat(Infinity)) {
    if (c == null || c === false || c === true) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

export function clear(el, ...children) {
  el.replaceChildren();
  append(el, children);
  return el;
}

/** An inline SVG icon from icons.js, coloured by CSS (currentColor). */
export function icon(name, cls = '') {
  const def = ICONS[name];
  const svg = document.createElementNS(SVG, 'svg');
  svg.setAttribute('viewBox', def?.vb ?? '0 0 24 24');
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('focusable', 'false');
  svg.setAttribute('class', `ic ${cls}`.trim());
  for (const d of def?.d ?? []) {
    const p = document.createElementNS(SVG, 'path');
    p.setAttribute('d', d);
    p.setAttribute('fill', 'currentColor');
    svg.append(p);
  }
  return svg;
}

export function googleIcon() {
  const svg = document.createElementNS(SVG, 'svg');
  svg.setAttribute('viewBox', GOOGLE.vb);
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('class', 'ic');
  for (const [fill, d] of GOOGLE.paths) {
    const p = document.createElementNS(SVG, 'path');
    p.setAttribute('d', d);
    p.setAttribute('fill', fill);
    svg.append(p);
  }
  return svg;
}

// ------------------------------------------------------------------ toasts

export function toast(message, kind = 'ok') {
  const root = document.getElementById('toast-root');
  if (!root) return;
  const el = h('div', { class: `toast ${kind}`, role: kind === 'error' ? 'alert' : 'status' }, message);
  root.append(el);
  setTimeout(() => el.classList.add('out'), 3800);
  setTimeout(() => el.remove(), 4300);
}

// ------------------------------------------------------------------ busy buttons

/**
 * Runs fn while the button shows a spinner (its label stays, like the app's Busy.set) and is
 * disabled, so a second click can't send the same thing twice. Returns fn's result.
 */
export async function busy(button, fn) {
  if (button?.dataset.busy === '1') return undefined;
  if (button) {
    button.dataset.busy = '1';
    button.disabled = true;
    button.classList.add('is-busy');
    button.setAttribute('aria-busy', 'true');
  }
  try {
    return await fn();
  } finally {
    if (button) {
      delete button.dataset.busy;
      button.disabled = false;
      button.classList.remove('is-busy');
      button.removeAttribute('aria-busy');
    }
  }
}

// ------------------------------------------------------------------ dialogs

/**
 * Opens a dialog. build(close) returns the body; resolves with whatever close(value) is given
 * (undefined when dismissed with Esc, the X or a click outside).
 */
export function dialog(title, build, { wide = false } = {}) {
  return new Promise((resolve) => {
    const root = document.getElementById('modal-root');
    let done = false;
    const prevFocus = document.activeElement;
    const close = (value) => {
      if (done) return;
      done = true;
      document.removeEventListener('keydown', onKey);
      back.remove();
      document.body.classList.remove('modal-open');
      prevFocus?.focus?.();
      resolve(value);
    };
    const onKey = (e) => {
      if (e.key === 'Escape') close(undefined);
      if (e.key === 'Tab') trapFocus(e, box);
    };
    const box = h('div', { class: `modal${wide ? ' wide' : ''}`, role: 'dialog', 'aria-modal': 'true', 'aria-label': title },
      h('div', { class: 'modal-head' }, h('h2', title),
        h('button', { type: 'button', class: 'icon-btn', 'aria-label': t('close'), onclick: () => close(undefined) }, icon('close'))),
      h('div', { class: 'modal-body' }, build(close)));
    const back = h('div', { class: 'modal-back', onmousedown: (e) => { if (e.target === back) close(undefined); } }, box);
    root.append(back);
    document.body.classList.add('modal-open');
    document.addEventListener('keydown', onKey);
    setTimeout(() => (box.querySelector('[autofocus], input, textarea, select, button.primary') ?? box.querySelector('button'))?.focus(), 30);
  });
}

function trapFocus(e, box) {
  const f = [...box.querySelectorAll('a[href], button:not([disabled]), input, textarea, select, [tabindex]:not([tabindex="-1"])')];
  if (!f.length) return;
  const first = f[0];
  const last = f[f.length - 1];
  if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
  else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
}

/** Yes/no question. Resolves true only when the main button is pressed. */
export function confirmBox(title, message, { yes = t('ok'), no = t('cancel'), danger = false } = {}) {
  return dialog(title, (close) => h('div', { class: 'stack' },
    h('p', { class: 'muted' }, message),
    h('div', { class: 'actions' },
      h('button', { type: 'button', class: 'btn ghost', onclick: () => close(false) }, no),
      h('button', { type: 'button', class: `btn ${danger ? 'danger' : 'primary'}`, onclick: () => close(true) }, yes))));
}

// ------------------------------------------------------------------ forms

let fieldSeq = 0;
/** A labelled form field; `control` is an input/select/textarea. */
export function field(label, control, { hint, error } = {}) {
  // A wrapped control (password with a show button) labels its inner input.
  const input = control.matches('input, select, textarea') ? control : (control.querySelector('input, select, textarea') ?? control);
  const id = input.id || `f${++fieldSeq}`;
  input.id = id;
  const hintEl = hint ? h('div', { class: 'hint', id: `${id}-hint` }, hint) : null;
  if (hintEl) input.setAttribute('aria-describedby', hintEl.id);
  return h('div', { class: 'field' }, h('label', { for: id }, label), control, hintEl,
    error ? h('div', { class: 'field-error' }, error) : null);
}

/** Shows a message in a form's banner element (kind: error | ok | info), or hides it. */
export function banner(el, kind, text) {
  if (!text) {
    el.className = 'hidden';
    el.textContent = '';
    return;
  }
  el.className = `banner ${kind}`;
  el.setAttribute('role', kind === 'error' ? 'alert' : 'status');
  el.textContent = text;
}

// ------------------------------------------------------------------ errors

/** Firebase and app errors as a sentence the customer understands. */
export function errorText(e) {
  const code = e?.code ?? '';
  const known = {
    'auth/invalid-credential': 'errWrongLogin',
    'auth/wrong-password': 'errWrongLogin',
    'auth/user-not-found': 'errWrongLogin',
    'auth/invalid-email': 'errEmail',
    'auth/email-already-in-use': 'errEmailUsed',
    'auth/weak-password': 'errWeakPassword',
    'auth/too-many-requests': 'errTooMany',
    'auth/network-request-failed': 'errNetwork',
    'auth/popup-closed-by-user': 'errPopupClosed',
    'auth/cancelled-popup-request': 'errPopupClosed',
    'auth/popup-blocked': 'errPopupBlocked',
    'auth/unauthorized-domain': 'errDomain',
    'auth/operation-not-allowed': 'errProviderOff',
    'auth/account-exists-with-different-credential': 'errEmailUsed',
    'auth/requires-recent-login': 'errRecentLogin',
    'permission-denied': 'errDenied',
    unavailable: 'errNetwork',
    'deadline-exceeded': 'errNetwork',
    aborted: 'errBusy',
    'failed-precondition': 'errSetup',
    'resource-exhausted': 'errTooMany',
  };
  if (e?.userMessage) return e.userMessage;
  if (known[code]) return t(known[code]);
  if (!navigator.onLine) return t('errNetwork');
  console.error(e);
  return t('errGeneric');
}

/** An Error whose message is shown to the customer as it is. */
export function userError(message) {
  return Object.assign(new Error(message), { userMessage: message });
}
