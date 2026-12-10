// POST /api/auth/phone-login  { phone, password }  (no sign-in needed; App Check token if the app has one)
// Answers { token }: a Firebase custom token the app signs in with. See lib/phone-login.js.
import { auth, db, SetupError } from '../../lib/firebase.js';
import { handle, HttpError, json, requireApp, preflight } from '../../lib/payments.js';
import { checkPassword, phoneLogin } from '../../lib/phone-login.js';

const deps = {
  async findUsers(variants) {
    const snap = await db().collection('users').where('phone', 'in', variants).limit(10).get();
    return snap.docs.map((d) => ({ uid: d.id, active: d.get('active') }));
  },
  async emailOf(uid) {
    try {
      return (await auth().getUser(uid)).email || null;
    } catch (e) {
      return null;   // profile with no login account
    }
  },
  checkPassword: (email, password) => checkPassword(email, password),
  createToken: (uid) => auth().createCustomToken(uid),
};

export const OPTIONS = preflight;

export async function POST(request) {
  return handle(async () => {
    await requireApp(request);
    let body;
    try {
      body = await request.json();
    } catch (e) {
      throw new HttpError(400, 'Enter your mobile number and password.');
    }
    try {
      return json(200, await phoneLogin(body, deps));
    } catch (e) {
      if (e instanceof SetupError) {
        console.error(e.message);
        return json(503, { error: "Mobile number login isn't set up yet. Log in with your email for now." });
      }
      throw e;
    }
  });
}
