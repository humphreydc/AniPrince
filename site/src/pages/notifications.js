// Notices from the co-op (order updates, payments, payouts), newest first. Opening the page marks
// them read, like the app.
import { h, clear, icon, errorText } from '../dom.js';
import { t } from '../i18n.js';
import { dateTimeText } from '../format.js';
import { emptyState, pageHead, setTitle } from '../ui.js';
import { notifications, markRead } from '../api/shop.js';

const ICON = { PAYMENT: 'payments', ORDER_STATUS: 'receipt', PAYOUT: 'payments', DONATION: 'favorite' };

export async function render(view) {
  setTitle(t('navNotifications'));
  const list = h('div', { class: 'card rows' }, h('p', { class: 'muted' }, t('loading')));
  clear(view, h('div', { class: 'wrap mid' }, pageHead(t('noticesTitle'), t('noticesSub')), list));
  let items;
  try {
    items = await notifications();
  } catch (e) {
    clear(list, emptyState('info', t('errGeneric'), errorText(e)));
    return;
  }
  if (!items.length) {
    clear(list, emptyState('bell', t('noticesEmpty'), t('noticesEmptyBody')));
    return;
  }
  clear(list, items.map((n) => {
    const body = h('div', { class: 'grow' }, h('b', n.title), n.message ? h('div', { class: 'sub' }, n.message) : null,
      h('div', { class: 'muted small' }, dateTimeText(n.createdAt)));
    const inner = [h('span', { class: `tone ${n.read ? 'leaf' : 'gold'}`, style: 'margin:0;width:42px;height:42px' }, icon(ICON[n.type] ?? 'bell')), body,
      n.read ? null : h('span', { class: 'pill pending' }, t('new'))];
    return n.orderId ? h('a', { class: 'line', href: `#/orders/${n.orderId}`, style: 'color:inherit;text-decoration:none' }, inner) : h('div', { class: 'line' }, inner);
  }));
  const unread = items.filter((n) => !n.read).map((n) => n.id);
  if (unread.length) markRead(unread).catch((e) => console.warn(e));
}
