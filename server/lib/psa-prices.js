// Free market prices from the Philippine Statistics Authority (PSA OpenSTAT, a PxWeb API; data is
// CC BY 4.0, credit "Philippine Statistics Authority"). No key and no sign-up.
//
// Two monthly series, both in pesos per kilogram unless the commodity says otherwise:
//  - RETAIL: what buyers pay at public markets (Retail Price Survey, 2018-based). Updated monthly.
//  - FARMGATE: what traders pay farmers at the farm (Farmgate Prices, new series). Updated monthly,
//    published a few months late.
//
// sync() reads the crop tables (cereals, root crops, beans, condiments, vegetables, fruits) for one
// place (PSA_LOCATION: "Philippines", a region such as "Central Luzon", or a province such as
// "Nueva Ecija") and turns each commodity's latest month into a marketPrices document. The pure
// helpers below are tested in test/psa-prices.test.js; the network and Firestore parts are passed in.

export const API_BASE = 'https://openstat.psa.gov.ph/PXWeb/api/v1/en/DB/2M';
export const SOURCE = 'PSA';
export const ID_PREFIX = 'psa-';

const CEREALS = 'GRAINS';
const ROOTS = 'ROOT_CROPS';
const VEG = 'VEGETABLES';
const FRUITS = 'FRUITS';

/** The tables read, with the app Category each one maps to. */
export const TABLES = [
  ['RETAIL', '2018NEW/0042M4ARN01.px', CEREALS],
  ['RETAIL', '2018NEW/0042M4ARN02.px', ROOTS],
  ['RETAIL', '2018NEW/0042M4ARN03.px', VEG],
  ['RETAIL', '2018NEW/0042M4ARN04.px', VEG],
  ['RETAIL', '2018NEW/0042M4ARN05.px', VEG],
  ['RETAIL', '2018NEW/0042M4ARN06.px', VEG],
  ['RETAIL', '2018NEW/0042M4ARN07.px', FRUITS],
  ['FARMGATE', 'NFG/0032M4AFN01.px', CEREALS],
  ['FARMGATE', 'NFG/0032M4AFN02.px', ROOTS],
  ['FARMGATE', 'NFG/0032M4AFN03.px', VEG],
  ['FARMGATE', 'NFG/0032M4AFN04.px', VEG],
  ['FARMGATE', 'NFG/0032M4AFN05.px', VEG],
  ['FARMGATE', 'NFG/0032M4AFN06.px', VEG],
  ['FARMGATE', 'NFG/0032M4AFN07.px', FRUITS],
].map(([kind, path, category]) => ({ kind, path, category }));

const MONTHS = ['january', 'february', 'march', 'april', 'may', 'june', 'july', 'august',
  'september', 'october', 'november', 'december'];

const norm = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();

/** Month number 1-12 from "January", "Jan", "01" or "M01"; null for "Annual" and anything else. */
export function monthOf(text) {
  const t = norm(text);
  const i = MONTHS.findIndex((m) => t === m || (t.length >= 3 && m.startsWith(t)));
  if (i >= 0) return i + 1;
  const n = /^m?(\d{1,2})$/.exec(t.replace(/\s/g, ''));
  return n && +n[1] >= 1 && +n[1] <= 12 ? +n[1] : null;
}

/**
 * Finds the table's variables by their values, not their names (the tables don't all use the same
 * names): the place (it lists the Philippines), the year (four-digit values), the month (it lists
 * January) and the commodity (whatever is left). Returns null when the table has another shape.
 */
export function roles(variables) {
  const texts = (v) => v.valueTexts || v.values || [];
  const place = variables.find((v) => texts(v).some((t) => norm(t) === 'philippines'));
  const year = variables.find((v) => v !== place && texts(v).length > 0 && texts(v).every((t) => /^\d{4}$/.test(String(t).trim())));
  const month = variables.find((v) => v !== place && v !== year && texts(v).some((t) => monthOf(t) === 1));
  const rest = variables.filter((v) => v !== place && v !== year && v !== month);
  if (!place || !year || !month || rest.length !== 1) return null;
  return { place, year, month, commodity: rest[0] };
}

