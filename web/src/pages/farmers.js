// Farmers: accounts the association creates (spec section 10).
import { collection, doc, getDoc, getDocs, query, where } from 'firebase/firestore';
import { h, clear, pageHead, dataTable, openModal, field, select, confirmDialog, run, toast, errorText, badge, compressImage } from '../ui/dom.js';
import { store, on, farmers } from '../store.js';
import { CATEGORIES, categoryLabel, peso, units, unitLabel, validPhone, dateTime, weekLabel } from '../domain/core.js';
import { tempPassword, createAccount, credentialsNotice, activeBadge } from './accounts.js';

export function render(root, ctx) {
  const table = dataTable({
    search: { placeholder: 'Name, farm, town or phone', text: (f) => `${f.fullName} ${f.farmProfile?.farmName} ${f.farmProfile?.municipality} ${f.phone} ${f.email}` },
    empty: 'No farmer accounts yet. Create one to start recording intake.',
    onRow: (f) => farmerDetail(ctx, f.id),
    sort: { key: 'name', dir: 1 },
    columns: [
      { key: 'name', label: 'Farmer', sort: (f) => f.fullName, render: (f) => [h('b', f.fullName), h('span', { class: 'sub' }, f.email ?? '')] },
      { key: 'farm', label: 'Farm', sort: (f) => f.farmProfile?.farmName ?? '', render: (f) => [f.farmProfile?.farmName ?? '—', h('span', { class: 'sub' }, [f.farmProfile?.barangay, f.farmProfile?.municipality].filter(Boolean).join(', '))] },
      { key: 'phone', label: 'Phone', render: (f) => f.phone ?? '' },
      { key: 'cat', label: 'Grows', render: (f) => (f.farmProfile?.producedCategories ?? []).map(categoryLabel).join(', ') },
      { key: 'pay', label: 'Payout', render: (f) => (f.payoutMethod === 'GCASH' ? [badge('GCash', 'b-blue'), h('span', { class: 'sub' }, f.gcashNumber)] : badge('Cash')) },
      { key: 'stock', label: 'Stock here', num: true, render: (f) => store.products.filter((p) => p.farmerId === f.id).reduce((s, p) => s + units(p.availableHundredths + p.reservedHundredths), 0) },
      { key: 'due', label: 'Unpaid', num: true, render: (f) => peso(store.unpaidSales.filter((r) => r.farmerId === f.id).reduce((s, r) => s + r.earningCentavos, 0)) },
      { key: 'st', label: 'Status', render: activeBadge },
    ],
  });
  root.append(pageHead('Farmers', 'Farmer accounts are created here; farmers sign in to the app to see their products, sales, earnings and payouts (never buyer names).',
    h('button', { onclick: () => farmerForm(ctx) }, 'Create farmer account')),
  h('div', { class: 'card' }, h('div', { class: 'card-head' }, table.searchBox), table.el));
  const draw = () => table.update(farmers());
  draw();
  const offs = ['users', 'products', 'unpaidSales'].map((k) => on(k, draw));
  return () => offs.forEach((o) => o());
}

/** Up to two initials, e.g. "Juan dela Cruz" -> "JC". */
function initials(name) {
  const w = String(name ?? '').trim().split(/\s+/).filter(Boolean);
  return ((w[0]?.[0] ?? '') + (w.length > 1 ? w[w.length - 1][0] : '')).toUpperCase();
}

/** A round farmer photo (from farmerPhotos/{id}) or their initials while loading / when there is none. */
function farmerAvatar(ctx, f, size = 64) {
  const el = h('span', { class: 'farmer-avatar', style: `width:${size}px;height:${size}px;font-size:${Math.round(size * 0.36)}px` }, initials(f.fullName));
  getDoc(doc(ctx.db, 'farmerPhotos', f.id)).then((s) => {
    if (s.exists() && s.data().dataUrl) clear(el, h('img', { src: s.data().dataUrl, alt: '' }));
  }).catch(() => {});
  return el;
}

