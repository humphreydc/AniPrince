// Community board writes, for the rules tests. The customer website (site/src/api/community-core.js
// on the customer-website branch) and the staff website (web/src/api/community-core.js) run this
// same code; keep the three files identical.
//
// me = { uid, name, role }: name must be the person's users/{uid}.fullName, role is how the board
// labels them ('CUSTOMER', 'FARMER' or 'STAFF').
import * as F from 'firebase/firestore';

const { doc, collection, runTransaction, serverTimestamp, setDoc, updateDoc, deleteDoc, addDoc } = F;

export const TOPICS = ['STORY', 'RECIPE', 'TIP', 'QUESTION', 'NEWS'];
export const REPORT_REASONS = ['SPAM', 'RUDE', 'FALSE', 'SELLING', 'OTHER'];
export const LIMITS = { title: 120, titleMin: 3, body: 3000, comment: 1000, details: 300 };

/** Board label for a users/{uid}.role. */
export function boardRole(role) {
  if (role === 'STAFF' || role === 'ADMIN') return 'STAFF';
  return role === 'FARMER' ? 'FARMER' : 'CUSTOMER';
}

function text(v, max) {
  const s = String(v ?? '').replace(/\r\n/g, '\n').trim();
  return s.length > max ? s.slice(0, max) : s;
}

/** Checks and trims a post; throws { field } with a plain message when something is missing. */
export function cleanPost({ topic, title, body }) {
  const t = text(title, LIMITS.title);
  const b = text(body, LIMITS.body);
  if (!TOPICS.includes(topic)) throw Object.assign(new Error('Choose a topic'), { field: 'topic' });
  if (t.length < LIMITS.titleMin) throw Object.assign(new Error('Write a title (at least 3 letters)'), { field: 'title' });
  if (!b) throw Object.assign(new Error('Write something to share'), { field: 'body' });
  return { topic, title: t, body: b };
}

export async function createPost(db, me, post) {
  const ref = doc(collection(db, 'communityPosts'));
  await setDoc(ref, { ...cleanPost(post), authorId: me.uid, authorName: me.name, authorRole: me.role,
    likeCount: 0, commentCount: 0, createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
  return ref.id;
}

export async function editPost(db, postId, post) {
  await updateDoc(doc(db, 'communityPosts', postId), { ...cleanPost(post), updatedAt: serverTimestamp() });
}

export async function deletePost(db, postId) {
  await deleteDoc(doc(db, 'communityPosts', postId));
}

/** Likes or unlikes the post; returns true when it is now liked. */
export async function toggleLike(db, uid, postId) {
  const postRef = doc(db, 'communityPosts', postId);
  const likeRef = doc(db, 'communityPosts', postId, 'likes', uid);
  return runTransaction(db, async (tx) => {
    const post = await tx.get(postRef);
    if (!post.exists()) throw Object.assign(new Error('This post was removed'), { code: 'not-found' });
    const like = await tx.get(likeRef);
    const count = post.data().likeCount ?? 0;
    if (like.exists()) {
      tx.delete(likeRef);
      tx.update(postRef, { likeCount: count - 1 });
      return false;
    }
    tx.set(likeRef, { createdAt: serverTimestamp() });
    tx.update(postRef, { likeCount: count + 1 });
    return true;
  });
}

export async function addComment(db, me, postId, body) {
  const b = text(body, LIMITS.comment);
  if (!b) throw Object.assign(new Error('Write a comment first'), { field: 'body' });
  const postRef = doc(db, 'communityPosts', postId);
  const ref = doc(collection(db, 'communityPosts', postId, 'comments'));
  await runTransaction(db, async (tx) => {
    const post = await tx.get(postRef);
    if (!post.exists()) throw Object.assign(new Error('This post was removed'), { code: 'not-found' });
    tx.set(ref, { authorId: me.uid, authorName: me.name, authorRole: me.role, body: b, createdAt: serverTimestamp() });
    tx.update(postRef, { commentCount: (post.data().commentCount ?? 0) + 1, lastCommentId: ref.id });
  });
  return ref.id;
}

export async function deleteComment(db, postId, commentId) {
  const postRef = doc(db, 'communityPosts', postId);
  const ref = doc(db, 'communityPosts', postId, 'comments', commentId);
  await runTransaction(db, async (tx) => {
    const post = await tx.get(postRef);
    tx.delete(ref);
    if (post.exists()) tx.update(postRef, { commentCount: Math.max(0, (post.data().commentCount ?? 1) - 1), lastCommentId: commentId });
  });
}

export async function report(db, me, { postId, commentId = null, postTitle = null, excerpt = null, reason, details = null }) {
  if (!REPORT_REASONS.includes(reason)) throw Object.assign(new Error('Choose a reason'), { field: 'reason' });
  await addDoc(collection(db, 'communityReports'), {
    postId, commentId, postTitle: postTitle ? text(postTitle, 120) : null, excerpt: excerpt ? text(excerpt, 300) : null,
    reason, details: details ? text(details, LIMITS.details) || null : null,
    reporterId: me.uid, reporterName: me.name ? text(me.name, 100) : null, createdAt: serverTimestamp(),
  });
}
