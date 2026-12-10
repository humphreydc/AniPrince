// Sign in (email or mobile number + password, or Google), create a customer account, reset a
// password, and finish signing up after a first Google sign-in. Like the app, the website only
// creates CUSTOMER accounts; the co-op creates farmer, courier and staff accounts.
import * as F from 'firebase/firestore';
import {
  signInWithEmailAndPassword, createUserWithEmailAndPassword, sendPasswordResetEmail, sendEmailVerification,
  signInWithCustomToken, signInWithPopup, GoogleAuthProvider, signOut, updateProfile,
} from 'firebase/auth';
import { h, clear, icon, googleIcon, busy, errorText, field, banner, toast } from '../dom.js';
import { t } from '../i18n.js';
import { auth, db } from '../firebase.js';
import { state } from '../store.js';
import { go, nextFrom } from '../nav.js';
import { validPhone, cleanPhone, validEmail, clean } from '../format.js';
import { setTitle } from '../ui.js';
import { phoneLogin } from '../api/server.js';

function shell(view, art, form) {
  clear(view, h('div', { class: 'auth' },
    h('div', { class: 'auth-art', style: `background-image:url(${art.img})` }, h('div', h('h2', art.title), h('p', art.body))),
    h('div', { class: 'auth-form' }, form)));
  setTimeout(() => form.querySelector('input')?.focus(), 40);
}

function passwordInput(attrs) {
  const input = h('input', { type: 'password', ...attrs });
  const toggle = h('button', { type: 'button', class: 'icon-btn', 'aria-label': t('showPassword'), 'aria-pressed': 'false', onclick: () => {
    const show = input.type === 'password';
    input.type = show ? 'text' : 'password';
    toggle.setAttribute('aria-pressed', String(show));
    toggle.setAttribute('aria-label', show ? t('hidePassword') : t('showPassword'));
  } }, icon('lock'));
  return { input, el: h('div', { class: 'pw' }, input, toggle) };
}

function after(query) {
  state.holdRoute = false;
  go(nextFrom(query, 'shop'));
}

function googleButton(msg, query) {
  const btn = h('button', { type: 'button', class: 'btn ghost block google-btn' }, googleIcon(), t('continueGoogle'));
  btn.addEventListener('click', () => busy(btn, async () => {
    state.holdRoute = true;
    try {
      const cred = await signInWithPopup(auth, new GoogleAuthProvider());
      const snap = await F.getDoc(F.doc(db, 'users', cred.user.uid));
      state.holdRoute = false;
      if (!snap.exists()) go(`finish-signup?next=${encodeURIComponent(nextFrom(query, 'shop'))}`);
      else after(query);
    } catch (e) {
      state.holdRoute = false;
      banner(msg, 'error', errorText(e));
    }
  }));
  return btn;
}

export async function login(view, { query }) {
  setTitle(t('signIn'));
  if (state.user && state.profile) { go(nextFrom(query, 'shop')); return; }
  const who = h('input', { type: 'text', autocomplete: 'username', required: true, placeholder: t('emailOrMobileHint'), inputmode: 'email' });
  const pw = passwordInput({ autocomplete: 'current-password', required: true });
  const msg = h('div', { class: 'hidden' });
  const submit = h('button', { type: 'submit', class: 'btn primary lg block' }, t('signIn'));
  const form = h('form', { novalidate: true, onsubmit: (e) => {
    e.preventDefault();
    busy(submit, async () => {
      banner(msg, null, '');
      const id = who.value.trim();
      if (!id || !pw.input.value) { banner(msg, 'error', t('errFillLogin')); return; }
      state.holdRoute = true;
      try {
        if (id.includes('@')) {
          await signInWithEmailAndPassword(auth, id, pw.input.value);
        } else {
          if (!validPhone(cleanPhone(id)) && !/^(\+?63|0)?9\d{9}$/.test(id.replace(/[\s()-]/g, ''))) {
            state.holdRoute = false;
            banner(msg, 'error', t('errEmailOrPhone'));
            return;
          }
          const { token } = await phoneLogin(id, pw.input.value);
          await signInWithCustomToken(auth, token);
        }
        toast(t('welcomeBack'));
        after(query);
      } catch (err) {
        state.holdRoute = false;
        banner(msg, 'error', errorText(err));
      }
    });
  } },
  h('h1', t('signInTitle')), h('p', { class: 'muted' }, t('signInSub')),
  msg, field(t('emailOrMobile'), who), field(t('password'), pw.el),
  h('div', { class: 'spread' }, h('span'), h('a', { href: '#/forgot' }, t('forgotPassword'))),
  submit, h('div', { class: 'or' }, t('or')), googleButton(msg, query),
  h('p', { class: 'muted', style: 'text-align:center' }, t('noAccount'), ' ', h('a', { href: `#/register${query.get('next') ? `?next=${encodeURIComponent(query.get('next'))}` : ''}` }, t('createAccount'))),
  h('p', { class: 'muted small', style: 'text-align:center' }, t('farmerLoginNote')));
  shell(view, { img: 'img/market-800.jpg', title: t('authArtTitle'), body: t('authArtBody') }, form);
}