/**
 * Photo picker for the farmer form. The photo is cropped to a square and compressed in the browser
 * (about 30 to 60 KB) and stored in farmerPhotos/{uid}; the customer website and the app show it.
 * change() is undefined when untouched, a data URL for a new photo, or null to remove it.
 */
function photoPicker(ctx, farmer) {
  let current = null;
  let change;
  const preview = h('span', { class: 'farmer-avatar', style: 'width:96px;height:96px;font-size:34px' }, initials(farmer?.fullName) || '+');
  const note = h('p', { class: 'muted small' }, farmer ? 'Loading photo…' : 'Optional. Shown on the farmer\'s profile in the app and on the customer website.');
  const input = h('input', { type: 'file', accept: 'image/*' });
  const remove = h('button', { type: 'button', class: 'secondary' }, 'Remove photo');
  const show = (url) => {
    clear(preview, url ? h('img', { src: url, alt: '' }) : (initials(farmer?.fullName) || '+'));
    remove.classList.toggle('hidden', !url);
  };
  show(null);
  if (farmer) {
    getDoc(doc(ctx.db, 'farmerPhotos', farmer.id)).then((s) => {
      current = s.exists() ? s.data().dataUrl : null;
      if (change === undefined) show(current);
      note.textContent = current ? 'Shown on the farmer\'s profile in the app and on the customer website.' : 'No photo yet. Shown on the farmer\'s profile in the app and on the customer website.';
    }).catch((e) => { note.textContent = errorText(e); });
  }
  input.addEventListener('change', async () => {
    const file = input.files?.[0];
    if (!file) return;
    try {
      change = await compressImage(file, { maxSide: 400, maxChars: 90000, square: true });
      show(change);
      note.textContent = `New photo, ${Math.round(change.length / 1024)} KB. It is saved when you save the farmer.`;
    } catch (e) {
      input.value = '';
      toast(errorText(e), 'error');
    }
  });
  remove.addEventListener('click', () => {
    change = null;
    input.value = '';
    show(null);
    note.textContent = 'The photo will be removed when you save.';
  });
  const el = h('div', { class: 'photo-pick' }, preview,
    h('div', { class: 'stack', style: 'gap:8px' }, h('b', 'Profile photo'), note, h('div', { class: 'row' }, input, remove)));
  return { el, change: () => (change !== undefined && change !== current ? change : undefined) };
}

