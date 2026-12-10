// GET /api/prices/sync  Copies the latest PSA market prices (retail and farmgate) into marketPrices,
// which farmers see in the app under Market prices. Run by the Vercel cron in vercel.json every
// Monday; Vercel sends "Authorization: Bearer <CRON_SECRET>". Run it by hand from the Vercel
// dashboard (Settings > Cron Jobs > Run) or with curl and the same header.
//
// Settings on Vercel: CRON_SECRET (required, any long random text) and PSA_LOCATION (optional:
// "Philippines" by default, or a region such as "Central Luzon", or a province such as "Nueva Ecija").
// Uses the same FIREBASE_SERVICE_ACCOUNT as the rest of the server. See lib/psa-prices.js.
import { db, FieldValue, SetupError } from '../../lib/firebase.js';
import { collect, stale, unchanged, ID_PREFIX } from '../../lib/psa-prices.js';

async function fetchJson(url, body) {
  const res = await fetch(url, body
    ? { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }
    : { headers: { Accept: 'application/json' } });
  const text = await res.text();
  if (!res.ok) throw new Error(`PSA HTTP ${res.status}: ${text.slice(0, 200)}`);
  // PxWeb sometimes starts its JSON with a byte-order mark.
  return JSON.parse(text.replace(/^﻿/, ''));
}

// PxWeb allows about 30 calls per 10 seconds; 28 calls with a short pause stays well under it.
const pause = () => new Promise((r) => setTimeout(r, 400));

export async function GET(request) {
  const secret = (process.env.CRON_SECRET || '').trim();
  if (!secret) {
    return Response.json({ error: 'CRON_SECRET is not set on the server' }, { status: 503 });
  }
  if (request.headers.get('authorization') !== `Bearer ${secret}`) {
    return Response.json({ error: 'Not allowed' }, { status: 401 });
  }
  const wanted = (process.env.PSA_LOCATION || 'Philippines').trim();
  try {
    const { docs, tables, location } = await collect(fetchJson, wanted, { pause });
    if (docs.length === 0) {
      console.error('PSA price sync got nothing', JSON.stringify(tables));
      return Response.json({ ok: false, location: wanted, written: 0, tables }, { status: 502 });
    }
    const col = db().collection('marketPrices');
    const snap = await col.get();
    const stored = {};
    snap.docs.filter((d) => d.id.startsWith(ID_PREFIX)).forEach((d) => { stored[d.id] = d.data(); });

    let batch = db().batch();
    let inBatch = 0;
    const flush = async () => {
      if (inBatch) await batch.commit();
      batch = db().batch();
      inBatch = 0;
    };
    let written = 0;
    for (const d of docs) {
      if (unchanged(stored[d.id], d.data)) continue;
      batch.set(col.doc(d.id), { ...d.data, syncedAt: FieldValue.serverTimestamp() }, { merge: true });
      written++;
      if (++inBatch === 400) await flush();
    }
    const removed = stale(stored, docs, tables);
    for (const id of removed) {
      batch.delete(col.doc(id));
      if (++inBatch === 400) await flush();
    }
    await flush();
    const failed = tables.filter((t) => !t.ok);
    if (failed.length) console.error('PSA tables that failed', JSON.stringify(failed));
    return Response.json({ ok: true, location, prices: docs.length, written, removed: removed.length, tables });
  } catch (e) {
    if (e instanceof SetupError) {
      return Response.json({ error: e.message }, { status: 503 });
    }
    console.error(e);
    return Response.json({ error: e && e.message ? e.message : String(e) }, { status: 500 });
  }
}
