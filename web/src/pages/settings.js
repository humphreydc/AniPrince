// Settings (ADMIN only, spec section 11). One document, settings/main, that the app reads at checkout.
import { collection, getDocs, query, where } from 'firebase/firestore';
import { h, clear, pageHead, field, run, toast, errorText, compressImage, dataTable } from '../ui/dom.js';
import { store, on } from '../store.js';
import { centavosToInput, toCentavos, dateTime, percent } from '../domain/core.js';

export function render(root, ctx) {
  const formBox = h('div');
  const qrBox = h('div', { class: 'card card-pad' });
  const logBox = h('div', { class: 'card' });
  root.append(pageHead('Settings', 'Association-wide values. The app reads them at checkout, so changes apply to new orders right away. Orders already placed keep their share rate and delivery fee.'),
    formBox, h('div', { style: 'height:18px' }), qrBox, h('div', { style: 'height:18px' }), logBox);

  function drawForm() {
    const s = store.settings;
    const share = h('input', { inputmode: 'decimal', value: (s.shareRateBps / 100).toString() });
    const delivery = h('input', { type: 'checkbox', checked: s.deliveryEnabled });
    const fee = h('input', { inputmode: 'decimal', value: centavosToInput(s.deliveryFeeCentavos) });
    const area = h('input', { value: s.deliveryArea ?? '', maxlength: 200, placeholder: 'Within Malolos only' });
    const pickup = h('input', { value: s.pickupAddress ?? '', maxlength: 300, placeholder: 'Association hall, Brgy. …' });
    const hours = h('input', { value: s.pickupHours ?? '', maxlength: 200, placeholder: 'Mon–Sat, 7 AM to 5 PM' });
    const gName = h('input', { value: s.gcashAccountName ?? '', maxlength: 100 });
    const gNum = h('input', { value: s.gcashNumber ?? '', maxlength: 20, placeholder: '09171234567' });
    const pending = h('input', { type: 'number', min: 1, max: 168, value: s.pendingLimitHours });
    const near = h('input', { type: 'number', min: 0, max: 30, value: s.nearSellByDays });
    const low = h('input', { type: 'number', min: 0, value: s.lowStockUnits });
    const save = h('button', { type: 'submit' }, 'Save settings');
    clear(formBox, h('form', { class: 'card card-pad stack', onsubmit: async (e) => {
      e.preventDefault();
      let values;
      try {
        const pct = Number(share.value);
        if (!Number.isFinite(pct) || pct < 0 || pct > 50) throw new Error('The share must be between 0 and 50 percent.');
        const hrs = Number(pending.value);
        if (!Number.isInteger(hrs) || hrs < 1 || hrs > 168) throw new Error('The pending time limit must be 1 to 168 hours.');
        values = {
          shareRateBps: Math.round(pct * 100), deliveryEnabled: delivery.checked,
          deliveryFeeCentavos: toCentavos(fee.value || '0', 'Delivery fee', { allowZero: true }),
          deliveryArea: area.value.trim(), pickupAddress: pickup.value.trim(), pickupHours: hours.value.trim(),
          gcashAccountName: gName.value.trim(), gcashNumber: gNum.value.trim(), pendingLimitHours: hrs,
          nearSellByDays: Math.max(0, Math.min(30, Math.round(Number(near.value) || 0))), lowStockUnits: Math.max(0, Math.round(Number(low.value) || 0)),
        };
        if (!values.pickupAddress) throw new Error('Enter the pickup address; it is shown at checkout and on receipts.');
      } catch (err) { toast(errorText(err), 'error'); return; }
      await run(save, () => ctx.api.saveSettings(values), 'Settings saved. The app uses them for new orders.').catch(() => {});
      loadLog();
    } },
    !s.saved ? h('div', { class: 'banner warn' }, 'These are suggested starting values and are not saved yet. Buyers cannot check out until you save.') : null,
    h('h2', 'Money'),
    h('div', { class: 'form-grid' }, field('Association share (% of sales value)', share, `Now ${percent(s.shareRateBps)}. Suggested 5–10%. Copied onto each new order.`)),
    h('h2', 'Delivery and pickup'),
    h('label', { class: 'check' }, delivery, h('span', h('b', 'Offer delivery'), h('span', { class: 'muted' }, ' — pickup is always offered'))),
    h('div', { class: 'form-grid' }, field('Delivery fee per order (₱)', fee, 'Flat fee; it goes to the association, not the farmers'), field('Delivery area', area, 'Shown at checkout'),
      field('Pickup address', pickup), field('Pickup hours', hours)),
    h('h2', 'GCash'),
    h('div', { class: 'form-grid' }, field('GCash account name', gName), field('GCash number', gNum)),
    h('h2', 'Limits'),
    h('div', { class: 'form-grid' }, field('Pending time limit (hours)', pending, 'Unaccepted orders are cancelled after this'),
      field('Near-sell-by warning (days)', near), field('Low-stock level (units)', low)),
    h('div', { class: 'form-actions' }, h('span', { class: 'muted small grow' }, s.saved ? `Last saved ${dateTime(s.updatedAt)} by ${s.updatedByName ?? ''}` : ''), save)));
  }

  function drawQr() {
    const img = h('img', { class: 'qr-preview', alt: 'GCash QR', src: store.gcashQr?.dataUrl || undefined });
    const input = h('input', { type: 'file', accept: 'image/*' });
    const up = h('button', { type: 'button' }, 'Upload QR');
    const rm = h('button', { type: 'button', class: 'danger' }, 'Remove');
    up.addEventListener('click', () => {
      const f = input.files?.[0];
      if (!f) { toast('Choose the QR image first.', 'error'); return; }
      run(up, async () => {
        let data;
        try { data = await compressImage(f, { maxSide: 700, maxChars: 550000, keepPng: true }); } catch { data = await compressImage(f, { maxSide: 700, maxChars: 550000 }); }
        await ctx.api.saveGcashQr(data);
      }, 'QR saved. Buyers see it at checkout.').catch(() => {});
    });
    rm.addEventListener('click', () => run(rm, () => ctx.api.saveGcashQr(null), 'QR removed.').catch(() => {}));
    clear(qrBox, h('div', { class: 'grid grid-2' },
      h('div', { class: 'stack' }, h('h2', 'GCash QR code'), h('p', { class: 'muted' }, 'Buyers who pay by GCash see this QR and the exact amount in the app, then type their GCash reference number.'),
        field('QR image', input), h('div', { class: 'row' }, up, rm)),
      h('div', store.gcashQr?.dataUrl ? img : h('p', { class: 'muted' }, 'No QR uploaded yet.'))));
  }

  async function loadLog() {
    try {
      const s = await getDocs(query(collection(ctx.db, 'auditLogs'), where('target', '==', 'settings/main')));
      const rows = s.docs.map((d) => d.data()).sort((a, b) => (b.at?.seconds ?? 0) - (a.at?.seconds ?? 0));
      const t = dataTable({ rows, pageSize: 10, empty: 'No changes yet.', columns: [
        { key: 'at', label: 'When', render: (r) => dateTime(r.at) },
        { key: 'by', label: 'Admin', render: (r) => r.byName },
        { key: 'c', label: 'Changes', render: (r) => h('span', { class: 'small' }, Object.keys(r.after ?? {}).map((k) => `${k}: ${fmt(r.before?.[k])} → ${fmt(r.after[k])}`).join(' · ') || '—') },
      ] });
      clear(logBox, h('div', { class: 'card-head' }, h('h2', 'Change log')), t.el);
    } catch (e) {
      clear(logBox, h('p', { class: 'empty' }, errorText(e)));
    }
  }
  const fmt = (v) => (v == null || v === '' ? '—' : String(v));

  drawForm();
  drawQr();
  loadLog();
  const offs = [on('settings', () => { if (!formBox.contains(document.activeElement)) drawForm(); }), on('gcashQr', drawQr)];
  return () => offs.forEach((o) => o());
}