/** Create (no farmer given) or edit a farmer. */
export function farmerForm(ctx, farmer = null) {
  const fp = farmer?.farmProfile ?? {};
  const email = h('input', { type: 'email', value: farmer?.email ?? '', disabled: !!farmer });
  const pass = h('input', { value: tempPassword() });
  const name = h('input', { value: farmer?.fullName ?? '', maxlength: 100 });
  const phone = h('input', { value: farmer?.phone ?? '', placeholder: '09171234567' });
  const farmName = h('input', { value: fp.farmName ?? '', maxlength: 120 });
  const barangay = h('input', { value: fp.barangay ?? '', maxlength: 80 });
  const town = h('input', { value: fp.municipality ?? '', maxlength: 80 });
  const province = h('input', { value: fp.province ?? 'Bulacan', maxlength: 80 });
  const cats = CATEGORIES.map((c) => h('label', { class: 'check' }, h('input', { type: 'checkbox', value: c.id, checked: (fp.producedCategories ?? []).includes(c.id) }), c.label));
  const method = select([{ value: 'GCASH', label: 'GCash' }, { value: 'CASH', label: 'Cash (collected at the association)' }], farmer?.payoutMethod ?? 'GCASH');
  const gNum = h('input', { value: farmer?.gcashNumber ?? '', placeholder: '09171234567' });
  const gName = h('input', { value: farmer?.gcashName ?? '', maxlength: 100 });
  const gBox = h('div', { class: 'form-grid' }, field('GCash number', gNum), field('Name on the GCash account', gName));
  const sync = () => gBox.classList.toggle('hidden', method.value !== 'GCASH');
  method.addEventListener('change', sync);
  sync();

  function profile() {
    const categories = cats.map((c) => c.querySelector('input')).filter((i) => i.checked).map((i) => i.value);
    const fail = (m) => { throw Object.assign(new Error(m), { name: 'UserError' }); };
    if (!name.value.trim()) fail('Enter the farmer\'s name.');
    if (!validPhone(phone.value.trim())) fail('Enter the phone as 09XXXXXXXXX.');
    if (!farmName.value.trim() || !town.value.trim() || !province.value.trim()) fail('Enter the farm name, town and province.');
    if (!categories.length) fail('Tick at least one category the farmer grows.');
    if (method.value === 'GCASH' && (!validPhone(gNum.value.trim()) || !gName.value.trim())) fail('Enter the GCash number (09XXXXXXXXX) and account name.');
    return {
      role: 'FARMER', fullName: name.value.trim(), phone: phone.value.trim(),
      farmProfile: { ...fp, farmName: farmName.value.trim(), barangay: barangay.value.trim() || null, municipality: town.value.trim(),
        province: province.value.trim(), producedCategories: categories, producerAttestation: true },
      payoutMethod: method.value, gcashNumber: method.value === 'GCASH' ? gNum.value.trim() : null, gcashName: method.value === 'GCASH' ? gName.value.trim() : null,
    };
  }

  const photo = photoPicker(ctx, farmer);

  openModal({
    title: farmer ? `Edit ${farmer.fullName}` : 'Create farmer account', wide: true,
    body: [
      photo.el,
      h('div', { class: 'form-grid' },
        field('Email (sign-in)', email, farmer ? 'The sign-in email cannot be changed here.' : null),
        farmer ? h('div') : field('Temporary password', pass, 'The farmer changes it at first sign-in'),
        field('Full name', name), field('Mobile number', phone),
        field('Farm name', farmName), field('Barangay', barangay), field('Town / municipality', town), field('Province', province)),
      h('div', h('b', 'Grows'), h('div', { class: 'row', style: 'margin-top:6px' }, cats)),
      field('Payout method', method), gBox],
    actions: [{ label: 'Back', class: 'secondary' }, {
      label: farmer ? 'Save changes' : 'Create account',
      onClick: async () => {
        const p = profile();
        if (farmer) {
          const { role, ...changes } = p;
          await ctx.api.updateProfile(farmer.id, changes, 'FARMER_UPDATED');
          if (photo.change() !== undefined) await ctx.api.saveFarmerPhoto(farmer.id, photo.change());
          toast('Farmer saved.');
        } else {
          const uid = await createAccount(ctx, { email: email.value, password: pass.value, profile: p });
          if (photo.change()) {
            // The account exists by now, so a photo problem must not hide the sign-in details.
            await ctx.api.saveFarmerPhoto(uid, photo.change())
              .catch((e) => toast(`Account created, but the photo was not saved: ${errorText(e)} Add it with Edit details.`, 'error'));
          }
          credentialsNotice(email.value.trim().toLowerCase(), pass.value, 'to the AniPrince app');
        }
      },
    }],
  });
}

