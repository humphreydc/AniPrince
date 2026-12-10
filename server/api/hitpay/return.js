// GET /api/hitpay/return  HitPay's redirect_url: where the buyer lands after paying (HitPay adds
// ?reference=...&status=...). Shows a short page and opens the AniPrince app again, which then checks
// the payment itself. Nothing here marks anything paid: only the check and the webhook do that.
import { appLinks } from '../../lib/hitpay.js';

const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

export async function GET(request) {
  const params = new URL(request.url).searchParams;
  const links = appLinks(params.get('reference'));
  const android = /android/i.test(request.headers.get('user-agent') || '');
  const open = android ? links.intent : links.app;
  const html = `<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Back to AniPrince</title>
<style>
body{font-family:system-ui,-apple-system,sans-serif;margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#f6f7f4;color:#1f2a1f}
.card{background:#fff;border-radius:16px;box-shadow:0 4px 18px rgba(0,0,0,.08);padding:28px 24px;max-width:360px;margin:16px;text-align:center}
h1{font-size:20px;margin:0 0 8px}p{margin:0 0 20px;color:#5b665b;line-height:1.45}
a.btn{display:block;background:#2e7d32;color:#fff;text-decoration:none;font-weight:600;padding:14px;border-radius:12px}
small{display:block;margin-top:14px;color:#7a847a}
</style></head><body><div class="card">
<h1>Returning to AniPrince</h1>
<p>Thank you! The app will confirm your payment.<br>Salamat! Kukumpirmahin ng app ang bayad mo.</p>
<a class="btn" id="open" href="${esc(open)}">Open AniPrince / Buksan ang AniPrince</a>
<small>If the app doesn't open, switch back to it yourself.<br>Kung hindi bumukas, bumalik na lang sa app.</small>
</div>
<script>setTimeout(function(){location.href=document.getElementById('open').href;},300);</script>
</body></html>`;
  return new Response(html, { headers: { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store' } });
}
