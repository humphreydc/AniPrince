// Account: profile details (the same fields as the app's Edit profile), delivery addresses,
// language, password, my donations and sign out.
import * as F from 'firebase/firestore';
import { signOut, sendPasswordResetEmail } from 'firebase/auth';
import { h, clear, icon, toast, busy, errorText, dialog, confirmBox, field, banner } from '../dom.js';
import { t, getLang, setLang } from '../i18n.js';
import { state, isBuyer } from '../store.js';
import { auth, db } from '../firebase.js';
import { go } from '../nav.js';
import { CONFIG } from '../config.js';
import { validPhone, cleanPhone, clean, initials, peso, dateText, toDate } from '../format.js';
import { pageHead, setTitle } from '../ui.js';
import { addresses, saveAddress, deleteAddress, saveProfile } from '../api/shop.js';

export function addressText(a) {
  return [a.street, a.barangay, a.municipality, a.province, a.postalCode].filter(Boolean).join(', ');
}

/** Add or edit a delivery address. Resolves with the saved id, or undefined when closed. */
export function addressDialog(existing, profile) {
  return dialog(existing ? t('editAddress') : t('addAddress'), (close) => {
    const v = existing ?? {};
    const inp = (name, attrs = {}) => h('input', { name, value: v[name] ?? '', ...attrs });
    const f = {
      label: inp('label', { maxlength: 40, placeholder: t('addrLabelHint') }),
      recipientName: inp('recipientName', { maxlength: 100, required: true, value: v.recipientName ?? profile?.fullName ?? '', autocomplete: 'name' }),
      phone: inp('phone', { maxlength: 16, required: true, inputmode: 'tel', value: v.phone ?? profile?.phone ?? '', autocomplete: 'tel', placeholder: '09171234567' }),
      street: inp('street', { maxlength: 150, required: true, autocomplete: 'address-line1' }),
      barangay: inp('barangay', { maxlength: 80 }),
      municipality: inp('municipality', { maxlength: 80, required: true, autocomplete: 'address-level2' }),
      province: inp('province', { maxlength: 80, required: true, autocomplete: 'address-level1' }),
      postalCode: inp('postalCode', { maxlength: 10, inputmode: 'numeric', autocomplete: 'postal-code' }),
      notes: h('textarea', { class: 'input', name: 'notes', maxlength: 200, rows: 2, placeholder: t('addrNotesHint') }),
    };
    f.notes.value = v.notes ?? '';
    const msg = h('div', { class: 'hidden' });
    const save = h('button', { type: 'submit', class: 'btn primary' }, t('saveAddress'));
    return h('form', { class: 'stack', novalidate: true, onsubmit: (e) => {
      e.preventDefault();
      busy(save, async () => {
        const data = Object.fromEntries(Object.entries(f).map(([k, el]) => [k, el.value]));
        data.phone = cleanPhone(data.phone);
        for (const k of ['recipientName', 'street', 'municipality', 'province']) {
          f[k].setAttribute('aria-invalid', String(!data[k].trim()));
        }
        f.phone.setAttribute('aria-invalid', String(!validPhone(data.phone)));
        if (!data.recipientName.trim() || !data.street.trim() || !data.municipality.trim() || !data.province.trim()) {
          banner(msg, 'error', t('errFillRequired'));
          return;
        }
        if (!validPhone(data.phone)) { banner(msg, 'error', t('errPhone')); return; }
        try {
          close(await saveAddress(existing?.id ?? null, data));
          toast(t('addressSaved'));
        } catch (err) {
          banner(msg, 'error', errorText(err));
        }
      });
    } },
    h('div', { class: 'form-grid' },
      field(t('addrLabel'), f.label), field(t('recipient'), f.recipientName),
      field(t('mobile'), f.phone), field(t('postalCode'), f.postalCode),
      h('div', { class: 'full' }, field(t('street'), f.street)),
      field(t('barangay'), f.barangay), field(t('municipality'), f.municipality),
      h('div', { class: 'full' }, field(t('province'), f.province)),
      h('div', { class: 'full' }, field(t('addrNotes'), f.notes))),
    msg,
    h('div', { class: 'actions' }, h('button', { type: 'button', class: 'btn ghost', onclick: () => close(undefined) }, t('cancel')), save));
  }, { wide: true });
}

