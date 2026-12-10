// Printable receipts and payout slips (spec section 7). The app shows the same numbers.
import { dateTime, orderLines, peso, qtyText, shortDay, percent, PAYMENT_STATUS, FULFILLMENT, PAYMENT_METHOD, units, unitLabel } from '../domain/core.js';
import { escapeHtml as e, printHtml } from './dom.js';
import { store } from '../store.js';

const logo = () => new URL('logo.png', document.baseURI).href;

function header(title, no) {
  const s = store.settings;
  return `<header><img src="${logo()}" alt=""><div><h1>AniPrince Farmers' Association</h1>
    <div class="muted">${e(s.pickupAddress || '')}</div></div>
    <div style="margin-left:auto;text-align:right"><b>${e(title)}</b><br><span class="mono">${e(no ?? '—')}</span></div></header>`;
}

function buyerBlock(o) {
  const addr = o.deliveryAddress;
  const where = o.fulfillment === 'DELIVERY' && addr
    ? [addr.recipientName, addr.phone, addr.street, addr.barangay, addr.municipality, addr.province].filter(Boolean).join(', ')
      + (addr.notes ? ` (${addr.notes})` : '')
    : (o.pickupAddress || store.settings.pickupAddress || 'At the association');
  return `<div class="kv">
    <span>Order no.</span><span>${e(o.orderNo)}</span>
    <span>Date</span><span>${e(dateTime(o.placedAt))}</span>
    <span>Buyer</span><span>${e(o.isBusiness && o.businessName ? `${o.businessName} (${o.buyerName})` : o.buyerName)}</span>
    <span>Phone</span><span>${e(o.buyerPhone ?? '')}</span>
    ${o.courierName ? `<span>Courier</span><span>${e(o.courierName)}${o.courierPhone ? ` · ${e(o.courierPhone)}` : ''}</span>` : ''}
    <span>Fulfillment</span><span>${e(FULFILLMENT[o.fulfillment] ?? '')} — ${e(where)}</span>
    <span>Payment</span><span>${e(PAYMENT_METHOD[o.paymentMethod] ?? o.paymentMethod)} · ${e(PAYMENT_STATUS[o.paymentStatus] ?? '')}</span>
  </div>`;
}

function itemsTable(o) {
  const rows = orderLines(o).map((l) => `<tr><td>${e(l.productName)}<div class="muted">${e(l.farmName ?? '')}${l.packContents ? ` · ${e(l.packContents)}` : ''}</div></td>
    <td class="num">${e(qtyText(l.quantityHundredths, l.unit))}</td><td class="num">${peso(l.unitPriceCentavos)}${l.priceTier === 'BULK' ? ' (bulk)' : ''}</td>
    <td class="num">${peso(l.lineTotalCentavos)}</td></tr>`).join('');
  return `<table><thead><tr><th>Item</th><th class="num">Qty</th><th class="num">Unit price</th><th class="num">Line total</th></tr></thead>
    <tbody>${rows}
    <tr><td colspan="3" class="num">Subtotal</td><td class="num">${peso(o.subtotalCentavos)}</td></tr>
    <tr><td colspan="3" class="num">Delivery fee</td><td class="num">${peso(o.deliveryFeeCentavos)}</td></tr>
    <tr class="total"><td colspan="3" class="num">Total</td><td class="num">${peso(o.totalCentavos)}</td></tr></tbody></table>`;
}

const footer = () => `<footer>Printed ${e(dateTime(new Date()))}. This is a system-generated receipt from AniPrince.</footer>`;

export function printOrderReceipt(o) {
  printHtml(`Order receipt ${o.orderReceiptNo ?? o.orderNo}`,
    header('ORDER RECEIPT', o.orderReceiptNo) + buyerBlock(o) + itemsTable(o) + footer());
}