export async function register(view, { query }) {
  setTitle(t('createAccount'));
  if (state.user && state.profile) { go(nextFrom(query, 'shop')); return; }
  const name = h('input', { autocomplete: 'name', maxlength: 100, required: true });
  const email = h('input', { type: 'email', autocomplete: 'email', maxlength: 200, required: true });
  const phone = h('input', { inputmode: 'tel', autocomplete: 'tel', maxlength: 16, required: true, placeholder: '09171234567' });
  const pw = passwordInput({ autocomplete: 'new-password', minlength: 8, required: true });
  const pw2 = passwordInput({ autocomplete: 'new-password', minlength: 8, required: true });
  const agree = h('input', { type: 'checkbox', class: 'check', id: 'agree' });
  const msg = h('div', { class: 'hidden' });
  const submit = h('button', { type: 'submit', class: 'btn primary lg block' }, t('createAccount'));
  const form = h('form', { novalidate: true, onsubmit: (e) => {
    e.preventDefault();
    busy(submit, async () => {
      banner(msg, null, '');
      const fullName = clean(name.value, 100);
      const ph = cleanPhone(phone.value);
      const mail = email.value.trim();
      const bad = (el, ok) => el.setAttribute('aria-invalid', String(!ok));
      bad(name, !!fullName); bad(email, validEmail(mail)); bad(phone, validPhone(ph)); bad(pw.input, pw.input.value.length >= 8);
      if (!fullName) return banner(msg, 'error', t('errName'));
      if (!validEmail(mail)) return banner(msg, 'error', t('errEmail'));
      if (!validPhone(ph)) return banner(msg, 'error', t('errPhone'));
      if (pw.input.value.length < 8) return banner(msg, 'error', t('errWeakPassword'));
      if (pw.input.value !== pw2.input.value) return banner(msg, 'error', t('errPasswordsDiffer'));
      if (!agree.checked) return banner(msg, 'error', t('errAgree'));
      state.holdRoute = true;
      try {
        const cred = await createUserWithEmailAndPassword(auth, mail, pw.input.value);
        await createCustomer(cred.user, { fullName, phone: ph, email: mail });
        updateProfile(cred.user, { displayName: fullName }).catch(() => null);
        sendEmailVerification(cred.user).catch(() => null);
        toast(t('welcomeNew', fullName.split(' ')[0]));
        after(query);
      } catch (err) {
        state.holdRoute = false;
        banner(msg, 'error', errorText(err));
      }
      return undefined;
    });
  } },
  h('h1', t('registerTitle')), h('p', { class: 'muted' }, t('registerSub')),
  msg, field(t('fullName'), name), field(t('email'), email), field(t('mobile'), phone, { hint: t('phoneHint') }),
  field(t('password'), pw.el, { hint: t('passwordHint') }), field(t('confirmPassword'), pw2.el),
  h('label', { class: 'row', for: 'agree', style: 'align-items:flex-start;flex-wrap:nowrap' }, agree, h('span', { class: 'small muted' }, t('agreeText'))),
  submit, h('div', { class: 'or' }, t('or')), googleButton(msg, query),
  h('p', { class: 'muted', style: 'text-align:center' }, t('haveAccount'), ' ', h('a', { href: '#/login' }, t('signIn'))));
  shell(view, { img: 'img/farmer-800.jpg', title: t('registerArtTitle'), body: t('registerArtBody') }, form);
}

