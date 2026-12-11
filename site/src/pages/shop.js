// Shop: every product on sale, with live search, category chips and sort, filtered on the page
// like the app's Browse screen (Firestore gets only status == ACTIVE, so no composite index).
// Picking a farmer shows that farmer's listing: a card about them and everything they have on sale.
import { h, clear, icon } from '../dom.js';
import { t } from '../i18n.js';
import { loadProducts } from '../store.js';
import { filterProducts, shopFarmers, farmerName, initials, CATEGORIES } from '../format.js';
import { productCard, skeletons, catIcon, catLabel, emptyState, pageHead, setTitle } from '../ui.js';

const PAGE = 24;

export async function render(view, { query }) {
  setTitle(t('navShop'));
  let category = CATEGORIES.includes(query.get('category')) ? query.get('category') : 'ALL';
  let sort = query.get('sort') ?? 'NEWEST';
  let q = query.get('q') ?? '';
  let farmer = query.get('farmer') ?? '';
  let shown = PAGE;
  let all = [];

  const grid = h('div', { class: 'products', 'aria-live': 'polite' }, skeletons(8));
  const count = h('p', { class: 'muted small', role: 'status' });
  const more = h('div', { class: 'row center', style: 'margin-top:26px' });
  const search = h('input', { type: 'search', value: q, placeholder: t('searchHint'), 'aria-label': t('searchProducts'), autocomplete: 'off' });
  const chips = h('div', { class: 'chips', role: 'group', 'aria-label': t('categories') });
  const sortSel = h('select', { class: 'sort', 'aria-label': t('sortBy') },
    ['NEWEST', 'PRICE_LOW', 'PRICE_HIGH', 'NAME'].map((s) => h('option', { value: s, selected: s === sort }, t(`sort_${s}`))));

  const farmerSel = h('select', { class: 'sort', 'aria-label': t('farmerFilter') }, h('option', { value: '' }, t('allFarmers')));
  farmerSel.addEventListener('change', () => { farmer = farmerSel.value; shown = PAGE; draw(); syncUrl(); });
  const farmerBox = h('div');

  function drawFarmerOptions() {
    const list = shopFarmers(all);
    clear(farmerSel, h('option', { value: '' }, t('allFarmers')),
      list.map((f) => h('option', { value: f.id }, t('farmerOption', farmerName(f), f.products))));
    // An old link to a farmer with nothing in stock still filters (shows the empty message).
    if (farmer && !list.some((f) => f.id === farmer)) farmerSel.append(h('option', { value: farmer }, t('farmerUnknown')));
    farmerSel.value = farmer;
  }

  function drawFarmer() {
    const f = farmer ? shopFarmers(all).find((x) => x.id === farmer) : null;
    farmerSel.value = farmer;
    if (!f) { clear(farmerBox); return; }
    const place = [f.farm && f.farm !== farmerName(f) ? f.farm : null, [f.town, f.province].filter(Boolean).join(', ')].filter(Boolean).join(' · ');
    clear(farmerBox, h('div', { class: 'card farmer-head' },
      h('span', { class: 'avatar lg gold' }, initials(farmerName(f))),
      h('div', { class: 'grow', style: 'min-width:0' },
        h('h2', farmerName(f)),
        place ? h('div', { class: 'muted small' }, place) : null,
        h('div', { class: 'small', style: 'margin-top:6px;color:var(--leaf);font-weight:600' }, t('productsOnSale', f.products))),
      h('button', { type: 'button', class: 'btn ghost', onclick: () => { farmer = ''; shown = PAGE; draw(); syncUrl(); } }, icon('close'), t('allFarmers'))));
  }

  function drawChips() {
    clear(chips, ['ALL', ...CATEGORIES].map((c) => h('button', {
      type: 'button', class: 'chip', 'aria-pressed': String(category === c),
      onclick: () => { category = c; shown = PAGE; drawChips(); draw(); syncUrl(); },
    }, c === 'ALL' ? icon('cat_basket') : catIcon(c), c === 'ALL' ? t('all') : catLabel(c))));
  }

  function syncUrl() {
    const p = new URLSearchParams();
    if (q) p.set('q', q);
    if (category !== 'ALL') p.set('category', category);
    if (sort !== 'NEWEST') p.set('sort', sort);
    if (farmer) p.set('farmer', farmer);
    const next = `#/shop${p.toString() ? `?${p}` : ''}`;
    if (location.hash !== next) history.replaceState(null, '', next);
  }

  function draw() {
    drawFarmer();
    const list = filterProducts(all, { q, category, sort, farmer });
    count.textContent = t('productsCount', list.length);
    if (!list.length) {
      clear(grid);
      grid.append(h('div', { style: 'grid-column:1/-1' }, all.length
        ? emptyState('search', farmer && !q && category === 'ALL' ? t('farmerNothingTitle') : t('noMatchTitle'), farmer && !q && category === 'ALL' ? t('farmerNothingBody') : t('noMatchBody'), h('button', { class: 'btn ghost', onclick: () => { q = ''; search.value = ''; category = 'ALL'; farmer = ''; drawChips(); draw(); syncUrl(); } }, t('clearFilters')))
        : emptyState('grass', t('noProductsTitle'), t('noProductsBody'))));
      clear(more);
      return;
    }
    clear(grid, list.slice(0, shown).map(productCard));
    clear(more, list.length > shown ? h('button', { class: 'btn ghost', onclick: () => { shown += PAGE; draw(); } }, t('showMore', list.length - shown)) : null);
  }

  let timer;
  search.addEventListener('input', () => {
    clearTimeout(timer);
    timer = setTimeout(() => { q = search.value.trim(); shown = PAGE; draw(); syncUrl(); }, 250);
  });
  sortSel.addEventListener('change', () => { sort = sortSel.value; draw(); syncUrl(); });

  clear(view, h('div', { class: 'wrap' },
    pageHead(t('shopTitle'), t('shopSub')),
    h('div', { class: 'toolbar' }, h('label', { class: 'search' }, icon('search'), search), farmerSel, sortSel),
    farmerBox,
    h('div', { class: 'spread', style: 'margin-bottom:18px' }, chips, count),
    grid, more));
  drawChips();

  try {
    all = await loadProducts();
    drawFarmerOptions();
    draw();
  } catch (e) {
    console.error(e);
    clear(grid, h('div', { style: 'grid-column:1/-1' }, emptyState('info', t('errLoadProducts'), null,
      h('button', { class: 'btn primary', onclick: () => render(view, { query }) }, t('tryAgain')))));
  }
  return () => clearTimeout(timer);
}
