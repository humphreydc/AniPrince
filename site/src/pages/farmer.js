// A farmer's profile: who they are (name, farm, town, what they grow, how much is on sale) and
// every product they list, in stock first. Built from the products on the shop, since farmer
// accounts are private. Linked from a product's page and from Our farmers.
import { h, clear, icon } from '../dom.js';
import { t } from '../i18n.js';
import { loadProducts } from '../store.js';
import { farmerProfile, initials } from '../format.js';
import { productCard, skeletons, catIcon, catLabel, emptyState, setTitle } from '../ui.js';

export async function render(view, { params }) {
  setTitle(t('farmerProfileTitle'));
  const body = h('div', { class: 'wrap', style: 'padding-top:28px' },
    h('div', { class: 'skeleton', style: 'min-height:170px;margin-bottom:28px' }), h('div', { class: 'products' }, skeletons(4)));
  clear(view, body);
  let f;
  try {
    f = farmerProfile(await loadProducts(), params.id);
  } catch (e) {
    console.error(e);
    clear(body, emptyState('info', t('errLoadProducts'), null,
      h('button', { class: 'btn primary', onclick: () => render(view, { params }) }, t('tryAgain'))));
    return;
  }
  if (!f) {
    clear(body, emptyState('grass', t('farmerGoneTitle'), t('farmerGoneBody'),
      h('a', { class: 'btn primary', href: '#/farmers' }, t('navFarmers'))));
    return;
  }
  setTitle(f.name);
  clear(body,
    h('nav', { class: 'crumbs', 'aria-label': t('breadcrumb') }, h('a', { href: '#/farmers' }, t('navFarmers')), icon('chevron_right'), h('span', f.name)),
    h('section', { class: 'card fprofile' },
      h('span', { class: 'avatar xl gold', 'aria-hidden': 'true' }, initials(f.name)),
      h('div', { class: 'grow', style: 'min-width:0' },
        h('h1', f.name),
        h('span', { class: 'pill done' }, t('farmerMember')),
        h('div', { class: 'facts' },
          f.farm ? h('span', icon('agriculture'), f.farm) : null,
          f.town ? h('span', icon('location'), f.town) : null,
          f.categories.length ? h('span', t('farmerGrows'), h('span', { class: 'farmer-cats', style: 'margin:0' },
            f.categories.map((c) => h('span', { class: `cat-${c}`, title: catLabel(c) }, catIcon(c)))),
            f.categories.map(catLabel).join(', ')) : null)),
      h('div', { class: 'fstats' },
        h('div', h('b', String(f.onSale)), h('span', t('farmerOnSale'))),
        h('div', h('b', { style: 'color:var(--ink)' }, String(f.products.length)), h('span', t('farmerListed'))))),
    h('h2', { style: 'margin:40px 0 16px' }, t('farmerProductsTitle', f.name)),
    h('div', { class: 'products' }, f.products.map(productCard)));
}
