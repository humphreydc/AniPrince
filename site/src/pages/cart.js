// Cart: tick the items to check out (like the app), change quantities with the − + stepper (saved
// as you go), remove items, and see what needs fixing before checkout.
import { h, clear, icon, toast, errorText } from '../dom.js';
import { t } from '../i18n.js';
import { state, onChange, loadProduct } from '../store.js';
import { go } from '../nav.js';
import { MAX_LINES_PER_ORDER } from '../config.js';
import { peso, priceFor, lineTotal, cartIssue, units } from '../format.js';
import { productImage, unitLabel, stepper, emptyState, pageHead, setTitle } from '../ui.js';
import { putInCart, removeFromCart } from '../api/shop.js';

const SEL_KEY = 'aniprince.cartUnticked';

export function untickedSet() {
  try {
    return new Set(JSON.parse(sessionStorage.getItem(SEL_KEY) || '[]'));
  } catch {
    return new Set();
  }
}
function saveUnticked(s) {
  try {
    sessionStorage.setItem(SEL_KEY, JSON.stringify([...s]));
  } catch {
    // storage blocked
  }
}

/** Ticked cart lines (product ids), in the order they were added. */
export function tickedIds() {
  const off = untickedSet();
  return [...state.cart.values()].sort(byAdded).map((c) => c.id).filter((id) => !off.has(id));
}

function byAdded(a, b) {
  return (a.addedAt?.toMillis?.() ?? Date.now()) - (b.addedAt?.toMillis?.() ?? Date.now());
}

