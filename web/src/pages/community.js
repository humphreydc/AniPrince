// Community: the public board on the customer website (stories, recipes, tips, questions and co-op
// news). Staff work through reports, remove posts or comments that break the rules, and post
// co-op news. Removals close the reports about them and keep what was said in the audit log.
import * as F from 'firebase/firestore';
import { h, pageHead, dataTable, openModal, confirmDialog, badge, clear, errorText, field, select, icon } from '../ui/dom.js';
import { store, on } from '../store.js';
import { dateTime, toDate } from '../domain/core.js';
import * as C from '../api/community-core.js';

export const REASONS = {
  SPAM: 'Spam or ads', RUDE: 'Rude or hurtful', FALSE: 'False or misleading', SELLING: 'Selling outside the co-op', OTHER: 'Something else',
};
const TOPICS = { STORY: 'Story', RECIPE: 'Recipe', TIP: 'Tip', QUESTION: 'Question', NEWS: 'Co-op news' };
const ROLES = { CUSTOMER: 'Customer', FARMER: 'Farmer', STAFF: 'Co-op' };

/** The customer website lives one folder up from the admin site (…/AniPrince/ and …/AniPrince/admin/). */
function postLink(postId) {
  if (!/\/admin\/?$/.test(location.pathname.replace(/index\.html$/, ''))) return null;
  return `${new URL('../', location.href.split('#')[0]).href}#/community/${encodeURIComponent(postId)}`;
}

const postOf = (id) => store.communityPosts.find((p) => p.id === id);
const ms = (x) => toDate(x)?.getTime() ?? 0;

export function render(root, ctx) {
  let tab = 'REPORTS';
  const tabs = h('div', { class: 'tabs' });
  const head = h('div', { class: 'card-head' });
  const reportsTable = dataTable({
    search: { placeholder: 'Post, comment, reason or reporter', text: (r) => `${r.postTitle ?? ''} ${r.excerpt ?? ''} ${REASONS[r.reason] ?? ''} ${r.details ?? ''} ${r.reporterName ?? ''}` },
    empty: 'No open reports. When someone reports a post or comment, it shows here.',
    onRow: (r) => reportDetail(ctx, r),
    sort: { key: 'when', dir: -1 },
    columns: [
      { key: 'when', label: 'Reported', sort: (r) => ms(r.createdAt), render: (r) => dateTime(r.createdAt) },
      { key: 'what', label: 'About', render: (r) => [h('b', r.postTitle ?? postOf(r.postId)?.title ?? 'Post'), h('span', { class: 'sub' }, r.commentId ? 'A comment' : 'The post')] },
      { key: 'reason', label: 'Reason', sort: (r) => r.reason ?? '', render: (r) => badge(REASONS[r.reason] ?? r.reason, r.reason === 'RUDE' || r.reason === 'SELLING' ? 'b-red' : 'b-gold') },
      { key: 'ex', label: 'What it says', render: (r) => h('span', { class: 'clamp' }, r.excerpt ?? '') },
      { key: 'by', label: 'Reported by', render: (r) => r.reporterName ?? '' },
    ],
  });
  const postsTable = dataTable({
    search: { placeholder: 'Title, text or author', text: (p) => `${p.title ?? ''} ${p.body ?? ''} ${p.authorName ?? ''}` },
    empty: 'No posts yet.',
    onRow: (p) => postDetail(ctx, p),
    sort: { key: 'when', dir: -1 },
    columns: [
      { key: 'when', label: 'Posted', sort: (p) => ms(p.createdAt), render: (p) => dateTime(p.createdAt) },
      { key: 'title', label: 'Post', sort: (p) => p.title ?? '', render: (p) => [h('b', p.title ?? ''), h('span', { class: 'sub clamp' }, p.body ?? '')] },
      { key: 'topic', label: 'Topic', sort: (p) => p.topic ?? '', render: (p) => badge(TOPICS[p.topic] ?? p.topic, p.topic === 'NEWS' ? 'b-green' : 'b-gray') },
      { key: 'author', label: 'Author', sort: (p) => p.authorName ?? '', render: (p) => [h('b', p.authorName ?? ''), h('span', { class: 'sub' }, ROLES[p.authorRole] ?? '')] },
      { key: 'likes', label: 'Likes', num: true, sort: (p) => p.likeCount ?? 0, render: (p) => String(p.likeCount ?? 0) },
      { key: 'comments', label: 'Comments', num: true, sort: (p) => p.commentCount ?? 0, render: (p) => String(p.commentCount ?? 0) },
      { key: 'reports', label: 'Reports', num: true, sort: (p) => reportsFor(p.id).length, render: (p) => (reportsFor(p.id).length ? badge(String(reportsFor(p.id).length), 'b-red') : '') },
    ],
  });
  const body = h('div');
  const errBox = h('div');
  root.append(
    pageHead('Community', 'The public board on the customer website. Review reports, remove what breaks the rules, and post co-op news.',
      h('button', { type: 'button', onclick: () => newsDialog(ctx) }, icon('add'), 'Post co-op news')),
    errBox,
    h('div', { class: 'card' }, tabs, head, body));

  function draw() {
    const err = store.errors.communityReports || store.errors.communityPosts;
    clear(errBox, err ? h('p', { class: 'banner error' }, `The community board could not be loaded: ${errorText(err)} Deploy the latest Firestore rules (firebase deploy --only firestore:rules).`) : null);
    clear(tabs, [['REPORTS', 'Reports to review', store.communityReports.length], ['POSTS', 'Recent posts', store.communityPosts.length]].map(([id, label, n]) =>
      h('button', { type: 'button', class: tab === id ? 'active' : '', onclick: () => { tab = id; draw(); } }, label, h('span', { class: 'pill' }, String(n)))));
    const table = tab === 'REPORTS' ? reportsTable : postsTable;
    clear(head, h('div', { class: 'row grow' }, table.searchBox));
    clear(body, table.el);
    reportsTable.update(store.communityReports);
    postsTable.update(store.communityPosts);
  }
  draw();
  const offs = [on('communityReports', draw), on('communityPosts', draw)];
  return () => offs.forEach((o) => o());
}

