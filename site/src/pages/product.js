// One product: photo, price (and bulk price), farm, stock, quantity stepper, add to cart, and
// customer reviews (a buyer can review a product from one of their completed orders).
import { h, clear, icon, toast, busy, errorText, dialog, confirmBox, field, banner } from '../dom.js';
import { t } from '../i18n.js';
import { state, isBuyer, loadProduct } from '../store.js';
import { go } from '../nav.js';
import { peso, isBuyable, isLowStock, priceFor, lineTotal, dateText, daysSince, units } from '../format.js';
import { productImage, catLabel, unitLabel, qtyText, stars, emptyState, setTitle, stepper, badgeText } from '../ui.js';
import { badgeFor } from '../format.js';
import { putInCart, reviews, reviewableOrder, saveReview, deleteReview } from '../api/shop.js';

export async function render(view, { params }) {
  clear(view, h('div', { class: 'wrap', style: 'padding-top:40px' }, h('div', { class: 'skeleton', style: 'min-height:420px' })));
  let p;
  try {
    p = await loadProduct(params.id);
  } catch (e) {
    clear(view, h('div', { class: 'wrap narrow' }, emptyState('info', t('errLoadProducts'), errorText(e))));
    return;
  }
  if (!p || p.status !== 'ACTIVE') {
    setTitle(t('notFoundTitle'));
    clear(view, h('div', { class: 'wrap narrow' }, emptyState('grass', t('productGoneTitle'), t('productGoneBody'),
      h('a', { class: 'btn primary', href: '#/shop' }, t('backToShop')))));
    return;
  }
  setTitle(p.name);

  const buyable = isBuyable(p);
  const maxUnits = Math.max(1, units(p.availableHundredths));
  const inCart = state.cart.get(p.id);
  const minUnits = Math.max(1, units(p.minOrderHundredths || 100));
  const start = inCart ? Math.min(units(inCart.quantityHundredths), maxUnits) : minUnits;
  const lineEl = h('div', { class: 'muted', role: 'status' });
  const step = stepper(start, { min: minUnits, max: maxUnits, onChange: () => updateLine() });
  function updateLine() {
    const q = step.get() * 100;
    const { unitPriceCentavos, tier } = priceFor(p, q);
    lineEl.textContent = t(tier === 'BULK' ? 'lineTotalBulk' : 'lineTotal', peso(lineTotal(unitPriceCentavos, q)));
  }
  updateLine();

  const addBtn = h('button', { class: 'btn primary lg', type: 'button', disabled: !buyable },
    icon('cart'), inCart ? t('updateCart') : t('addToCart'));
  addBtn.addEventListener('click', () => busy(addBtn, async () => {
    if (!state.user) { go(`login?next=${encodeURIComponent(`product/${p.id}`)}`); return; }
    if (!isBuyer()) { toast(t('errCustomersOnly'), 'error'); return; }
    try {
      await putInCart(p, step.get());
      toast(t('addedToCart', p.name));
      addBtn.replaceChildren(icon('cart'), t('updateCart'));
    } catch (e) {
      toast(errorText(e), 'error');
    }
  }));

  const b = badgeFor(p);
  const days = daysSince(p.harvestDate);
  const savings = p.marketPricePerKgCentavos > 0 && p.packWeightGrams > 0
    ? { market: p.marketPricePerKgCentavos, here: Math.round((p.priceCentavos * 1000) / p.packWeightGrams) } : null;
  const meta = [
    [t('pdFarm'), [p.farmName, p.farmMunicipality, p.farmProvince].filter(Boolean).join(', ')],
    [t('pdFarmer'), p.farmerName],
    [t('pdCategory'), catLabel(p.category)],
    [t('pdSoldPer'), `${unitLabel(p.unit)}${p.packContents ? ` (${p.packContents})` : ''}`],
    p.harvestDate ? [t('pdHarvested'), days != null && days <= 7 ? `${dateText(new Date(`${p.harvestDate.slice(0, 10)}T12:00:00+08:00`))}` : p.harvestDate.slice(0, 10)] : null,
    p.sellByDate ? [t('pdSellBy'), dateText(new Date(`${p.sellByDate}T12:00:00+08:00`))] : null,
    [t('pdStock'), buyable ? qtyText(p.availableHundredths, p.unit) : t('stockOut')],
  ].filter(Boolean);

  const reviewsBox = h('div', { class: 'card' }, h('p', { class: 'muted' }, t('loading')));

  clear(view, h('div', { class: 'wrap', style: 'padding-top:28px' },
    h('nav', { class: 'crumbs', 'aria-label': t('breadcrumb') }, h('a', { href: '#/shop' }, t('navShop')), icon('chevron_right'),
      h('a', { href: `#/shop?category=${p.category}` }, catLabel(p.category)), icon('chevron_right'), h('span', p.name)),
    h('div', { class: 'pdetail' },
      productImage(p, { full: true, cls: 'pd-photo' }),
      h('div', { class: 'pd-info' },
        b ? h('span', { class: `pill ${b.kind === 'soldOut' ? 'bad' : b.kind === 'savings' ? 'pending' : 'done'}` }, badgeText(b)) : null,
        h('h1', p.name),
        h('p', { class: 'muted' }, t('fromFarm', p.farmName ?? '')),
        h('div', { class: 'pd-price' }, h('span', { class: 'amount' }, peso(p.priceCentavos)), h('span', { class: 'muted' }, `/ ${unitLabel(p.unit)}`)),
        p.bulkPriceCentavos ? h('div', { class: 'bulk-note' }, icon('payments'),
          t('bulkNote', peso(p.bulkPriceCentavos), unitLabel(p.unit), units(p.bulkMinHundredths), unitLabel(p.unit, units(p.bulkMinHundredths)))) : null,
        savings ? h('p', { class: 'small muted', style: 'margin-top:8px' }, savings.here < savings.market
          ? t('marketSave', peso(savings.market), peso(savings.here), Math.round(((savings.market - savings.here) * 100) / savings.market))
          : t('marketCompare', peso(savings.market), peso(savings.here))) : null,
        p.description ? h('p', { style: 'margin-top:16px;white-space:pre-wrap' }, p.description) : null,
        buyable ? h('div', { class: 'pd-buy' }, step.el, addBtn) : h('div', { class: 'banner gold', style: 'margin-top:20px' }, t('soldOutNote')),
        buyable ? h('div', { style: 'margin-top:8px' }, lineEl) : null,
        buyable && isLowStock(p) ? h('p', { class: 'pstock low', style: 'margin-top:6px' }, t('stockOnly', qtyText(p.availableHundredths, p.unit))) : null,
        inCart ? h('p', { class: 'small', style: 'margin-top:10px' }, t('alreadyInCart', units(inCart.quantityHundredths)), ' ', h('a', { href: '#/cart' }, t('viewCart'))) : null,
        h('div', { class: 'pd-meta' }, meta.map(([k, v]) => h('div', h('span', k), h('b', v)))),
        p.farmerId ? h('a', { class: 'link more-from', href: `#/shop?farmer=${encodeURIComponent(p.farmerId)}` },
          t('seeFarmerProducts', p.farmerName || p.farmName || ''), icon('chevron_right')) : null,
        h('div', { class: 'banner info notice', style: 'margin-top:18px' }, icon('shield'), h('span', t('pdPromise'))))),
    h('section', { style: 'margin-top:48px' }, h('h2', { style: 'margin-bottom:16px' }, t('reviewsTitle')), reviewsBox)));

  drawReviews(p, reviewsBox);
}

