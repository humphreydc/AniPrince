// "Get the app": the Android app download (APK from the app-latest release), a QR code for
// phones, and what the app does for customers, farmers and couriers.
import QRCode from 'qrcode';
import { h, clear, icon } from '../dom.js';
import { t } from '../i18n.js';
import { CONFIG } from '../config.js';
import { setTitle } from '../ui.js';

function qr(url) {
  const img = h('img', { alt: t('qrAlt'), width: 132, height: 132 });
  QRCode.toDataURL(url, { margin: 1, width: 264, color: { dark: '#173a20', light: '#ffffff' } })
    .then((src) => { img.src = src; })
    .catch(() => img.remove());
  return h('div', { class: 'qr' }, img);
}

export function downloadButton(cls = 'btn gold lg') {
  return h('a', { class: cls, href: CONFIG.appDownloadUrl, rel: 'noopener', download: 'AniPrince.apk' }, icon('download'), t('downloadApk'));
}

/** The green band with the download button and QR code (landing page and this page). */
export function appBand() {
  return h('div', { class: 'app-band' },
    h('div',
      h('span', { class: 'eyebrow', style: 'color:var(--gold)' }, icon('android'), t('appEyebrow')),
      h('h2', t('appTitle')),
      h('p', t('appSub')),
      h('div', { class: 'row' }, downloadButton(), h('a', { class: 'btn on-dark lg', href: '#/app' }, t('appMore'))),
      h('div', { class: 'store-note' }, icon('shield'), h('span', t('appSafe')))),
    h('div', { class: 'row center', style: 'gap:22px' }, qr(CONFIG.appDownloadUrl),
      h('p', { style: 'margin:0;max-width:18ch;color:#fff;font-weight:600' }, t('scanToDownload'))));
}

/** The app's buyer home screen, drawn in HTML (no screenshot files to keep up to date). */
export function phoneMock() {
  const card = (cat, ic, name, price) => h('div', { class: 'ph-card' },
    h('div', { class: `tile cat-${cat}` }, icon(ic)), h('div', { class: 't' }, h('b', name), h('i', price)));
  return h('div', { class: 'phone', role: 'img', 'aria-label': t('phoneAlt') }, h('div', { class: 'phone-screen' },
    h('div', { class: 'phone-notch' }),
    h('div', { class: 'ph-head' }, h('small', t('mockGreeting')), h('b', 'Maria Santos'),
      h('div', { class: 'ph-search' }, icon('search'), t('mockSearch'))),
    h('div', { class: 'ph-body' },
      h('div', { class: 'ph-banner', style: 'background-image:url(img/market-800.jpg)' }, h('span', t('mockBanner'))),
      h('div', { class: 'ph-chips' }, h('span', { class: 'on' }, t('all')), h('span', t('cat_VEGETABLES')), h('span', t('cat_FRUITS'))),
      h('div', { class: 'ph-grid' },
        card('VEGETABLES', 'cat_vegetables', t('mockItem1'), '₱80.00'),
        card('FRUITS', 'cat_fruits', t('mockItem2'), '₱120.00'),
        card('GRAINS', 'cat_grains', t('mockItem3'), '₱1,450.00'),
        card('ROOT_CROPS', 'cat_root_crops', t('mockItem4'), '₱65.00')),
      h('div', { class: 'ph-order' }, icon('truck'), h('div', h('b', t('mockOrderTitle')), h('span', t('mockOrderSub')),
        h('div', { class: 'ph-track' }, h('i', { class: 'on' }), h('i', { class: 'on' }), h('i', { class: 'on' }), h('i'))))),
    h('div', { class: 'ph-nav' },
      h('span', { class: 'on' }, icon('home'), t('mockHome')), h('span', icon('receipt'), t('navOrders')),
      h('span', icon('cart'), t('navCart')), h('span', icon('person'), t('mockProfile')))));
}

export async function render(view) {
  setTitle(t('getTheApp'));
  const roles = [
    ['cart', 'leaf', 'appCustomers'],
    ['agriculture', 'gold', 'appFarmers'],
    ['truck', 'clay', 'appCouriers'],
  ];
  clear(view,
    h('section', { class: 'section' }, h('div', { class: 'wrap split' },
      h('div',
        h('span', { class: 'eyebrow' }, icon('android'), t('appEyebrow')),
        h('h1', t('appPageTitle')),
        h('p', { class: 'muted', style: 'margin:14px 0 26px;font-size:18px' }, t('appPageSub')),
        h('div', { class: 'row' }, downloadButton('btn primary lg'),
          h('a', { class: 'btn ghost lg', href: CONFIG.appReleasePage, rel: 'noopener', target: '_blank' }, t('releaseNotes'), icon('open'))),
        h('div', { class: 'row', style: 'margin-top:26px;gap:18px' }, qr(CONFIG.appDownloadUrl), h('p', { class: 'muted', style: 'max-width:28ch' }, t('scanToDownloadLong')))),
      h('div', phoneMock()))),
    h('section', { class: 'section sand' }, h('div', { class: 'wrap' },
      h('div', { class: 'section-head' }, h('div', h('h2', t('appForEveryone')), h('p', t('appForEveryoneSub')))),
      h('div', { class: 'grid-3' }, roles.map(([ic, tone, k]) => h('div', { class: 'card' },
        h('span', { class: `tone ${tone}` }, icon(ic)), h('h3', t(`${k}Title`)), h('p', t(`${k}Body`))))))),
    h('section', { class: 'section' }, h('div', { class: 'wrap mid' },
      h('h2', t('installTitle')),
      h('ol', { class: 'stack', style: 'padding-left:22px;margin-top:18px' },
        [1, 2, 3, 4].map((i) => h('li', h('b', t(`install${i}Title`)), h('div', { class: 'muted' }, t(`install${i}Body`))))),
      h('div', { class: 'banner info notice', style: 'margin-top:22px' }, icon('info'), h('span', t('installNote'))))));
}