export function printPaymentReceipt(o) {
  const how = o.paymentMethod === 'HITPAY' ? `HitPay ref. ${o.paymentReference ?? ''}` : 'Cash';
  printHtml(`Payment receipt ${o.paymentReceiptNo}`,
    `${header('PAYMENT RECEIPT', o.paymentReceiptNo)}${buyerBlock(o)}${itemsTable(o)}
    <h2>Payment</h2><div class="kv"><span>Amount paid</span><span><b>${peso(o.totalCentavos)}</b></span>
    <span>Paid by</span><span>${e(how)}</span><span>Date paid</span><span>${e(dateTime(o.paidAt))}</span>
    <span>Confirmed by</span><span>${e(o.paidByName ?? '')}</span><span>Order receipt</span><span>${e(o.orderReceiptNo ?? '')}</span></div>${footer()}`);
}

export function printRefundReceipt(o) {
  printHtml(`Refund receipt ${o.refundReceiptNo}`,
    `${header('REFUND RECEIPT', o.refundReceiptNo)}<div class="kv">
    <span>Order no.</span><span>${e(o.orderNo)}</span><span>Buyer</span><span>${e(o.buyerName)}</span>
    <span>Amount</span><span><b>${peso(o.totalCentavos)}</b></span>
    <span>Method</span><span>${e(PAYMENT_METHOD[o.refundMethod] ?? o.refundMethod)}</span>
    <span>Reference</span><span>${e(o.refundReference)}</span>
    <span>Reason</span><span>${e(o.cancelReason ?? o.rejectReason ?? '')}</span>
    <span>Date</span><span>${e(dateTime(o.refundedAt))}</span>
    <span>Released by</span><span>${e(o.refundedByName ?? '')}</span></div>${footer()}`);
}

export function printPayoutSlip(p) {
  const lines = (p.lines ?? []).map((l) => `<tr><td>${e(l.productName)}</td><td class="num">${units(l.quantityHundredths)} ${e(unitLabel(l.unit, units(l.quantityHundredths)))}</td>
    <td class="num">${peso(l.salesCentavos)}</td><td class="num">${peso(l.shareCentavos)}</td><td class="num">${peso(l.salesCentavos - l.shareCentavos)}</td></tr>`).join('');
  const adj = (p.adjustments ?? []).map((a) => `<tr><td colspan="4">Adjustment: ${e(a.reason)}</td><td class="num">${peso(a.amountCentavos)}</td></tr>`).join('');
  printHtml(`Payout slip ${p.slipNo}`,
    `${header('PAYOUT SLIP', p.slipNo)}<div class="kv">
    <span>Farmer</span><span>${e(p.farmerName)}${p.farmName ? ` — ${e(p.farmName)}` : ''}</span>
    <span>Week covered</span><span>${e(shortDay(p.weekStart))} to ${e(shortDay(p.weekEnd))}</span>
    <span>Method</span><span>${e(PAYMENT_METHOD[p.method] ?? p.method)}</span>
    <span>${p.method === 'CASH' ? 'Received by' : 'GCash reference'}</span><span>${e(p.reference)}</span>
    <span>Released</span><span>${e(dateTime(p.releasedAt))} by ${e(p.releasedByName ?? '')}</span></div>
    <table><thead><tr><th>Product</th><th class="num">Qty sold</th><th class="num">Sales</th><th class="num">Share</th><th class="num">Earnings</th></tr></thead>
    <tbody>${lines}${adj}
    <tr><td colspan="4" class="num">Sales value</td><td class="num">${peso(p.salesValueCentavos)}</td></tr>
    <tr><td colspan="4" class="num">Association share${p.shareRateBps != null ? ` (${percent(p.shareRateBps)})` : ''}</td><td class="num">-${peso(p.shareCentavos)}</td></tr>
    ${p.adjustmentsCentavos ? `<tr><td colspan="4" class="num">Adjustments</td><td class="num">${peso(p.adjustmentsCentavos)}</td></tr>` : ''}
    <tr class="total"><td colspan="4" class="num">Earnings paid</td><td class="num">${peso(p.earningsCentavos)}</td></tr></tbody></table>
    <p class="muted" style="margin-top:20px">Received by: ______________________ &nbsp; Date: ____________</p>${footer()}`);
}