const reportsFor = (postId) => store.communityReports.filter((r) => r.postId === postId);

function linkRow(postId) {
  const url = postLink(postId);
  return url ? h('p', { class: 'small' }, h('a', { href: url, target: '_blank', rel: 'noopener' }, 'Open on the website')) : null;
}

export function reportDetail(ctx, r) {
  const others = store.communityReports.filter((x) => x.id !== r.id && x.postId === r.postId && (x.commentId ?? null) === (r.commentId ?? null));
  const post = postOf(r.postId);
  const m = openModal({
    title: r.commentId ? 'Reported comment' : 'Reported post',
    subtitle: `${REASONS[r.reason] ?? r.reason} · by ${r.reporterName ?? 'a member'} · ${dateTime(r.createdAt)}`,
    body: [
      h('p', { class: 'muted small' }, 'Post'), h('h3', { style: 'margin:2px 0 10px' }, r.postTitle ?? post?.title ?? 'Removed post'),
      h('p', { class: 'muted small' }, r.commentId ? 'The comment' : 'What it says'),
      h('p', { style: 'white-space:pre-wrap;margin-top:2px' }, r.excerpt || '(empty)'),
      r.details ? [h('p', { class: 'muted small', style: 'margin-top:12px' }, 'Reporter\'s note'), h('p', { style: 'white-space:pre-wrap' }, r.details)] : null,
      others.length ? h('p', { class: 'banner', style: 'margin-top:12px' }, `${others.length} more ${others.length === 1 ? 'report' : 'reports'} about the same ${r.commentId ? 'comment' : 'post'}.`) : null,
      post ? null : h('p', { class: 'muted small', style: 'margin-top:12px' }, 'The post was already removed.'),
      linkRow(r.postId),
    ],
    actions: [
      { label: 'Dismiss report', class: 'secondary', onClick: () => ctx.api.dismissReport(r.id), success: 'Report dismissed.' },
      { label: r.commentId ? 'Remove comment' : 'Remove post', class: 'danger', closes: false, onClick: () => {
        confirmDialog({
          title: r.commentId ? 'Remove this comment?' : 'Remove this post?', danger: true, confirm: 'Remove',
          message: r.commentId
            ? 'It disappears from the website for everyone. Reports about it are closed and what it said is kept in the audit log.'
            : 'The post and all its comments disappear from the website for everyone. Reports about it are closed and what it said is kept in the audit log.',
          onConfirm: async () => {
            if (r.commentId) await ctx.api.removeCommunityComment(r.postId, r.commentId);
            else await ctx.api.removeCommunityPost(r.postId);
            m.close();
          },
          success: r.commentId ? 'Comment removed.' : 'Post removed.',
        });
        return false;
      } },
    ],
  });
}

