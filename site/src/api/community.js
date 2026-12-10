// Community board reads, and the writes from community-core.js (shared with the rules tests)
// bound to this site's Firestore and signed-in person.
import * as F from 'firebase/firestore';
import { db } from '../firebase.js';
import { state, isMember } from '../store.js';
import * as core from './community-core.js';
import { userError } from '../dom.js';
import { t } from '../i18n.js';

export const { TOPICS, REPORT_REASONS, LIMITS, cleanPost } = core;

function me() {
  if (!state.user || !state.profile) throw userError(t('errSignIn'));
  if (!isMember()) throw userError(state.profile.active === false ? t('errDeactivated') : t('errCommunityRole'));
  return { uid: state.user.uid, name: state.profile.fullName, role: core.boardRole(state.profile.role) };
}

/** Newest posts first, a page at a time (orderBy only, so no composite index is needed). */
export async function posts({ after = null, size = 20 } = {}) {
  const parts = [F.collection(db, 'communityPosts'), F.orderBy('createdAt', 'desc')];
  if (after) parts.push(F.startAfter(after));
  parts.push(F.limit(size));
  const snap = await F.getDocs(F.query(...parts));
  return { list: snap.docs.map((d) => ({ id: d.id, ...d.data() })), last: snap.docs[snap.docs.length - 1] ?? null, more: snap.size === size };
}

export function watchPost(id, cb, onError) {
  return F.onSnapshot(F.doc(db, 'communityPosts', id), (s) => cb(s.exists() ? { id: s.id, ...s.data() } : null), onError);
}

export function watchComments(id, cb, onError) {
  return F.onSnapshot(F.query(F.collection(db, 'communityPosts', id, 'comments'), F.orderBy('createdAt', 'asc'), F.limit(300)),
    (s) => cb(s.docs.map((d) => ({ id: d.id, ...d.data() }))), onError);
}

/** Which of these posts the signed-in person liked. */
export async function likedSet(ids) {
  const out = new Set();
  if (!state.user) return out;
  await Promise.all(ids.map(async (id) => {
    try {
      if ((await F.getDoc(F.doc(db, 'communityPosts', id, 'likes', state.user.uid))).exists()) out.add(id);
    } catch {
      // not fatal
    }
  }));
  return out;
}

export const createPost = (post) => core.createPost(db, me(), post);
export const editPost = (id, post) => { me(); return core.editPost(db, id, post); };
export const deletePost = (id) => core.deletePost(db, id);
export const toggleLike = (id) => core.toggleLike(db, me().uid, id);
export const addComment = (id, body) => core.addComment(db, me(), id, body);
export const deleteComment = (postId, commentId) => core.deleteComment(db, postId, commentId);
export const report = (r) => core.report(db, me(), r);
export const myRole = () => (state.profile ? core.boardRole(state.profile.role) : null);
