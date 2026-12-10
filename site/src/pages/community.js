// Community board: stories, recipes, tips and questions from customers and farmers, and news from
// the co-op. Anyone can read; signed-in members post, like and comment. Staff moderate from the
// staff website.
import { h, clear, icon, toast, busy, errorText, dialog, confirmBox, field, banner } from '../dom.js';
import { t, tList } from '../i18n.js';
import { state, isMember } from '../store.js';
import { go } from '../nav.js';
import { dateText, initials } from '../format.js';
import { emptyState, setTitle } from '../ui.js';
import * as C from '../api/community.js';

export const TOPIC_ICON = { STORY: 'agriculture', RECIPE: 'cat_vegetables', TIP: 'eco', QUESTION: 'help', NEWS: 'store' };
export const AVATAR_TONE = { FARMER: 'gold', STAFF: '', CUSTOMER: 'clay' };
export const commentsText = (n) => t('commentsN', n ?? 0);

export function authorLine(x) {
  return h('div', { class: 'post-head' },
    h('span', { class: `avatar ${AVATAR_TONE[x.authorRole] ?? ''}` }, initials(x.authorName)),
    h('div', { class: 'who' },
      h('b', x.authorName ?? t('member'), h('span', { class: `role-tag ${x.authorRole}` }, t(`board_${x.authorRole}`))),
      h('span', { class: 'muted small' }, dateText(x.createdAt))));
}

/** A post in a list. opts: { compact, liked, onLike, actions } */
export function postCard(p, opts = {}) {
  const like = h('button', { type: 'button', class: `react${opts.liked ? ' on' : ''}`, 'aria-pressed': String(!!opts.liked), 'aria-label': t('likeN', p.likeCount ?? 0) },
    icon(opts.liked ? 'favorite' : 'heart_outline'), h('span', String(p.likeCount ?? 0)));
  if (opts.onLike) like.addEventListener('click', () => opts.onLike(p, like));
  else like.addEventListener('click', () => go(`community/${p.id}`));
  return h('article', { class: 'card post' },
    authorLine(p),
    h('span', { class: 'topic' }, icon(TOPIC_ICON[p.topic] ?? 'forum'), t(`topic_${p.topic}`)),
    h('h3', h('a', { href: `#/community/${p.id}` }, p.title)),
    h('p', { class: `post-body${opts.compact !== false ? ' clamp' : ''}` }, p.body),
    h('div', { class: 'post-foot' }, like,
      h('a', { class: 'react', href: `#/community/${p.id}` }, icon('comment'), h('span', commentsText(p.commentCount))),
      opts.actions ?? null));
}

/** New or edited post. Resolves with the post id, or undefined. */
export function postDialog(existing) {
  return dialog(existing ? t('editPost') : t('newPost'), (close) => {
    const staff = ['STAFF', 'ADMIN'].includes(state.profile?.role);
    const topics = C.TOPICS.filter((x) => x !== 'NEWS' || staff);
    const topic = h('select', topics.map((x) => h('option', { value: x, selected: existing?.topic === x }, t(`topic_${x}`))));
    const title = h('input', { maxlength: C.LIMITS.title, value: existing?.title ?? '', placeholder: t('postTitleHint') });
    const body = h('textarea', { class: 'input', maxlength: C.LIMITS.body, rows: 7, placeholder: t('postBodyHint') });
    body.value = existing?.body ?? '';
    const count = h('div', { class: 'counter' });
    const upd = () => { count.textContent = `${body.value.length} / ${C.LIMITS.body}`; };
    body.addEventListener('input', upd);
    upd();
    const msg = h('div', { class: 'hidden' });
    const save = h('button', { type: 'submit', class: 'btn primary' }, existing ? t('saveChanges') : t('publish'));
    return h('form', { class: 'stack', novalidate: true, onsubmit: (e) => {
      e.preventDefault();
      busy(save, async () => {
        const post = { topic: topic.value, title: title.value, body: body.value };
        try {
          C.cleanPost(post);
        } catch (err) {
          banner(msg, 'error', t(`errPost_${err.field}`));
          return;
        }
        try {
          if (existing) {
            await C.editPost(existing.id, post);
            close(existing.id);
          } else {
            close(await C.createPost(post));
          }
          toast(existing ? t('postSaved') : t('postPublished'));
        } catch (err) {
          banner(msg, 'error', errorText(err));
        }
      });
    } }, field(t('topic'), topic), field(t('postTitle'), title), field(t('postBody'), body), count,
    h('p', { class: 'muted small' }, t('postPublicNote')), msg,
    h('div', { class: 'actions' }, h('button', { type: 'button', class: 'btn ghost', onclick: () => close(undefined) }, t('cancel')), save));
  }, { wide: true });
}

