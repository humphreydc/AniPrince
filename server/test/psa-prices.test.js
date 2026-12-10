import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildQuery, centavos, cleanName, collect, docId, latestByCommodity, monthOf, placeCode, roles, stale, TABLES, unchanged,
} from '../lib/psa-prices.js';

// Shaped like PSA OpenSTAT's PxWeb metadata (GET on a table).
const meta = {
  title: 'Fruit Vegetables: Retail Prices of Agricultural Commodities by Geolocation, Commodity, Year and Period',
  variables: [
    { code: 'Geolocation', text: 'Geolocation', values: ['0', '1', '2', '3'], valueTexts: ['Philippines', 'NCR - National Capital Region', 'III - Central Luzon', '..Nueva Ecija'] },
    { code: 'Commodity', text: 'Commodity', values: ['0', '1', '2'], valueTexts: ['AMPALAYA, 1 KG', 'TOMATO, 1 KG', 'EGGPLANT, 1 KG'] },
    { code: 'Year', text: 'Year', values: ['0', '1', '2'], valueTexts: ['2026', '2025', '2024'], time: true },
    { code: 'Period', text: 'Period', values: ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12'],
      valueTexts: ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December', 'Annual'] },
  ],
};

// Shaped like a PxWeb "json" answer to the query.
const answer = {
  columns: [
    { code: 'Geolocation', text: 'Geolocation', type: 'd' },
    { code: 'Commodity', text: 'Commodity', type: 'd' },
    { code: 'Year', text: 'Year', type: 't' },
    { code: 'Period', text: 'Period', type: 'd' },
  ],
  data: [
    { key: ['2', '0', '0', '8'], values: ['120.50'] },
    { key: ['2', '0', '0', '9'], values: ['132.25'] },
    { key: ['2', '0', '0', '10'], values: ['..'] },
    { key: ['2', '0', '0', '12'], values: ['110.00'] },
    { key: ['2', '1', '1', '11'], values: ['60.00'] },
    { key: ['2', '1', '0', '0'], values: ['65.10'] },
    { key: ['2', '2', '0', '0'], values: ['.'] },
  ],
};

test('finds place, commodity, year and month by their values', () => {
  const r = roles(meta.variables);
  assert.equal(r.place.code, 'Geolocation');
  assert.equal(r.commodity.code, 'Commodity');
  assert.equal(r.year.code, 'Year');
  assert.equal(r.month.code, 'Period');
  assert.equal(roles(meta.variables.slice(1)), null);
});

test('place: exact name first, then part of a name', () => {
  const r = roles(meta.variables);
  assert.deepEqual(placeCode(r.place, 'Philippines'), { code: '0', text: 'Philippines' });
  assert.deepEqual(placeCode(r.place, undefined), { code: '0', text: 'Philippines' });
  assert.deepEqual(placeCode(r.place, 'central luzon'), { code: '2', text: 'III - Central Luzon' });
  assert.deepEqual(placeCode(r.place, 'Nueva Ecija'), { code: '3', text: 'Nueva Ecija' });
  assert.equal(placeCode(r.place, 'Luzon City'), null);
});

test('query asks for one place, all commodities, the last two years', () => {
  const q = buildQuery(roles(meta.variables), '2');
  assert.deepEqual(q.query[0].selection.values, ['2']);
  assert.deepEqual(q.query[2].selection.values, ['1', '0']);
  assert.equal(q.response.format, 'json');
});

test('months, prices and names', () => {
  assert.equal(monthOf('January'), 1);
  assert.equal(monthOf('Dec'), 12);
  assert.equal(monthOf('M07'), 7);
  assert.equal(monthOf('Annual'), null);
  assert.equal(centavos('45.2'), 4520);
  assert.equal(centavos('1,234.56'), 123456);
  for (const s of ['.', '..', '-', '', null, '0']) assert.equal(centavos(s), null, String(s));
  assert.deepEqual(cleanName('RICE, WELL-MILLED, 1 KG'), { name: 'Rice, well-milled', unit: 'KILOGRAM' });
  assert.deepEqual(cleanName('Sitao [Stringbeans]'), { name: 'Sitao [Stringbeans]', unit: 'KILOGRAM' });
  assert.deepEqual(cleanName('PINEAPPLE, 1 PC'), { name: 'Pineapple', unit: 'PIECE' });
  assert.deepEqual(cleanName('Pechay Native (per bundle)'), { name: 'Pechay Native', unit: 'BUNDLE' });
  assert.equal(docId('RETAIL', 'Rice, well-milled'), 'psa-retail-rice-well-milled');
});

test('latest month per commodity, with the month before it, skipping blanks and Annual', () => {
  const latest = latestByCommodity(roles(meta.variables), answer);
  assert.deepEqual(latest['0'], { period: '2026-10', centavos: 13225, previousPeriod: '2026-09', previousCentavos: 12050 });
  assert.deepEqual(latest['1'], { period: '2026-01', centavos: 6510, previousPeriod: '2025-12', previousCentavos: 6000 });
  assert.equal(latest['2'], undefined);
});

test('collect builds documents and reports failed tables without stopping', async () => {
  const calls = [];
  const fetchJson = async (url, body) => {
    calls.push([url, !!body]);
    if (url.includes('0042M4ARN02')) throw new Error('PSA HTTP 503');
    return body ? answer : meta;
  };
  const { docs, tables, location } = await collect(fetchJson, 'Central Luzon');
  assert.equal(location, 'III - Central Luzon');
  assert.equal(tables.length, TABLES.length);
  assert.equal(tables.filter((t) => !t.ok).length, 1);
  const ampalaya = docs.find((d) => d.id === 'psa-retail-ampalaya');
  assert.equal(ampalaya.data.referencePriceCentavos, 13225);
  assert.equal(ampalaya.data.kind, 'RETAIL');
  assert.equal(ampalaya.data.category, 'GRAINS');
  assert.equal(ampalaya.data.location, 'III - Central Luzon');
  assert.ok(docs.find((d) => d.id === 'psa-farmgate-tomato'));
  // Every table gives the same three names here, so ids repeat and only the first is kept.
  assert.equal(new Set(docs.map((d) => d.id)).size, docs.length);
  assert.ok(calls.every(([u]) => u.startsWith('https://openstat.psa.gov.ph/PXWeb/api/v1/en/DB/2M/')));
});

test('skip unchanged writes; delete only stale docs from tables read fine', () => {
  const data = { commodity: 'Tomato', referencePriceCentavos: 6000, table: 'a' };
  assert.ok(unchanged({ ...data, syncedAt: 'x' }, data));
  assert.ok(!unchanged({ ...data, referencePriceCentavos: 6100 }, data));
  assert.ok(!unchanged(undefined, data));
  const stored = {
    'psa-retail-tomato': { table: 'a' },
    'psa-retail-old': { table: 'a' },
    'psa-retail-kept': { table: 'b' },
    'coop-rice': { table: 'a' },
  };
  const report = [{ path: 'a', ok: true }, { path: 'b', ok: false }];
  assert.deepEqual(stale(stored, [{ id: 'psa-retail-tomato' }], report), ['psa-retail-old']);
});