export async function render(view) {
  setTitle(t('navCart'));
  const products = new Map();
  const list = h('div', { class: 'card rows' });
  const side = h('div', { class: 'card side' });
  const saveTimers = new Map();

  clear(view, h('div', { class: 'wrap' }, pageHead(t('cartTitle'), t('cartSub')),
    h('div', { class: 'with-side' }, list, side)));

  async function fetchMissing() {
    const ids = [...state.cart.keys()].filter((id) => !products.has(id));
    await Promise.all(ids.map(async (id) => {
      try {
        products.set(id, await loadProduct(id));
      } catch {
        products.set(id, null);
      }
    }));
  }

  async function draw() {
    if (!state.cartReady) {
      clear(list, h('p', { class: 'muted' }, t('loading')));
      return;
    }
    await fetchMissing();
    const items = [...state.cart.values()].sort(byAdded);
    if (!items.length) {
      clear(view.querySelector('.with-side'), h('div', { class: 'card', style: 'grid-column:1/-1' },
        emptyState('cart', t('cartEmptyTitle'), t('cartEmptyBody'), h('a', { class: 'btn primary', href: '#/shop' }, t('heroShop')))));
      return;
    }
    if (!list.isConnected) {
      clear(view.querySelector('.with-side'), list, side);
    }
    const off = untickedSet();
    for (const id of off) if (!state.cart.has(id)) off.delete(id);
    saveUnticked(off);

    const allTicked = items.every((c) => !off.has(c.id));
    const selectAll = h('input', { type: 'checkbox', class: 'check', checked: allTicked, 'aria-label': t('selectAll') });
    selectAll.addEventListener('change', () => {
      const s = new Set(selectAll.checked ? [] : items.map((c) => c.id));
      saveUnticked(s);
      draw();
    });

    clear(list,
      h('div', { class: 'line' }, selectAll, h('b', { class: 'grow' }, t('selectAll')), h('span', { class: 'muted small' }, t('itemsInCart', items.length))),
      items.map((c) => row(c, products.get(c.id), off)));
    drawSide(items, off);
  }

  function row(c, p, off) {
    const issue = cartIssue(c, p);
    const ticked = !off.has(c.id);
    const box = h('input', { type: 'checkbox', class: 'check', checked: ticked, 'aria-label': t('selectItem', p?.name ?? '') });
    box.addEventListener('change', () => {
      const s = untickedSet();
      if (box.checked) s.delete(c.id); else s.add(c.id);
      saveUnticked(s);
      draw();
    });
    const q = c.quantityHundredths;
    const price = p ? priceFor(p, q) : null;
    const remove = h('button', { type: 'button', class: 'icon-btn', 'aria-label': t('removeItem', p?.name ?? ''), title: t('remove'),
      onclick: async () => {
        remove.disabled = true;
        try {
          await removeFromCart(c.id);
          toast(t('removed'));
        } catch (e) {
          remove.disabled = false;
          toast(errorText(e), 'error');
        }
      } }, icon('delete'));
    let qty = null;
    if (p && !(issue?.kind === 'unavailable')) {
      const max = Math.max(1, units(p.availableHundredths));
      qty = stepper(Math.min(units(q), max), {
        min: Math.max(1, units(p.minOrderHundredths || 100)), max, small: true, label: t('quantityOf', p.name),
        onChange: (n) => {
          clearTimeout(saveTimers.get(c.id));
          saveTimers.set(c.id, setTimeout(async () => {
            saveTimers.set(c.id, null);
            try {
              await putInCart(p, n);
            } catch (e) {
              toast(errorText(e), 'error');
              products.delete(c.id);
              draw();
            }
          }, 450));
        },
      });
    }
    return h('div', { class: 'line' },
      box,
      p ? h('a', { href: `#/product/${c.id}` }, productImage(p, { cls: 'thumb' })) : h('div', { class: 'thumb cat-VEGETABLES' }, icon('cat_basket')),
      h('div', { class: 'grow' },
        p ? h('a', { class: 'name', href: `#/product/${c.id}`, style: 'color:inherit' }, p.name) : h('span', { class: 'name' }, t('missingProduct')),
        p ? h('div', { class: 'sub' }, `${peso(price.unitPriceCentavos)} / ${unitLabel(p.unit)}${price.tier === 'BULK' ? ` · ${t('bulkTag')}` : ''} · ${p.farmName ?? ''}`) : null,
        issue ? h('div', { class: 'issue' }, issueText(issue, p)) : null,
        qty ? h('div', { class: 'row', style: 'margin-top:8px' }, qty.el, h('b', { class: 'amount' }, peso(lineTotal(price.unitPriceCentavos, Math.min(q, p.availableHundredths >= 100 ? q : 0))))) : null),
      remove);
  }

  function drawSide(items, off) {
    const ticked = items.filter((c) => !off.has(c.id));
    let total = 0;
    let problems = 0;
    for (const c of ticked) {
      const p = products.get(c.id);
      if (cartIssue(c, p)) { problems += 1; continue; }
      total += lineTotal(priceFor(p, c.quantityHundredths).unitPriceCentavos, c.quantityHundredths);
    }
    const tooMany = ticked.length > MAX_LINES_PER_ORDER;
    const go1 = h('button', { class: 'btn primary block lg', disabled: !ticked.length || problems > 0 || tooMany,
      onclick: () => go('checkout') }, t('checkoutN', ticked.length));
    clear(side,
      h('h3', { style: 'margin-bottom:10px' }, t('summary')),
      h('div', { class: 'sum' },
        h('div', h('span', t('selectedItems', ticked.length, items.length)), h('span', { class: 'amount' }, peso(total))),
        h('div', { class: 'muted small' }, h('span', t('feeAtCheckout')))),
      tooMany ? h('div', { class: 'banner error', style: 'margin:10px 0' }, t('errTooManyLines', MAX_LINES_PER_ORDER)) : null,
      problems ? h('div', { class: 'banner error', style: 'margin:10px 0' }, t('fixCartFirst')) : null,
      !ticked.length ? h('div', { class: 'banner info', style: 'margin:10px 0' }, t('tickSome')) : null,
      h('div', { style: 'margin-top:14px' }, go1),
      h('a', { class: 'btn ghost block', href: '#/shop', style: 'margin-top:10px' }, t('keepShopping')));
  }

  // Redraw only when the cart itself changed (not on every notice), and not while a quantity
  // change is still waiting to be saved.
  let sig = '';
  const cartSig = () => `${state.cartReady}|${[...state.cart.values()].map((c) => `${c.id}:${c.quantityHundredths}`).sort().join(',')}`;
  const stop = onChange(() => {
    const next = cartSig();
    if (next === sig) return;
    sig = next;
    if ([...saveTimers.values()].some(Boolean)) return;
    draw();
  });
  sig = cartSig();
  await draw();
  return () => {
    stop();
    for (const tm of saveTimers.values()) clearTimeout(tm);
  };
}

export function issueText(issue, p) {
  if (issue.kind === 'unavailable') return t('issueUnavailable');
  if (issue.kind === 'onlyLeft') return t('issueOnlyLeft', `${units(issue.available)} ${unitLabel(p.unit, units(issue.available))}`);
  if (issue.kind === 'minimum') return t('issueMinimum', `${units(issue.min)} ${unitLabel(p.unit, units(issue.min))}`);
  return '';
}