export function reportDialog(post, comment = null) {
  return dialog(t('reportTitle'), (close) => {
    const reasons = C.REPORT_REASONS;
    const labels = tList('reportReasons');
    let picked = null;
    const details = h('textarea', { class: 'input', maxlength: 300, rows: 3, placeholder: t('reportDetailsHint') });
    const msg = h('div', { class: 'hidden' });
    const send = h('button', { type: 'submit', class: 'btn danger' }, t('sendReport'));
    return h('form', { class: 'stack', onsubmit: (e) => {
      e.preventDefault();
      busy(send, async () => {
        if (picked == null) { banner(msg, 'error', t('errReason')); return; }
        try {
          await C.report({ postId: post.id, commentId: comment?.id ?? null, postTitle: post.title,
            excerpt: (comment?.body ?? post.body ?? '').slice(0, 300), reason: reasons[picked], details: details.value });
          toast(t('reportSent'));
          close(true);
        } catch (err) {
          banner(msg, 'error', errorText(err));
        }
      });
    } }, h('p', { class: 'muted' }, t('reportSub')),
    h('div', { class: 'stack', role: 'radiogroup' }, reasons.map((r, i) => {
      const input = h('input', { type: 'radio', name: 'reason', value: r });
      input.addEventListener('change', () => { picked = i; });
      return h('label', { class: 'choice', style: 'padding:12px 14px' }, input, h('div', h('b', { style: 'font-weight:600' }, labels[i])));
    })), field(t('reportDetails'), details), msg,
    h('div', { class: 'actions' }, h('button', { type: 'button', class: 'btn ghost', onclick: () => close(false) }, t('cancel')), send));
  });
}

export async function likeClick(p, btn, liked) {
  if (!state.user) { go(`login?next=${encodeURIComponent(`community/${p.id}`)}`); return; }
  if (!isMember()) { toast(t('errCommunityRole'), 'error'); return; }
  btn.disabled = true;
  try {
    const on = await C.toggleLike(p.id);
    if (on) liked.add(p.id); else liked.delete(p.id);
    p.likeCount = Math.max(0, (p.likeCount ?? 0) + (on ? 1 : -1));
    btn.classList.toggle('on', on);
    btn.setAttribute('aria-pressed', String(on));
    btn.setAttribute('aria-label', t('likeN', p.likeCount));
    btn.replaceChildren(icon(on ? 'favorite' : 'heart_outline'), h('span', String(p.likeCount)));
  } catch (e) {
    toast(errorText(e), 'error');
  } finally {
    btn.disabled = false;
  }
}

export async function render(view) {
  setTitle(t('navCommunity'));
  let topic = 'ALL';
  let all = [];
  let last = null;
  let more = false;
  const liked = new Set();
  const feed = h('div', { class: 'feed' }, h('div', { class: 'skeleton', style: 'min-height:180px' }), h('div', { class: 'skeleton', style: 'min-height:180px' }));
  const moreBox = h('div', { class: 'row center', style: 'margin-top:18px' });
  const chips = h('div', { class: 'chips', role: 'group', 'aria-label': t('topics') });

  function drawChips() {
    clear(chips, ['ALL', ...C.TOPICS].map((x) => h('button', { type: 'button', class: 'chip', 'aria-pressed': String(topic === x),
      onclick: () => { topic = x; drawChips(); draw(); } }, x === 'ALL' ? icon('forum') : icon(TOPIC_ICON[x]), x === 'ALL' ? t('all') : t(`topic_${x}`))));
  }

  function draw() {
    const list = all.filter((p) => topic === 'ALL' || p.topic === topic);
    clear(feed, list.length ? list.map((p) => postCard(p, { liked: liked.has(p.id), onLike: (pp, btn) => likeClick(pp, btn, liked) }))
      : h('div', { class: 'card' }, emptyState('forum', t('communityEmpty'), t('communityEmptyBody'), composeButton())));
    clear(moreBox, more ? loadMoreBtn() : null);
  }

  function loadMoreBtn() {
    const b = h('button', { class: 'btn ghost' }, t('olderPosts'));
    b.addEventListener('click', () => busy(b, load));
    return b;
  }

  async function load() {
    try {
      const page = await C.posts({ after: last });
      all = [...all, ...page.list];
      last = page.last;
      more = page.more;
      (await C.likedSet(page.list.map((p) => p.id))).forEach((id) => liked.add(id));
      draw();
    } catch (e) {
      clear(feed, h('div', { class: 'card' }, emptyState('info', t('errLoadCommunity'), errorText(e))));
    }
  }

  function composeButton() {
    return h('button', { class: 'btn primary', onclick: async () => {
      if (!state.user) { go('login?next=community'); return; }
      if (!isMember()) { toast(t('errCommunityRole'), 'error'); return; }
      const id = await postDialog(null);
      if (id) go(`community/${id}`);
    } }, icon('edit'), t('newPost'));
  }

  clear(view,
    h('section', { class: 'section sand', style: 'padding:48px 0' }, h('div', { class: 'wrap spread' },
      h('div', h('span', { class: 'eyebrow' }, icon('forum'), t('communityEyebrow')), h('h1', t('communityPageTitle')),
        h('p', { class: 'muted', style: 'margin-top:8px;max-width:60ch' }, t('communityPageSub'))),
      composeButton())),
    h('div', { class: 'wrap', style: 'padding-top:28px' }, h('div', { class: 'with-side' },
      h('div', h('div', { style: 'margin-bottom:16px' }, chips), feed, moreBox),
      h('aside', { class: 'side stack' },
        h('div', { class: 'card' }, h('h3', t('guidelinesTitle')), h('ul', { class: 'guidelines', style: 'padding-left:18px;margin:10px 0 0' },
          tList('guidelines').map((g) => h('li', g)))),
        h('a', { class: 'card', href: '#/farmers', style: 'text-decoration:none;color:inherit' },
          h('span', { class: 'tone gold' }, icon('agriculture')), h('h3', t('meetFarmers')), h('p', t('meetFarmersSub'))),
        h('div', { class: 'card' }, h('span', { class: 'tone leaf' }, icon('android')), h('h3', t('getTheApp')), h('p', t('communityAppNote')),
          h('a', { class: 'link', href: '#/app', style: 'display:inline-block;margin-top:8px' }, t('appMore')))))));
  drawChips();
  await load();
}