/** users/{uid} for a new customer, exactly as the app's sign-up writes it. */
async function createCustomer(user, { fullName, phone, email }) {
  await F.setDoc(F.doc(db, 'users', user.uid), {
    role: 'CUSTOMER', fullName, email: email ?? user.email ?? null, phone, photoUrl: null, active: true,
    isBusiness: false, businessName: null, createdAt: F.serverTimestamp(), updatedAt: F.serverTimestamp(),
  });
}

export async function forgot(view) {
  setTitle(t('forgotPassword'));
  const email = h('input', { type: 'email', autocomplete: 'email', required: true });
  const msg = h('div', { class: 'hidden' });
  const submit = h('button', { type: 'submit', class: 'btn primary lg block' }, t('sendResetLink'));
  const form = h('form', { novalidate: true, onsubmit: (e) => {
    e.preventDefault();
    busy(submit, async () => {
      const mail = email.value.trim();
      if (!validEmail(mail)) { banner(msg, 'error', t('errEmail')); return; }
      try {
        await sendPasswordResetEmail(auth, mail);
      } catch (err) {
        if (err?.code === 'auth/too-many-requests' || err?.code === 'auth/network-request-failed') { banner(msg, 'error', errorText(err)); return; }
      }
      banner(msg, 'ok', t('resetSentIfAccount'));
    });
  } },
  h('h1', t('forgotTitle')), h('p', { class: 'muted' }, t('forgotSub')), msg, field(t('email'), email), submit,
  h('p', { class: 'muted small' }, t('forgotPhoneNote')),
  h('p', { style: 'text-align:center' }, h('a', { href: '#/login' }, t('backToSignIn'))));
  shell(view, { img: 'img/market-800.jpg', title: t('authArtTitle'), body: t('authArtBody') }, form);
}

export async function finish(view, { query }) {
  setTitle(t('finishTitle'));
  if (!state.user) { go('login'); return; }
  if (state.profile) { go(nextFrom(query, 'shop')); return; }
  const name = h('input', { autocomplete: 'name', maxlength: 100, value: state.user.displayName ?? '' });
  const phone = h('input', { inputmode: 'tel', autocomplete: 'tel', maxlength: 16, placeholder: '09171234567' });
  const msg = h('div', { class: 'hidden' });
  const submit = h('button', { type: 'submit', class: 'btn primary lg block' }, t('finishCta'));
  const form = h('form', { novalidate: true, onsubmit: (e) => {
    e.preventDefault();
    busy(submit, async () => {
      const fullName = clean(name.value, 100);
      const ph = cleanPhone(phone.value);
      if (!fullName) { banner(msg, 'error', t('errName')); return; }
      if (!validPhone(ph)) { banner(msg, 'error', t('errPhone')); return; }
      state.holdRoute = true;
      try {
        await createCustomer(state.user, { fullName, phone: ph });
        toast(t('welcomeNew', fullName.split(' ')[0]));
        after(query);
      } catch (err) {
        state.holdRoute = false;
        banner(msg, 'error', errorText(err));
      }
    });
  } },
  h('h1', t('finishTitle')), h('p', { class: 'muted' }, t('finishSub', state.user.email ?? '')), msg,
  field(t('fullName'), name), field(t('mobile'), phone, { hint: t('phoneHint') }), submit,
  h('button', { type: 'button', class: 'link', onclick: async () => { await signOut(auth); go(''); } }, t('useAnotherAccount')));
  shell(view, { img: 'img/farmer-800.jpg', title: t('registerArtTitle'), body: t('registerArtBody') }, form);
}
