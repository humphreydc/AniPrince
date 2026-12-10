// English and Tagalog, like the app. Every key in strings/en.js must also be in strings/tl.js
// (test/i18n.test.js checks). Placeholders are {0}, {1}, ...
import { EN } from './strings/en.js';
import { TL } from './strings/tl.js';

const KEY = 'aniprince.lang';
const TABLES = { en: EN, tl: TL };

function initial() {
  try {
    const saved = localStorage.getItem(KEY);
    if (saved && TABLES[saved]) return saved;
  } catch {
    // storage blocked
  }
  return 'en';
}

let lang = typeof localStorage === 'undefined' ? 'en' : initial();

export const getLang = () => lang;

export function setLang(next) {
  if (!TABLES[next]) return;
  lang = next;
  try {
    localStorage.setItem(KEY, next);
  } catch {
    // storage blocked: the choice lasts for this visit
  }
  if (typeof document !== 'undefined') document.documentElement.lang = next === 'tl' ? 'fil' : 'en';
}

export function t(key, ...args) {
  // English singulars ("1 item") live under key_one; Tagalog needs none.
  const s = (args[0] === 1 ? TABLES[lang][`${key}_one`] : null) ?? TABLES[lang][key] ?? EN[key];
  if (s == null) {
    if (typeof console !== 'undefined') console.warn('Missing string', key);
    return key;
  }
  return args.length ? s.replace(/\{(\d+)\}/g, (m, i) => (args[i] ?? '')) : s;
}

/** Arrays (lists of choices) are stored as strings joined by "|". */
export const tList = (key) => t(key).split('|');