async function drawReviews(p, box) {
  let data;
  let orderId = null;
  try {
    [data, orderId] = await Promise.all([reviews(p.id), isBuyer() ? reviewableOrder(p.id) : Promise.resolve(null)]);
  } catch (e) {
    clear(box, h('p', { class: 'muted' }, errorText(e)));
    return;
  }
  const mine = state.user ? data.list.find((r) => r.buyerId === state.user.uid) : null;
  orderId = orderId ?? mine?.orderId ?? null;
  const head = h('div', { class: 'spread', style: 'margin-bottom:8px' },
    data.count
      ? h('div', { class: 'row' }, h('span', { class: 'amount', style: 'font-size:30px' }, data.avg.toFixed(1)), stars(data.avg, 'lg'),
        h('span', { class: 'muted' }, t('reviewCount', data.count)))
      : h('p', { class: 'muted' }, t('noReviews')),
    orderId ? h('button', { class: 'btn primary sm', onclick: async () => {
      if (await reviewDialog(p, orderId, mine)) drawReviews(p, box);
    } }, icon(mine ? 'edit' : 'star'), mine ? t('editReview') : t('writeReview'))
      : h('span', { class: 'muted small' }, t('reviewWho')));
  clear(box, head, h('div', data.list.slice(0, 50).map((r) => h('div', { class: 'review' },
    h('div', { class: 'review-head' }, h('div', { class: 'row' }, h('b', r.buyerName || t('customer')), stars(r.rating)),
      h('span', { class: 'muted small' }, dateText(r.updatedAt ?? r.createdAt))),
    r.comment ? h('p', { style: 'white-space:pre-wrap' }, r.comment) : null,
    state.user && r.buyerId === state.user.uid ? h('button', { class: 'link small', onclick: async () => {
      if (!(await confirmBox(t('deleteReviewQ'), t('deleteReviewBody'), { yes: t('delete'), danger: true }))) return;
      try { await deleteReview(p.id); toast(t('reviewDeleted')); drawReviews(p, box); } catch (e) { toast(errorText(e), 'error'); }
    } }, t('delete')) : null))));
}

function reviewDialog(p, orderId, mine) {
  return dialog(mine ? t('editReview') : t('writeReview'), (close) => {
    let rating = mine?.rating ?? 0;
    const pick = h('div', { class: 'star-pick row', role: 'radiogroup', 'aria-label': t('yourRating') });
    const drawStars = () => clear(pick, [1, 2, 3, 4, 5].map((i) => h('button', {
      type: 'button', role: 'radio', 'aria-checked': String(i === rating), 'aria-label': t('starsN', i),
      onclick: () => { rating = i; drawStars(); },
    }, icon(i <= rating ? 'star' : 'star_outline'))));
    drawStars();
    const comment = h('textarea', { class: 'input', maxlength: 300, placeholder: t('reviewHint') }, mine?.comment ?? '');
    comment.value = mine?.comment ?? '';
    const msg = h('div', { class: 'hidden' });
    const save = h('button', { type: 'submit', class: 'btn primary' }, t('saveReview'));
    return h('form', { class: 'stack', onsubmit: (e) => {
      e.preventDefault();
      busy(save, async () => {
        if (!rating) { banner(msg, 'error', t('errStars')); return; }
        try {
          await saveReview(p.id, orderId, rating, comment.value);
          toast(t('reviewSaved'));
          close(true);
        } catch (err) {
          banner(msg, 'error', errorText(err));
        }
      });
    } }, h('p', { class: 'muted' }, p.name), pick, field(t('reviewComment'), comment), msg,
    h('div', { class: 'actions' }, h('button', { type: 'button', class: 'btn ghost', onclick: () => close(false) }, t('cancel')), save));
  });
}
