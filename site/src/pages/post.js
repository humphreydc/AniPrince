// One community post with its comments (live), likes, edit/delete for the author, delete for
// staff, and reporting.
import { h, clear, icon, toast, busy, errorText, confirmBox, banner } from '../dom.js';
import { t } from '../i18n.js';
import { state, isMember } from '../store.js';
import { go } from '../nav.js';
import { dateTimeText, initials } from '../format.js';
import { emptyState, setTitle } from '../ui.js';
import * as C from '../api/community.js';
import { authorLine, TOPIC_ICON, postDialog, reportDialog, likeClick, AVATAR_TONE, commentsText } from './community.js';

export async function render(view, { params }) {
  const id = params.id;
  const liked = await C.likedSet([id]).catch(() => new Set());
  const postBox = h('div');
  const comments = h('div', { class: 'card rows' }, h('p', { class: 'muted' }, t('loading')));
  const composer = h('div');
  let post = null;

  clear(view, h('div', { class: 'wrap narrow', style: 'padding-top:28px' },
    h('nav', { class: 'crumbs', 'aria-label': t('breadcrumb') }, h('a', { href: '#/community' }, t('navCommunity')), icon('chevron_right'), h('span', t('post'))),
    postBox,
    h('h2', { style: 'margin:30px 0 14px;font-size:22px' }, t('comments')),
    composer, comments));

  const staff = ['STAFF', 'ADMIN'].includes(state.profile?.role);
  const mine = (x) => state.user && x.authorId === state.user.uid;

  function drawPost() {
    if (!post) {
      clear(postBox, h('div', { class: 'card' }, emptyState('forum', t('postGone'), t('postGoneBody'), h('a', { class: 'btn primary', href: '#/community' }, t('navCommunity')))));
      clear(composer);
      return;
    }
    setTitle(post.title);
    const like = h('button', { type: 'button', class: `react${liked.has(id) ? ' on' : ''}`, 'aria-pressed': String(liked.has(id)), 'aria-label': t('likeN', post.likeCount ?? 0) },
      icon(liked.has(id) ? 'favorite' : 'heart_outline'), h('span', String(post.likeCount ?? 0)));
    like.addEventListener('click', () => likeClick(post, like, liked));
    const actions = [];
    if (mine(post)) {
      actions.push(h('button', { class: 'react', onclick: () => postDialog(post) }, icon('edit'), t('edit')));
    }
    if (mine(post) || staff) {
      actions.push(h('button', { class: 'react', onclick: async () => {
        if (!(await confirmBox(t('deletePostQ'), t('deletePostBody'), { yes: t('delete'), danger: true }))) return;
        try { await C.deletePost(id); toast(t('postDeleted')); go('community'); } catch (e) { toast(errorText(e), 'error'); }
      } }, icon('delete'), t('delete')));
    }
    if (state.user && !mine(post) && isMember()) {
      actions.push(h('button', { class: 'react', style: 'margin-left:auto', onclick: () => reportDialog(post) }, icon('flag'), t('report')));
    }
    clear(postBox, h('article', { class: 'card pad-lg post' },
      authorLine(post),
      h('span', { class: 'topic' }, icon(TOPIC_ICON[post.topic] ?? 'forum'), t(`topic_${post.topic}`)),
      h('h1', { style: 'font-size:30px;margin:8px 0 14px' }, post.title),
      h('p', { class: 'post-body' }, post.body),
      post.updatedAt && post.createdAt && post.updatedAt.toMillis?.() - post.createdAt.toMillis?.() > 60000
        ? h('p', { class: 'muted small', style: 'margin-top:10px' }, t('editedOn', dateTimeText(post.updatedAt))) : null,
      h('div', { class: 'post-foot' }, like, h('span', { class: 'react', style: 'cursor:default' }, icon('comment'), commentsText(post.commentCount)), actions)));
  }

  function drawComposer() {
    if (!post) return;
    if (!state.user) {
      clear(composer, h('div', { class: 'banner info', style: 'margin-bottom:14px' }, t('signInToComment'), ' ', h('a', { href: `#/login?next=${encodeURIComponent(`community/${id}`)}` }, t('signIn'))));
      return;
    }
    if (!isMember()) { clear(composer, h('div', { class: 'banner info', style: 'margin-bottom:14px' }, t('errCommunityRole'))); return; }
    const body = h('textarea', { maxlength: C.LIMITS.comment, rows: 3, class: 'input', placeholder: t('commentHint'), 'aria-label': t('writeComment') });
    const msg = h('div', { class: 'hidden' });
    const send = h('button', { type: 'submit', class: 'btn primary sm' }, t('postComment'));
    clear(composer, h('form', { class: 'card stack', style: 'margin-bottom:14px', onsubmit: (e) => {
      e.preventDefault();
      busy(send, async () => {
        if (!body.value.trim()) { banner(msg, 'error', t('errPost_body')); return; }
        try {
          await C.addComment(id, body.value);
          body.value = '';
          banner(msg, null, '');
        } catch (err) {
          banner(msg, 'error', errorText(err));
        }
      });
    } }, h('div', { class: 'comment' }, h('span', { class: `avatar ${AVATAR_TONE[C.myRole()] ?? ''}` }, initials(state.profile.fullName)), h('div', { class: 'comment-body' }, body)),
    msg, h('div', { class: 'actions', style: 'margin:0' }, send)));
  }

  function drawComments(list) {
    if (!list.length) { clear(comments, h('p', { class: 'muted' }, t('noComments'))); return; }
    clear(comments, list.map((c) => h('div', { class: 'comment' },
      h('span', { class: `avatar ${AVATAR_TONE[c.authorRole] ?? ''}` }, initials(c.authorName)),
      h('div', { class: 'comment-body' },
        h('div', { class: 'spread' }, h('div', h('b', c.authorName), h('span', { class: `role-tag ${c.authorRole}` }, t(`board_${c.authorRole}`))),
          h('span', { class: 'muted small' }, dateTimeText(c.createdAt))),
        h('p', c.body),
        h('div', { class: 'row', style: 'gap:2px;margin-top:2px' },
          mine(c) || staff ? h('button', { class: 'react', onclick: async () => {
            if (!(await confirmBox(t('deleteCommentQ'), c.body.slice(0, 140), { yes: t('delete'), danger: true }))) return;
            try { await C.deleteComment(id, c.id); toast(t('commentDeleted')); } catch (e) { toast(errorText(e), 'error'); }
          } }, icon('delete'), t('delete')) : null,
          state.user && !mine(c) && isMember() && post ? h('button', { class: 'react', onclick: () => reportDialog(post, c) }, icon('flag'), t('report')) : null)))));
  }

  const stopPost = C.watchPost(id, (p) => {
    const firstLoad = post === null;
    post = p;
    drawPost();
    if (firstLoad) drawComposer();
  }, (e) => clear(postBox, h('div', { class: 'card' }, emptyState('info', t('errLoadCommunity'), errorText(e)))));
  const stopComments = C.watchComments(id, drawComments, () => clear(comments, h('p', { class: 'muted' }, t('errLoadCommunity'))));
  return () => { stopPost(); stopComments(); };
}
