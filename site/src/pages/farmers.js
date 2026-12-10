// Meet our farmers: the member farms behind the products on sale, from the listings themselves
// (farmer profiles are private, so only what the co-op shows on products appears here).
import { h, clear, icon } from '../dom.js';
import { t } from '../i18n.js';
import { loadProducts } from '../store.js';
import { farmersFrom, initials } from '../format.js';
import { catIcon, catLabel, emptyState, pageHead, setTitle } from '../ui.js';

export async function render(view) {
  setTitle(t('navFarmers'));
  const grid = h('div', { class: 'grid-3' }, h('div', { class: 'skeleton', style: 'min-height:140px' }), h('div', { class: 'skeleton', style: 'min-height:140px' }));
  clear(view,
    h('div', { class: 'wrap' }, pageHead(t('farmersTitle'), t('farmersSub')), grid),
    h('section', { class: 'section' }, h('div', { class: 'wrap split' },
      h('div', { class: 'photo' }, h('img', { src: 'img/farmer-800.jpg', alt: t('farmerPhotoAlt'), loading: 'lazy' })),
      h('div', h('h2', t('becomeMemberTitle')), h('p', { class: 'muted', style: 'margin:12px 0 20px' }, t('becomeMemberBody')),
        h('ul', { class: 'checks' }, ['member1', 'member2', 'member3'].map((k) => h('li', icon('check'), h('div', h('b', t(`${k}Title`)), h('span', t(`${k}Body`))))))))));
  try {
    const farmers = farmersFrom(await loadProducts());
    clear(grid, farmers.length ? farmers.map((f) => h('a', { class: 'card farmer-card', href: `#/shop?q=${encodeURIComponent(f.farm ?? '')}`, style: 'color:inherit;text-decoration:none' },
      h('span', { class: 'avatar lg gold' }, initials(f.farm || f.name)),
      h('div', { class: 'grow', style: 'min-width:0' },
        h('h3', f.farm ?? f.name), h('div', { class: 'muted small' }, [f.name, [f.town, f.province].filter(Boolean).join(', ')].filter(Boolean).join(' · ')),
        h('div', { class: 'farmer-cats' }, [...f.categories].map((c) => h('span', { class: `cat-${c}`, title: catLabel(c) }, catIcon(c)))),
        h('div', { class: 'small', style: 'margin-top:6px;color:var(--leaf)' }, t('productsOnSale', f.products)))))
      : h('div', { style: 'grid-column:1/-1' }, emptyState('agriculture', t('noFarmersYet'), t('noFarmersYetBody'))));
  } catch {
    clear(grid, h('p', { class: 'muted' }, t('errLoadProducts')));
  }
}