function farmerDetail(ctx, farmerId) {
  const f = store.users.find((u) => u.id === farmerId);
  const salesBox = h('div', h('p', { class: 'muted' }, 'Loading sales…'));
  const products = store.products.filter((p) => p.farmerId === farmerId);
  const toggle = h('button', { class: f.active === false ? '' : 'danger' }, f.active === false ? 'Reactivate' : 'Deactivate');
  toggle.addEventListener('click', () => confirmDialog({
    title: f.active === false ? 'Reactivate farmer' : 'Deactivate farmer', danger: f.active !== false,
    message: f.active === false ? `${f.fullName} will be able to sign in again.` : `${f.fullName} will no longer be able to sign in. Their history stays. This is refused while they have stock here or an unpaid balance.`,
    confirm: f.active === false ? 'Reactivate' : 'Deactivate',
    onConfirm: async () => { await ctx.api.setActive(f.id, f.active === false, f); m.close(); }, success: 'Saved.',
  }));
  const m = openModal({
    title: f.fullName, subtitle: `${f.farmProfile?.farmName ?? ''} · ${f.email ?? ''} · ${f.phone ?? ''}`, wide: true,
    body: [
      h('div', { class: 'row' }, farmerAvatar(ctx, f, 56), activeBadge(f), h('span', { class: 'muted small' }, `Account created ${dateTime(f.createdAt)}${f.createdByName ? ` by ${f.createdByName}` : ''}`)),
      h('h3', 'Products at the association'),
      products.length ? h('ul', products.map((p) => h('li', `${p.name} (${p.packContents ?? ''}) — ${units(p.availableHundredths)} available, ${units(p.reservedHundredths)} reserved, ${peso(p.priceCentavos)}${p.status === 'ARCHIVED' ? ' · archived' : ''}`))) : h('p', { class: 'muted' }, 'None.'),
      h('h3', 'Sales'), salesBox],
    actions: [{ label: 'Edit details', class: 'secondary', onClick: () => { m.close(); farmerForm(ctx, f); return false; } },
      { label: 'Close', class: 'secondary' }],
  });
  m.modal.querySelector('footer').prepend(toggle);

  Promise.all([
    getDocs(query(collection(ctx.db, 'farmerSales'), where('farmerId', '==', farmerId))),
    getDocs(query(collection(ctx.db, 'payouts'), where('farmerId', '==', farmerId))),
  ]).then(([s, p]) => {
    const rows = s.docs.map((d) => d.data());
    const pays = p.docs.map((d) => d.data()).sort((a, b) => (b.releasedAt?.seconds ?? 0) - (a.releasedAt?.seconds ?? 0));
    const total = rows.reduce((a, r) => a + r.lineTotalCentavos, 0);
    const earn = rows.reduce((a, r) => a + r.earningCentavos, 0);
    const unpaid = rows.filter((r) => !r.payoutId).reduce((a, r) => a + r.earningCentavos, 0);
    const byProduct = new Map();
    for (const r of rows) {
      const cur = byProduct.get(r.productName) ?? { q: 0, s: 0, unit: r.unit };
      cur.q += r.quantityHundredths; cur.s += r.lineTotalCentavos;
      byProduct.set(r.productName, cur);
    }
    clear(salesBox,
      h('div', { class: 'tiles' },
        h('div', { class: 'tile' }, h('span', { class: 'label' }, 'Sales value, all time'), h('span', { class: 'value' }, peso(total))),
        h('div', { class: 'tile' }, h('span', { class: 'label' }, 'Earnings, all time'), h('span', { class: 'value' }, peso(earn))),
        h('div', { class: 'tile warn' }, h('span', { class: 'label' }, 'Not yet paid out'), h('span', { class: 'value' }, peso(unpaid)))),
      byProduct.size ? h('ul', [...byProduct.entries()].map(([n, v]) => h('li', `${n}: ${units(v.q)} ${unitLabel(v.unit, units(v.q))} sold, ${peso(v.s)}`))) : h('p', { class: 'muted' }, 'No sales yet.'),
      h('h3', 'Payouts'), pays.length ? h('ul', pays.slice(0, 12).map((x) => h('li', `${x.slipNo} · ${weekLabel(x.weekStart)} · ${peso(x.earningsCentavos)} by ${x.method === 'GCASH' ? 'GCash' : 'cash'}`))) : h('p', { class: 'muted' }, 'No payouts yet.'));
  }).catch((e) => clear(salesBox, h('p', { class: 'banner error' }, errorText(e))));
}
