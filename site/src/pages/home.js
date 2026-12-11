// Landing page: what AniPrince is, how it works, how it helps farmers, fresh products, the app,
// the community, donations and common questions.
import { h, clear, icon } from '../dom.js';
import { t } from '../i18n.js';
import { loadProducts } from '../store.js';
import { filterProducts, farmersFrom } from '../format.js';
import { productCard, skeletons, catIcon, catLabel, setTitle } from '../ui.js';
import { appBand, phoneMock } from './get-app.js';
import { posts } from '../api/community.js';
import { postCard } from './community.js';

export async function render(view, { anchor }) {
  setTitle('');
  const facts = h('div', { class: 'hero-facts' });
  const CATS = ['VEGETABLES', 'FRUITS', 'GRAINS', 'ROOT_CROPS'];
  const catCounts = Object.fromEntries(CATS.map((c) => [c, h('span', { class: 'cat-count' }, t('catBrowse'))]));
  const featured = h('div', { class: 'products' }, skeletons(4));
  const latest = h('div', { class: 'grid-3' });

  clear(view,
    // hero
    h('section', { class: 'hero' },
      h('div', { class: 'hero-bg', style: 'background-image:url(img/market.jpg)' }),
      h('div', { class: 'wrap hero-inner' },
        h('div',
          h('span', { class: 'hero-pill' }, icon('agriculture'), t('heroPill')),
          h('h1', t('heroTitleA'), ' ', h('em', t('heroTitleB'))),
          h('p', { class: 'lead' }, t('heroLead')),
          h('div', { class: 'row' },
            h('a', { class: 'btn gold lg', href: '#/shop' }, icon('store'), t('heroShop')),
            h('a', { class: 'btn on-dark lg', href: '#/app' }, icon('android'), t('getTheApp'))),
          facts),
        h('div', { class: 'hero-phone' }, phoneMock()))),

    // categories
    // Four big category stops in the same style as How it works; each opens the shop filtered.
    h('section', { class: 'section cats-section' }, h('div', { class: 'wrap' },
      h('div', { class: 'section-head' }, h('div',
        h('span', { class: 'eyebrow' }, icon('cat_basket'), t('catEyebrow')),
        h('h2', t('catTitle')), h('p', t('catSub')))),
      h('div', { class: 'catpath' }, CATS.map((c) =>
        h('a', { class: `cat-stop c-${c}`, href: `#/shop?category=${c}` },
          h('span', { class: 'cat-circle', 'aria-hidden': 'true' }, catIcon(c)),
          h('span', { class: 'cat-name' }, catLabel(c)),
          h('span', { class: 'cat-blurb' }, t(`catBlurb_${c}`)),
          h('span', { class: 'cat-link' }, catCounts[c], icon('chevron_right'))))))),

    // how it works
    h('section', { class: 'section sand', id: 'how' }, h('div', { class: 'wrap' },
      h('div', { class: 'section-head' }, h('div',
        h('span', { class: 'eyebrow' }, icon('list'), t('howEyebrow')),
        h('h2', t('howTitle')), h('p', t('howSub')))),
      // A numbered path from the farm to the buyer: one icon per step on a dashed line.
      h('ol', { class: 'howpath' }, [
        ['cat_basket', 'how1'], ['store', 'how2'], ['cart', 'how3'], ['truck', 'how4'],
      ].map(([ic, k], i) => h('li', { class: 'tl-step' },
        h('div', { class: 'tl-mark', 'aria-hidden': 'true' }, h('span', { class: 'tl-icon' }, icon(ic)), h('span', { class: 'tl-no' }, String(i + 1))),
        h('div', { class: 'tl-text' },
          h('h3', t(`${k}Title`)), h('p', t(`${k}Body`)),
          h('span', { class: 'tl-chip' }, icon('check'), t(`${k}Chip`)))))))),

    // how it helps farmers
    h('section', { class: 'section' }, h('div', { class: 'wrap split' },
      h('div', { class: 'photo' },
        h('img', { src: 'img/farmer-800.jpg', srcset: 'img/farmer-800.jpg 800w, img/farmer.jpg 1600w', sizes: '(max-width: 860px) 100vw, 560px', alt: t('farmerPhotoAlt'), loading: 'lazy' }),
        h('div', { class: 'photo-cap' }, icon('favorite'), t('farmerPhotoCap'))),
      h('div',
        h('span', { class: 'eyebrow' }, icon('eco'), t('helpsEyebrow')),
        h('h2', t('helpsTitle')),
        h('p', { class: 'muted', style: 'margin-top:12px' }, t('helpsSub')),
        h('ul', { class: 'checks' }, ['helps1', 'helps2', 'helps3', 'helps4', 'helps5'].map((k) =>
          h('li', icon('check'), h('div', h('b', t(`${k}Title`)), h('span', t(`${k}Body`)))))),
        h('div', { class: 'row', style: 'margin-top:26px' },
          h('a', { class: 'btn primary', href: '#/farmers' }, t('meetFarmers')),
          h('a', { class: 'btn ghost', href: '#/donate' }, icon('favorite'), t('supportFarmers')))))),

    // fresh products
    h('section', { class: 'section sand' }, h('div', { class: 'wrap' },
      h('div', { class: 'section-head' },
        h('div', h('span', { class: 'eyebrow' }, icon('grass'), t('freshEyebrow')), h('h2', t('freshTitle')), h('p', t('freshSub'))),
        h('a', { class: 'btn ghost', href: '#/shop' }, t('seeAll'), icon('arrow'))),
      featured)),

    // app
    h('section', { class: 'section', id: 'app' }, h('div', { class: 'wrap' }, appBand())),

    // community
    h('section', { class: 'section sand' }, h('div', { class: 'wrap' },
      h('div', { class: 'section-head' },
        h('div', h('span', { class: 'eyebrow' }, icon('forum'), t('communityEyebrow')), h('h2', t('communityTitle')), h('p', t('communitySub'))),
        h('a', { class: 'btn ghost', href: '#/community' }, t('joinConversation'), icon('arrow'))),
      latest)),

    // donate
    h('section', { class: 'section' }, h('div', { class: 'wrap split reverse' },
      h('div', { class: 'photo' }, h('img', { src: 'img/market-800.jpg', alt: t('marketPhotoAlt'), loading: 'lazy' })),
      h('div',
        h('span', { class: 'eyebrow' }, icon('favorite'), t('donateEyebrow')),
        h('h2', t('donateTitle')), h('p', { class: 'muted', style: 'margin:12px 0 24px' }, t('donateSub')),
        h('a', { class: 'btn gold', href: '#/donate' }, t('donateCta'))))),

    // FAQ
    h('section', { class: 'section sand' }, h('div', { class: 'wrap mid' },
      h('div', { class: 'section-head' }, h('div', h('span', { class: 'eyebrow' }, icon('help'), t('faqEyebrow')), h('h2', t('faqTitle')))),
      h('div', { class: 'faq' }, [1, 2, 3, 4, 5, 6, 7].map((i) =>
        h('details', h('summary', t(`faq${i}Q`), icon('expand_more')), h('p', t(`faq${i}A`))))))));

  if (anchor) setTimeout(() => document.getElementById(anchor)?.scrollIntoView({ behavior: 'smooth' }), 50);

  loadProducts().then((list) => {
    const onSale = filterProducts(list, { sort: 'NEWEST' });
    for (const c of CATS) {
      const n = onSale.filter((p) => p.category === c).length;
      catCounts[c].textContent = n ? t('catOnSale', n) : t('catSoon');
    }
    clear(featured, onSale.length ? onSale.slice(0, 8).map(productCard)
      : h('p', { class: 'muted' }, t('noProductsYet')));
    const farmerCount = farmersFrom(list).length;
    clear(facts,
      h('div', h('b', String(onSale.length)), h('span', t('factProducts'))),
      h('div', h('b', String(farmerCount)), h('span', t('factFarmers'))),
      h('div', h('b', t('factPayValue')), h('span', t('factPay'))));
  }).catch((e) => {
    console.error(e);
    clear(featured, h('p', { class: 'muted' }, t('errLoadProducts')));
  });

  posts({ size: 3 }).then(({ list }) => {
    clear(latest, list.length ? list.map((p) => postCard(p, { compact: true }))
      : h('div', { class: 'card' }, h('p', t('communityEmptyTeaser')), h('a', { href: '#/community', class: 'link' }, t('beFirst'))));
  }).catch(() => clear(latest, h('p', { class: 'muted' }, t('errLoadCommunity'))));

}