const GENDERS = ['Female', 'Male', 'Non-binary', 'Prefer not to say'];

export async function render(view) {
  setTitle(t('navAccount'));
  const p = state.profile;
  if (!p) return;

  // profile form
  const name = h('input', { value: p.fullName ?? '', maxlength: 100, autocomplete: 'name', required: true });
  const phone = h('input', { value: p.phone ?? '', maxlength: 16, inputmode: 'tel', autocomplete: 'tel', placeholder: '09171234567' });
  const birth = h('input', { type: 'date', value: p.birthDate ?? '', max: new Date().toISOString().slice(0, 10) });
  const gender = h('select', h('option', { value: '' }, t('notSet')), GENDERS.map((g) => h('option', { value: g, selected: p.gender === g }, t(`gender_${g.replace(/\W/g, '')}`))));
  const bio = h('textarea', { class: 'input', maxlength: 200, rows: 3, placeholder: t('bioHint') });
  bio.value = p.bio ?? '';
  const msg = h('div', { class: 'hidden' });
  const save = h('button', { type: 'submit', class: 'btn primary' }, t('saveChanges'));
  const staff = ['STAFF', 'ADMIN'].includes(p.role);
  const profileForm = h('form', { class: 'card stack', novalidate: true, onsubmit: (e) => {
    e.preventDefault();
    busy(save, async () => {
      const fullName = clean(name.value, 100);
      const ph = cleanPhone(phone.value);
      if (!fullName) { banner(msg, 'error', t('errName')); return; }
      if (!(staff && !ph) && !validPhone(ph)) { banner(msg, 'error', t('errPhone')); return; }
      try {
        await saveProfile({ fullName, phone: ph || null, birthDate: birth.value || null, gender: gender.value || null, bio: clean(bio.value, 200) });
        banner(msg, 'ok', t('profileSaved'));
      } catch (err) {
        banner(msg, 'error', errorText(err));
      }
    });
  } },
  h('div', { class: 'row', style: 'gap:16px' }, h('span', { class: 'avatar lg' }, initials(p.fullName)),
    h('div', h('h3', p.fullName), h('div', { class: 'muted small' }, state.user.email || p.phone || ''),
      h('span', { class: 'pill neutral', style: 'margin-top:6px' }, t(`role_${p.role}`)))),
  h('div', { class: 'form-grid' },
    field(t('fullName'), name), field(t('mobile'), phone, { hint: t('phoneHint') }),
    field(t('birthday'), birth), field(t('gender'), gender),
    h('div', { class: 'full' }, field(t('aboutYou'), bio))),
  msg, h('div', { class: 'actions' }, save));

  // addresses
  const addrBox = h('div', { class: 'rows' });
  async function drawAddresses() {
    let list;
    try {
      list = await addresses();
    } catch (e) {
      clear(addrBox, h('p', { class: 'muted' }, errorText(e)));
      return;
    }
    clear(addrBox, list.length ? list.map((a) => h('div', { class: 'line' },
      h('span', { class: 'tone leaf', style: 'margin:0;width:40px;height:40px' }, icon('location')),
      h('div', { class: 'grow' }, h('b', a.label || a.recipientName), h('div', { class: 'sub' }, `${a.recipientName} · ${a.phone}`), h('div', { class: 'sub' }, addressText(a))),
      h('button', { class: 'icon-btn', 'aria-label': t('editAddress'), onclick: async () => { if (await addressDialog(a, p)) drawAddresses(); } }, icon('edit')),
      h('button', { class: 'icon-btn', 'aria-label': t('deleteAddress'), onclick: async () => {
        if (!(await confirmBox(t('deleteAddressQ'), addressText(a), { yes: t('delete'), danger: true }))) return;
        try { await deleteAddress(a.id); toast(t('addressDeleted')); drawAddresses(); } catch (e) { toast(errorText(e), 'error'); }
      } }, icon('delete'))))
      : h('p', { class: 'muted' }, t('noAddresses')));
  }

  // donations
  const donBox = h('div', { class: 'rows' });
  async function drawDonations() {
    try {
      const snap = await F.getDocs(F.query(F.collection(db, 'donations'), F.where('donorId', '==', state.user.uid), F.limit(50)));
      const list = snap.docs.map((d) => ({ id: d.id, ...d.data() })).filter((d) => d.status === 'PAID')
        .sort((a, b) => (toDate(b.createdAt)?.getTime() ?? 0) - (toDate(a.createdAt)?.getTime() ?? 0));
      clear(donBox, list.length ? list.map((d) => h('div', { class: 'spread' },
        h('div', h('b', peso(d.amountCentavos)), h('div', { class: 'muted small' }, `${dateText(d.paidAt ?? d.createdAt)}${d.receiptNo ? ` · ${d.receiptNo}` : ''}`)),
        h('span', { class: 'pill done' }, t('received')))) : h('p', { class: 'muted' }, t('noDonations')));
    } catch {
      clear(donBox, h('p', { class: 'muted' }, t('noDonations')));
    }
  }

  // language
  const langBox = h('div', { class: 'tabs', role: 'tablist', style: 'max-width:340px' },
    [['en', 'English'], ['tl', 'Tagalog']].map(([k, label]) => h('button', { role: 'tab', 'aria-selected': String(getLang() === k),
      onclick: () => { setLang(k); window.dispatchEvent(new Event('reroute')); } }, label)));

  const reset = h('button', { class: 'btn ghost', type: 'button' }, icon('lock'), t('changePassword'));
  reset.addEventListener('click', () => busy(reset, async () => {
    if (!state.user.email) { toast(t('noEmailForReset'), 'error'); return; }
    try {
      await sendPasswordResetEmail(auth, state.user.email);
      toast(t('resetSent'));
    } catch (e) {
      toast(errorText(e), 'error');
    }
  }));

  clear(view, h('div', { class: 'wrap mid' },
    pageHead(t('accountTitle'), t('accountSub')),
    h('div', { class: 'stack', style: 'gap:20px' },
      profileForm,
      isBuyer() ? h('section', { class: 'card stack' },
        h('div', { class: 'spread' }, h('h3', t('addresses')),
          h('button', { class: 'btn ghost sm', onclick: async () => { if (await addressDialog(null, p)) drawAddresses(); } }, icon('add'), t('addAddress'))),
        addrBox) : null,
      isBuyer() ? h('section', { class: 'card stack' }, h('div', { class: 'spread' }, h('h3', t('myDonations')), h('a', { href: '#/donate', class: 'small' }, t('donateCta'))), donBox) : null,
      !isBuyer() ? h('div', { class: 'banner info' }, p.role === 'FARMER' ? t('roleFarmerNote') : p.role === 'COURIER' ? t('roleCourierNote') : t('roleStaffNote'),
        staff ? [' ', h('a', { href: CONFIG.adminUrl }, t('openAdmin'))] : null) : null,
      h('section', { class: 'card stack' }, h('h3', t('language')), h('p', { class: 'muted small' }, t('languageSub')), langBox),
      h('section', { class: 'card stack' }, h('h3', t('security')),
        h('div', { class: 'row' }, reset,
          h('button', { class: 'btn danger-ghost', onclick: async () => { await signOut(auth); toast(t('signedOut')); go(''); } }, icon('logout'), t('signOut')))))));
  if (isBuyer()) {
    drawAddresses();
    drawDonations();
  }
}
