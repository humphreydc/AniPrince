// One-off cleanup after the old GCash QR checkout was removed (2026-12-07).
// The app still loads orders with the old GCASH method or FOR_VERIFICATION status (it keeps them as
// legacy values), but they can no longer be paid or verified anywhere. This turns them into cash
// orders and removes the old GCash QR settings. GCash through HitPay is not touched.
//
//   cd server && npm install
//   FIREBASE_SERVICE_ACCOUNT="$(cat path/to/service-account.json)" node scripts/remove-old-gcash.mjs          (shows what would change)
//   FIREBASE_SERVICE_ACCOUNT="$(cat path/to/service-account.json)" node scripts/remove-old-gcash.mjs --apply  (changes it)
import { db, FieldValue } from '../lib/firebase.js';

const apply = process.argv.includes('--apply');
let changes = 0;
const note = (msg) => { changes++; console.log(`${apply ? 'fix ' : 'would fix '}${msg}`); };

const orders = await db().collection('orders').where('paymentMethod', '==', 'GCASH').get();
for (const d of orders.docs) {
  const o = d.data();
  const status = o.paymentStatus === 'FOR_VERIFICATION' ? 'UNPAID' : o.paymentStatus;
  note(`orders/${d.id} ${o.orderNo}: GCASH/${o.paymentStatus} -> CASH/${status}`);
  if (apply) {
    await d.ref.update({ paymentMethod: 'CASH', paymentStatus: status, gcashReference: FieldValue.delete(),
      paymentNote: 'Placed with the old GCash QR method, now treated as cash.' });
  }
}
const stuck = await db().collection('orders').where('paymentStatus', '==', 'FOR_VERIFICATION').get();
for (const d of stuck.docs) {
  if (d.get('paymentMethod') === 'GCASH') continue;
  note(`orders/${d.id}: FOR_VERIFICATION -> UNPAID`);
  if (apply) await d.ref.update({ paymentStatus: 'UNPAID', gcashReference: FieldValue.delete() });
}
const refunded = await db().collection('orders').where('refundMethod', '==', 'GCASH').get();
for (const d of refunded.docs) {
  note(`orders/${d.id}: refundMethod GCASH -> CASH`);
  if (apply) await d.ref.update({ refundMethod: 'CASH' });
}
const txns = await db().collection('transactions').where('paymentMethod', '==', 'GCASH').get();
for (const d of txns.docs) {
  note(`transactions/${d.id}: GCASH -> CASH`);
  if (apply) await d.ref.update({ paymentMethod: 'CASH' });
}
for (const id of ['orders', 'transactions']) {
  const fv = await db().collection(id).where('paymentStatusAfter', '==', 'FOR_VERIFICATION').get();
  for (const d of fv.docs) {
    note(`${id}/${d.id}: paymentStatusAfter FOR_VERIFICATION -> UNPAID`);
    if (apply) await d.ref.update({ paymentStatusAfter: 'UNPAID' });
  }
}
const qr = await db().doc('settings/gcashQr').get();
if (qr.exists) {
  note('settings/gcashQr: delete');
  if (apply) await qr.ref.delete();
}
const main = await db().doc('settings/main').get();
if (main.exists && (main.get('gcashAccountName') !== undefined || main.get('gcashNumber') !== undefined)) {
  note('settings/main: remove gcashAccountName, gcashNumber');
  if (apply) await main.ref.update({ gcashAccountName: FieldValue.delete(), gcashNumber: FieldValue.delete() });
}
console.log(changes === 0 ? 'Nothing left from the old GCash method.' : apply ? `Done: ${changes} change(s).` : `${changes} change(s). Run again with --apply to make them.`);
process.exit(0);