export function postDetail(ctx, p) {
  const box = h('div', { class: 'stack', style: 'gap:10px' }, h('p', { class: 'muted small' }, 'Loading comments…'));
  let stop = () => {};
  const m = openModal({
    title: p.title, wide: true,
    subtitle: `${TOPICS[p.topic] ?? p.topic} · ${p.authorName ?? ''} (${ROLES[p.authorRole] ?? ''}) · ${dateTime(p.createdAt)} · ${p.likeCount ?? 0} likes`,
    body: [h('p', { style: 'white-space:pre-wrap' }, p.body), linkRow(p.id), h('h3', { style: 'margin:18px 0 8px' }, 'Comments'), box],
    onClose: () => stop(),
    actions: [
      { label: 'Close', class: 'secondary' },
      { label: 'Remove post', class: 'danger', closes: false, onClick: () => {
        confirmDialog({ title: 'Remove this post?', danger: true, confirm: 'Remove',
          message: 'The post and all its comments disappear from the website for everyone. What it said is kept in the audit log.',
          onConfirm: async () => { await ctx.api.removeCommunityPost(p.id); m.close(); }, success: 'Post removed.' });
        return false;
      } },
    ],
  });
  stop = F.onSnapshot(F.query(F.collection(ctx.db, 'communityPosts', p.id, 'comments'), F.orderBy('createdAt', 'asc'), F.limit(300)), (snap) => {
    if (snap.empty) { clear(box, h('p', { class: 'muted small' }, 'No comments.')); return; }
    clear(box, snap.docs.map((d) => {
      const c = d.data();
      return h('div', { class: 'row', style: 'align-items:flex-start;gap:12px;border-top:1px solid var(--line-soft);padding-top:10px' },
        h('div', { class: 'grow' }, h('b', c.authorName ?? ''), h('span', { class: 'muted small' }, ` ${ROLES[c.authorRole] ?? ''} · ${dateTime(c.createdAt)}`),
          h('p', { style: 'white-space:pre-wrap;margin-top:2px' }, c.body)),
        h('button', { type: 'button', class: 'secondary small', onclick: () => confirmDialog({ title: 'Remove this comment?', danger: true, confirm: 'Remove',
          message: 'It disappears from the website for everyone. What it said is kept in the audit log.',
          onConfirm: () => ctx.api.removeCommunityComment(p.id, d.id), success: 'Comment removed.' }) }, 'Remove'));
    }));
  }, (e) => clear(box, h('p', { class: 'banner error' }, errorText(e))));
}

function newsDialog(ctx) {
  const topic = select(Object.entries(TOPICS).map(([value, label]) => ({ value, label })), 'NEWS');
  const title = h('input', { maxlength: C.LIMITS.title, placeholder: 'e.g. Pickup hours this December' });
  const text = h('textarea', { maxlength: C.LIMITS.body, rows: 7, placeholder: 'What members should know' });
  openModal({
    title: 'Post to the community', subtitle: `Shown on the website as ${ctx.me.name} (Co-op).`,
    body: [field('Topic', topic), field('Title', title), field('Post', text)],
    actions: [
      { label: 'Cancel', class: 'secondary' },
      { label: 'Publish', success: 'Posted to the community.', onClick: async () => {
        let post;
        try {
          post = C.cleanPost({ topic: topic.value, title: title.value, body: text.value });
        } catch (e) {
          throw Object.assign(new Error(`${e.message}.`), { name: 'UserError' });
        }
        await C.createPost(ctx.db, { uid: ctx.me.uid, name: ctx.me.name, role: 'STAFF' }, post);
      } },
    ],
  });
}
