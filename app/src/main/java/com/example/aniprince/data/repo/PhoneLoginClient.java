package com.example.aniprince.data.repo;

import com.example.aniprince.data.Fs;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.google.firebase.appcheck.FirebaseAppCheck;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Mobile number + password login. Firebase itself only signs in by email (or by SMS codes, which
 * need the paid Blaze plan), so the association's server (server/api/auth/phone-login.js, the same
 * Vercel server as HitPay) finds the account by its users/{uid}.phone, checks the password with
 * Firebase, and answers with a Firebase custom token for that account. Call it off the main thread.
 */
final class PhoneLoginClient {

    /** 09171234567, 0917 123 4567, +63 917 123 4567, 639171234567 or 9171234567. */
    private static final Pattern PHONE = Pattern.compile("^(\\+?63|0)?9\\d{9}$");

    private PhoneLoginClient() {
    }

    /** True when the login field holds a mobile number rather than an email. */
    static boolean looksLikePhone(String text) {
        return text != null && PHONE.matcher(text.replaceAll("[\\s\\-().]", "")).matches();
    }

    /** Returns the custom token to sign in with, or throws an AppException with words to show. */
    static String token(String serverUrl, String phone, String password) {
        String base = serverUrl == null ? "" : serverUrl.replaceAll("/+$", "");
        if (!base.startsWith("https://")) {
            throw new AppException(ErrorCode.UNAUTHENTICATED, "Mobile number login isn't set up yet. Log in with your email.");
        }
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(base + "/api/auth/phone-login").openConnection();
            try {
                c.setRequestMethod("POST");
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                String appCheck = appCheckToken();
                if (appCheck != null) {
                    c.setRequestProperty("X-Firebase-AppCheck", appCheck);
                }
                byte[] body = new JSONObject().put("phone", phone).put("password", password)
                        .toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body);
                }
                int status = c.getResponseCode();
                InputStream in = status < 400 ? c.getInputStream() : c.getErrorStream();
                JSONObject json;
                try {
                    String text = in == null ? "" : read(in);
                    json = text.isEmpty() ? new JSONObject() : new JSONObject(text);
                } catch (JSONException e) {
                    json = new JSONObject();
                }
                String token = json.optString("token", "");
                if (status < 400 && !token.isEmpty()) {
                    return token;
                }
                String message = json.optString("error", "");
                if (message.isEmpty()) {
                    message = "Mobile number login isn't available right now (HTTP " + status
                            + "). Log in with your email, or try again later.";
                }
                throw new AppException(status == 403 ? ErrorCode.FORBIDDEN : ErrorCode.UNAUTHENTICATED, message);
            } finally {
                c.disconnect();
            }
        } catch (IOException | JSONException e) {
            throw new AppException(ErrorCode.UNAUTHENTICATED, "No connection. Check your internet and try again.");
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

    private static String appCheckToken() {
        try {
            return Fs.await(FirebaseAppCheck.getInstance().getAppCheckToken(false)).getToken();
        } catch (Exception e) {
            return null;   // the server refuses only when APPCHECK_ENFORCE is on
        }
    }
}
