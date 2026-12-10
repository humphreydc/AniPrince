package com.example.aniprince.data;

import com.example.aniprince.data.error.AppException;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Collection names and threading helpers. Repository methods run on a background thread and are
 * written as plain sequential code with {@link #await}; screens get a {@link Task} back and attach
 * listeners, which Firebase runs on the main thread.
 */
public final class Fs {

    public static final String USERS = "users";
    public static final String ADDRESSES = "addresses";
    public static final String PRODUCTS = "products";
    public static final String HARVESTS = "harvests";
    public static final String CARTS = "carts";
    public static final String CART_ITEMS = "items";
    public static final String ORDERS = "orders";
    public static final String TRANSACTIONS = "transactions";
    public static final String MOVEMENTS = "stockMovements";
    public static final String NOTIFICATIONS = "notifications";
    public static final String SALES = "farmerSales";
    public static final String PAYOUTS = "payouts";
    public static final String MARKET_PRICES = "marketPrices";
    public static final String HARVEST_NOTICES = "harvestNotices";
    public static final String SETTINGS = "settings";
    public static final String COUNTERS = "counters";
    public static final String DONATIONS = "donations";
    public static final String REVIEWS = "reviews";

    private static final ExecutorService IO = Executors.newCachedThreadPool();

    private Fs() {
    }

    /** Runs repository work off the main thread. */
    public static <T> Task<T> background(Callable<T> work) {
        return Tasks.call(IO, work);
    }

    /**
     * Blocks the background thread until the task finishes. A rule broken inside a transaction comes
     * back wrapped; this unwraps it so callers see the original AppException.
     */
    public static <T> T await(Task<T> task) {
        try {
            return Tasks.await(task);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Firestore", e);
        } catch (ExecutionException e) {
            for (Throwable c = e; c != null; c = c.getCause()) {
                if (c instanceof AppException app) {
                    throw app;
                }
            }
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException(cause.getMessage(), cause);
        }
    }

    /** A message fit to show the person for a failed task. */
    /**
     * Photo upload problems, worded so the person (or the co-op admin) knows what to fix. The code at
     * the end helps when they report it.
     */
    private static String storageMessage(com.google.firebase.storage.StorageException e) {
        int code = e.getErrorCode();
        String text = switch (code) {
            case com.google.firebase.storage.StorageException.ERROR_BUCKET_NOT_FOUND,
                 com.google.firebase.storage.StorageException.ERROR_PROJECT_NOT_FOUND ->
                    "Photo storage is not set up yet. Ask the co-op admin to turn on Firebase Storage.";
            case com.google.firebase.storage.StorageException.ERROR_NOT_AUTHORIZED ->
                    "The photo could not be saved: storage refused it. Ask the co-op admin to publish the storage rules.";
            case com.google.firebase.storage.StorageException.ERROR_NOT_AUTHENTICATED ->
                    "Sign in again, then try the photo once more.";
            case com.google.firebase.storage.StorageException.ERROR_QUOTA_EXCEEDED ->
                    "Photo storage is full or not on a paid plan. Ask the co-op admin.";
            case com.google.firebase.storage.StorageException.ERROR_RETRY_LIMIT_EXCEEDED ->
                    "No connection. Check your internet and try again.";
            default -> "The photo could not be uploaded.";
        };
        return text + " (storage " + code + "/" + e.getHttpResultCode() + ")";
    }

    public static String message(Exception e) {
        for (Throwable c = e; c != null; c = c.getCause()) {
            if (c instanceof AppException app) {
                return app.getMessage();
            }
            if (c instanceof FirebaseAuthException ae) {
                return authMessage(ae.getErrorCode());
            }
            if (c instanceof FirebaseNetworkException) {
                return "No connection. Check your internet and try again.";
            }
            if (c instanceof FirebaseTooManyRequestsException) {
                return "Too many tries. Wait a few minutes, then try again.";
            }
            if (c instanceof com.google.firebase.storage.StorageException se) {
                return storageMessage(se);
            }
            if (c instanceof java.io.IOException io && io.getMessage() != null
                    && !(c instanceof java.net.SocketException)) {
                return io.getMessage();   // e.g. "That file is not a picture" from PhotoResize
            }
            if (c instanceof FirebaseFirestoreException fe) {
                return switch (fe.getCode()) {
                    case PERMISSION_DENIED -> "That change is not allowed. Refresh and try again.";
                    case UNAVAILABLE -> "No connection. Check your internet and try again.";
                    case ABORTED -> "Someone else changed this at the same time. Try again.";
                    default -> "Something went wrong (" + fe.getCode() + ").";
                };
            }
        }
        return "Something went wrong. Try again.";
    }

    /** Plain words for Firebase Auth error codes (login, sign-up, Google, password reset). */
    private static String authMessage(String code) {
        if (code == null) {
            return "Something went wrong. Try again.";
        }
        return switch (code) {
            case "ERROR_INVALID_EMAIL" -> "That email doesn't look right. Check it and try again.";
            case "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND",
                    "ERROR_INVALID_LOGIN_CREDENTIALS" ->
                    "Wrong email or password. Try again, or tap Forgot password.";
            case "ERROR_USER_DISABLED" -> "This account is turned off. Contact the association.";
            case "ERROR_EMAIL_ALREADY_IN_USE" ->
                    "An account already uses this email. Log in instead, or tap Forgot password.";
            case "ERROR_WEAK_PASSWORD" -> "Choose a stronger password with at least 8 characters.";
            case "ERROR_TOO_MANY_REQUESTS" -> "Too many tries. Wait a few minutes, then try again.";
            case "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL", "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
                    "This email already has an AniPrince account. Log in with your email and password.";
            case "ERROR_OPERATION_NOT_ALLOWED" ->
                    "This sign-in method isn't turned on yet. Use your email and password.";
            case "ERROR_NETWORK_REQUEST_FAILED" -> "No connection. Check your internet and try again.";
            default -> "Something went wrong (" + code + "). Try again.";
        };
    }

    /** Trims text and caps its length; returns null for blank input. */
    public static String clean(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.isEmpty()) {
            return null;
        }
        if (t.length() > maxLength) {
            throw AppException.invalid("Text is longer than " + maxLength + " characters");
        }
        return t;
    }

    public static String required(String text, int maxLength, String field) {
        String t = clean(text, maxLength);
        if (t == null) {
            throw AppException.invalid(field + " is required");
        }
        return t;
    }
}
