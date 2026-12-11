// Shop: every product on sale, with live search, category chips and sort, filtered on the page
// like the app's Browse screen (Firestore gets only status == ACTIVE, so no composite index).
import { h, clear, icon } from '../dom.js';
import { t } from '../i18n.js';
import { loadProducts } from '../store.js';
import { filterProducts, CATEGORIES } from '../format.js';
import { productCard, skeletons, catIcon, catLabel, emptyState, pageHead, setTitle } from '../ui.js';

const PAGE = 24;

export async function render(view, { query }) {
  setTitle(t('navShop'));
  let category = CATEGORIES.includes(query.get('category')) ? query.get('category') : 'ALL';
  let sort = query.get('sort') ?? 'NEWEST';
  let q = query.get('q') ?? '';
  let shown = PAGE;
  let all = [];

  const grid = h('div', { class: 'products', 'aria-live': 'polite' }, skeletons(8));
  const count = h('p', { class: 'muted small', role: 'status' });
  const more = h('div', { class: 'row center', style: 'margin-top:26px' });
  const search = h('input', { type: 'search', value: q, placeholder: t('searchHint'), 'aria-label': t('searchProducts'), autocomplete: 'off' });
  const chips = h('div', { class: 'chips', role: 'group', 'aria-label': t('categories') });
  const sortSel = h('select', { class: 'sort', 'aria-label': t('sortBy') },
    ['NEWEST', 'PRICE_LOW', 'PRICE_HIGH', 'NAME'].map((s) => h('option', { value: s, selected: s === sort }, t(`sort_${s}`))));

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
    const next = `#/shop${p.toString() ? `?${p}` : ''}`;
    if (location.hash !== next) history.replaceState(null, '', next);
  }

  function draw() {
    const list = filterProducts(all, { q, category, sort });
    count.textContent = t('productsCount', list.length);
    if (!list.length) {
      clear(grid);
      grid.append(h('div', { style: 'grid-column:1/-1' }, all.length
        ? emptyState('search', t('noMatchTitle'), t('noMatchBody'), h('button', { class: 'btn ghost', onclick: () => { q = ''; search.value = ''; category = 'ALL'; drawChips(); draw(); syncUrl(); } }, t('clearFilters')))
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
    h('div', { class: 'toolbar' }, h('label', { class: 'search' }, icon('search'), search), sortSel),
    h('div', { class: 'spread', style: 'margin-bottom:18px' }, chips, count),
    grid, more));
  drawChips();

  try {
    all = await loadProducts();
    draw();
  } catch (e) {
    console.error(e);
    clear(grid, h('div', { style: 'grid-column:1/-1' }, emptyState('info', t('errLoadProducts'), null,
      h('button', { class: 'btn primary', onclick: () => render(view, { query }) }, t('tryAgain')))));
  }
  return () => clearTimeout(timer);
}