/**
 * The value code of the place to read: an exact match first, then a name that contains it
 * ("Central Luzon" matches "III - Central Luzon" and "Region III (Central Luzon)").
 */
export function placeCode(variable, wanted) {
  const w = norm(wanted || 'Philippines');
  const texts = variable.valueTexts || variable.values;
  let i = texts.findIndex((t) => norm(t) === w);
  if (i < 0) i = texts.findIndex((t) => ` ${norm(t)} `.includes(` ${w} `));
  return i < 0 ? null : { code: variable.values[i], text: String(texts[i]).replace(/^[.\s]+/, '').trim() };
}

/** The JSON query for one place, every commodity, the last two years and every month. */
export function buildQuery(r, place) {
  const texts = r.year.valueTexts || r.year.values;
  const years = r.year.values
    .map((code, i) => ({ code, year: String(texts[i]).trim() }))
    .sort((a, b) => a.year.localeCompare(b.year))
    .slice(-2)
    .map((y) => y.code);
  return {
    query: [
      { code: r.place.code, selection: { filter: 'item', values: [place] } },
      { code: r.commodity.code, selection: { filter: 'all', values: ['*'] } },
      { code: r.year.code, selection: { filter: 'item', values: years } },
      { code: r.month.code, selection: { filter: 'all', values: ['*'] } },
    ],
    response: { format: 'json' },
  };
}

/** Pesos as text ("45.20", "1,234.5") to centavos; null for PSA's "." / ".." / "-" (no data). */
export function centavos(text) {
  const s = String(text ?? '').replace(/,/g, '').trim();
  if (!/^\d+(\.\d+)?$/.test(s)) return null;
  const c = Math.round(parseFloat(s) * 100);
  return c > 0 ? c : null;
}

/** "RICE, WELL-MILLED, 1 KG" -> name "Rice, well-milled", unit KILOGRAM; per-piece items -> PIECE. */
export function cleanName(raw) {
  let name = String(raw || '').replace(/\s+/g, ' ').trim();
  let unit = 'KILOGRAM';
  if (/\b(1 ?pc|per piece|per pc|\bpiece\b)/i.test(name)) unit = 'PIECE';
  else if (/\b(per bundle|bundle)\b/i.test(name)) unit = 'BUNDLE';
  else if (/\b(per dozen|dozen)\b/i.test(name)) unit = 'DOZEN';
  name = name
    .replace(/,?\s*\(?\s*(per\s+)?(1\s*)?(kg|kilogram|pc|piece|bundle|dozen)\s*\)?\s*$/i, '')
    .replace(/[,\s]+$/, '');
  if (name === name.toUpperCase()) {
    name = name.toLowerCase().replace(/^./, (c) => c.toUpperCase());
  }
  return { name, unit };
}

/** Firestore id for one series: psa-retail-rice-well-milled. Same commodity, same document, every month. */
export function docId(kind, name) {
  return `${ID_PREFIX}${kind.toLowerCase()}-${norm(name).replace(/ /g, '-')}`.slice(0, 120);
}

/**
 * Turns a PxWeb "json" answer into the latest price per commodity: { [commodityCode]: { period,
 * centavos, previousPeriod, previousCentavos } }, where period is "YYYY-MM" and previous is the
 * month before the latest one that has a price (any gap allowed).
 */
