package com.example.aniprince.data.repo;

import com.example.aniprince.data.Fs;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.google.android.gms.tasks.Task;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Online payment through HitPay (GCash, QR Ph, cards and more on HitPay's own checkout page).
 *
 * <p>The HitPay API key never reaches the phone: the app asks the association's small server
 * (server/ in this repo, on Vercel) to make the payment request, signed in with the buyer's
 * Firebase ID token. HitPay then tells that server when the payment is done, and the server marks
 * the order paid with a payment receipt.
 */
public class HitPayRepository {

    /** What the server answered for "pay this order". */
    public record Checkout(String url, boolean sandbox) {
    }

    /** What the server answered for "start this donation": HitPay's page and the donation it made. */
    public record DonationCheckout(String url, String donationId, boolean sandbox) {
    }

    /** A donation's state after asking HitPay: PENDING or PAID, and its DR- receipt once paid. */
    public record DonationStatus(String status, String receiptNo) {
        public boolean paid() {
            return "PAID".equals(status);
        }
    }

    private final String baseUrl;

    /** @param baseUrl the server's address, e.g. https://aniprince-hitpay.vercel.app */
    public HitPayRepository(String baseUrl) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
    }

    /** Makes (or reuses) the HitPay payment request for this order and returns its checkout page. */
    public Task<Checkout> checkoutUrl(String orderId) {
        return Fs.background(() -> {
            JSONObject r = post("/api/hitpay/create", new JSONObject().put("orderId", orderId));
            return new Checkout(r.getString("url"), "sandbox".equals(r.optString("mode")));
        });
    }

    /** Asks HitPay, through the server, whether the order is paid yet; returns the payment status. */
    public Task<String> check(String orderId) {
        return Fs.background(() -> post("/api/hitpay/check", new JSONObject().put("orderId", orderId))
                .optString("paymentStatus", ""));
    }

    /**
     * Starts a donation to the farmers and returns HitPay's checkout page for it.
     *
     * @param amountCentavos PHP 20 to PHP 50,000 (the server checks)
     * @param message        optional note from the donor, may be empty
     */
    public Task<DonationCheckout> donate(long amountCentavos, String message) {
        return Fs.background(() -> donation(new JSONObject().put("amountCentavos", amountCentavos)
                .put("message", message == null ? "" : message)));
    }

    /** Opens HitPay's page again for a donation that is not paid yet (never makes a second payment). */
    public Task<DonationCheckout> resumeDonation(String donationId) {
        return Fs.background(() -> donation(new JSONObject().put("donationId", donationId)));
    }

    /** Asks HitPay, through the server, whether the donation is paid yet. */
    public Task<DonationStatus> checkDonation(String donationId) {
        return Fs.background(() -> {
            JSONObject r = post("/api/hitpay/donation-check", new JSONObject().put("donationId", donationId));
            return new DonationStatus(r.optString("status", ""), r.isNull("receiptNo") ? null : r.optString("receiptNo", null));
        });
    }

    private DonationCheckout donation(JSONObject body) throws IOException, JSONException {
        JSONObject r = post("/api/hitpay/donate", body);
        return new DonationCheckout(r.getString("url"), r.getString("donationId"), "sandbox".equals(r.optString("mode")));
    }

    private JSONObject post(String path, JSONObject request) throws IOException, JSONException {
        if (!baseUrl.startsWith("https://")) {
            throw new AppException(ErrorCode.PAYMENT_STATE, "Online payment isn't set up yet.");
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            throw new AppException(ErrorCode.UNAUTHENTICATED, "Please sign in again.");
        }
        String token = Fs.await(user.getIdToken(false)).getToken();
        HttpURLConnection c = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + token);
            String appCheck = appCheckToken();
            if (appCheck != null) {
                c.setRequestProperty("X-Firebase-AppCheck", appCheck);
            }
            byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = c.getOutputStream()) {
                out.write(body);
            }
            int status = c.getResponseCode();
            InputStream in = status < 400 ? c.getInputStream() : c.getErrorStream();
            String text = in == null ? "" : read(in);
            JSONObject json;
            try {
                json = text.isEmpty() ? new JSONObject() : new JSONObject(text);
            } catch (JSONException e) {
                json = new JSONObject();
            }
            if (status >= 400) {
                String message = json.optString("error", "");
                if (message.isEmpty()) {
                    // Not our server's answer: wrong hitpay_server_url (404), or the server crashed (500).
                    message = "Online payment is not available right now (server answered HTTP " + status
                            + (status == 404 ? ": check the payment server address" : "") + "). Please try again.";
                }
                throw new AppException(status == 401 ? ErrorCode.UNAUTHENTICATED : ErrorCode.PAYMENT_STATE, message);
            }
            return json;
        } catch (IOException e) {
            throw new AppException(ErrorCode.PAYMENT_STATE, "Couldn't reach the payment server. Check your connection and try again.");
        } finally {
            c.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        try (in) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) {
                buf.write(b, 0, n);
            }
            return buf.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** Proof that this is the real app (Firebase App Check), or null if none could be had. */
    private static String appCheckToken() {
        try {
            return Fs.await(FirebaseAppCheck.getInstance().getAppCheckToken(false)).getToken();
        } catch (Exception e) {
            return null;   // the server decides: it refuses only when APPCHECK_ENFORCE is on
        }
    }
}
