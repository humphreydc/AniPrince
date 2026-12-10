// Every string the pages use exists in English and Tagalog, with the same {n} placeholders.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { EN } from '../src/strings/en.js';
import { TL } from '../src/strings/tl.js';

const src = new URL('../src/', import.meta.url);
function files(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? files(new URL(`${e.name}/`, dir))
    : e.name.endsWith('.js') && !dir.pathname.endsWith('/strings/') ? [new URL(e.name, dir)] : []));
}
const code = files(src).map((f) => readFileSync(f, 'utf8')).join('\n');

const holes = (s) => [...s.matchAll(/\{(\d+)\}/g)].map((m) => m[1]).sort().join(',');

test('Tagalog has every English key and no extra ones', () => {
  assert.deepEqual(Object.keys(TL).filter((k) => !(k in EN)), []);
  assert.deepEqual(Object.keys(EN).filter((k) => !(k in TL) && !k.endsWith('_one')), []);
});

test('placeholders and list lengths match between the languages', () => {
  for (const k of Object.keys(EN).filter((x) => !x.endsWith('_one'))) {
    assert.equal(holes(TL[k]), holes(EN[k]), `placeholders of ${k}`);
    assert.equal(TL[k].split('|').length, EN[k].split('|').length, `list length of ${k}`);
  }
});

test('every literal key used in the code exists', () => {
  const used = new Set([...code.matchAll(/\bt(?:List)?\('([A-Za-z0-9_]+)'/g)].map((m) => m[1]));
  // keys picked with a ternary: t(cond ? 'a' : 'b')
  for (const m of code.matchAll(/\bt\(\s*[^()'`]*\?\s*'([A-Za-z0-9_]+)'\s*:\s*'([A-Za-z0-9_]+)'/g)) { used.add(m[1]); used.add(m[2]); }
  // keys from the error map in dom.js
  for (const m of code.matchAll(/'[a-z/-]+':\s*'(err[A-Za-z]+)'/g)) used.add(m[1]);
  const missing = [...used].filter((k) => !(k in EN));
  assert.deepEqual(missing, []);
});

test('keys built from data exist for every value', () => {
  const sets = {
    cat_: ['VEGETABLES', 'FRUITS', 'GRAINS', 'ROOT_CROPS'],
    catBlurb_: ['VEGETABLES', 'FRUITS', 'GRAINS', 'ROOT_CROPS'],
    unit_: ['PACK', 'BUNDLE', 'PIECE', 'TRAY', 'SACK', 'CRATE', 'DOZEN', 'KILOGRAM'],
    units_: ['PACK', 'BUNDLE', 'PIECE', 'TRAY', 'SACK', 'CRATE', 'DOZEN', 'KILOGRAM'],
    status_: ['PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP', 'COMPLETED'],
    pay_: ['UNPAID', 'PAID', 'REFUND_PENDING', 'REFUNDED'],
    role_: ['CUSTOMER', 'BUSINESS_BUYER', 'FARMER', 'COURIER', 'STAFF', 'ADMIN'],
    sort_: ['NEWEST', 'PRICE_LOW', 'PRICE_HIGH', 'NAME'],
    topic_: ['STORY', 'RECIPE', 'TIP', 'QUESTION', 'NEWS'],
    board_: ['CUSTOMER', 'FARMER', 'STAFF'],
    errPost_: ['topic', 'title', 'body'],
    ordersTab_: ['active', 'done', 'closed'],
    ordersEmpty_: ['active', 'done', 'closed'],
    gender_: ['Female', 'Male', 'Nonbinary', 'Prefernottosay'],
  };
  const missing = [];
  for (const [prefix, values] of Object.entries(sets)) for (const v of values) if (!(`${prefix}${v}` in EN)) missing.push(prefix + v);
  for (const k of ['how1', 'how2', 'how3', 'how4', 'helps1', 'helps2', 'helps3', 'helps4', 'helps5', 'appCustomers', 'appFarmers', 'appCouriers',
    'don1', 'don2', 'don3', 'member1', 'member2', 'member3', 'install1', 'install2', 'install3', 'install4']) {
    for (const s of ['Title', 'Body']) if (!(`${k}${s}` in EN)) missing.push(k + s);
  }
  for (let i = 1; i <= 7; i++) for (const s of ['Q', 'A']) if (!(`faq${i}${s}` in EN)) missing.push(`faq${i}${s}`);
  assert.deepEqual(missing, []);
});

test('the cancel reasons match the app (same seven, "Other" last)', () => {
  assert.equal(EN.cancelReasons.split('|').length, 7);
  assert.match(EN.cancelReasons.split('|')[6], /^Other/);
  assert.match(TL.cancelReasons.split('|')[6], /^Iba pa/);
});

test('English singulars keep the plural placeholders, minus the count', () => {
  for (const k of Object.keys(EN).filter((x) => x.endsWith('_one'))) {
    const base = k.slice(0, -4);
    assert.ok(base in EN, `${k} has a plural`);
    assert.equal(holes(EN[k]), holes(EN[base]).split(',').filter((x) => x !== '0').join(','), `placeholders of ${k}`);
  }
});