export function latestByCommodity(r, answer) {
  const columns = (answer.columns || []).filter((c) => c.type !== 'c');
  const at = (code) => columns.findIndex((c) => c.code === code);
  const ci = at(r.commodity.code);
  const yi = at(r.year.code);
  const mi = at(r.month.code);
  if (ci < 0 || yi < 0 || mi < 0) throw new Error('PSA answer has unexpected columns');
  const monthText = (code) => {
    const i = r.month.values.indexOf(code);
    return i < 0 ? code : (r.month.valueTexts || r.month.values)[i];
  };
  const series = {};
  for (const row of answer.data || []) {
    const month = monthOf(monthText(row.key[mi]));
    const c = centavos(row.values && row.values[0]);
    const yearIdx = r.year.values.indexOf(row.key[yi]);
    const year = String((r.year.valueTexts || r.year.values)[yearIdx] ?? row.key[yi]).trim();
    if (!month || c == null || !/^\d{4}$/.test(year)) continue;
    (series[row.key[ci]] ||= []).push({ period: `${year}-${String(month).padStart(2, '0')}`, centavos: c });
  }
  const out = {};
  for (const [code, points] of Object.entries(series)) {
    points.sort((a, b) => a.period.localeCompare(b.period));
    const last = points[points.length - 1];
    const prev = points.length > 1 ? points[points.length - 2] : null;
    out[code] = {
      period: last.period,
      centavos: last.centavos,
      previousPeriod: prev ? prev.period : null,
      previousCentavos: prev ? prev.centavos : null,
    };
  }
  return out;
}

/** The marketPrices documents for one table. */
export function documents(table, r, latest, placeText) {
  const docs = [];
  const texts = r.commodity.valueTexts || r.commodity.values;
  for (const [code, p] of Object.entries(latest)) {
    const raw = texts[r.commodity.values.indexOf(code)] ?? code;
    const { name, unit } = cleanName(raw);
    docs.push({
      id: docId(table.kind, name),
      data: {
        commodity: name,
        category: table.category,
        unit,
        kind: table.kind,
        referencePriceCentavos: p.centavos,
        referenceSource: SOURCE,
        period: p.period,
        previousReferencePriceCentavos: p.previousCentavos,
        previousPeriod: p.previousPeriod,
        location: placeText,
        table: table.path,
      },
    });
  }
  return docs;
}

/**
 * Reads every table and returns { docs, tables: [{ path, ok, count, error }], location }.
 * fetchJson(url, body?) does the HTTP call (GET without body, POST with one).
 */
export async function collect(fetchJson, wantedPlace, { pause = () => Promise.resolve() } = {}) {
  const docs = [];
  const report = [];
  let location = null;
  for (const table of TABLES) {
    try {
      const meta = await fetchJson(`${API_BASE}/${table.path}`);
      const r = roles(meta.variables || []);
      if (!r) throw new Error('table has an unexpected shape');
      const place = placeCode(r.place, wantedPlace);
      if (!place) throw new Error(`no place named "${wantedPlace}" in this table`);
      await pause();
      const answer = await fetchJson(`${API_BASE}/${table.path}`, buildQuery(r, place.code));
      const found = documents(table, r, latestByCommodity(r, answer), place.text);
      docs.push(...found);
      location ||= place.text;
      report.push({ path: table.path, ok: true, count: found.length });
    } catch (e) {
      report.push({ path: table.path, ok: false, error: e && e.message ? e.message : String(e) });
    }
    await pause();
  }
  // Two PSA names can clean to the same id; keep the first.
  const seen = new Set();
  const unique = docs.filter((d) => (seen.has(d.id) ? false : seen.add(d.id)));
  return { docs: unique, tables: report, location };
}

const SAME_KEYS = ['commodity', 'category', 'unit', 'kind', 'referencePriceCentavos', 'referenceSource', 'period',
  'previousReferencePriceCentavos', 'previousPeriod', 'location', 'table'];

/** True when the stored document already says the same, so the write can be skipped. */
export function unchanged(stored, data) {
  return !!stored && SAME_KEYS.every((k) => (stored[k] ?? null) === (data[k] ?? null));
}

/**
 * Which stored PSA documents to delete: ones from a table that was read fine this time but no
 * longer lists them (a commodity dropped, or PSA_LOCATION changed). Tables that failed keep theirs.
 */
export function stale(stored, docs, report) {
  const fresh = new Set(docs.map((d) => d.id));
  const okTables = new Set(report.filter((t) => t.ok).map((t) => t.path));
  return Object.entries(stored)
    .filter(([id, data]) => id.startsWith(ID_PREFIX) && !fresh.has(id) && okTables.has(data.table))
    .map(([id]) => id);
}
