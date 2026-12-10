package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.repo.AuthRepository;

import java.util.function.Consumer;

/** Keeps the signed-in person for the screens, and sends signed-out people back to Welcome. */
final class Session {

    private static AuthUser user;

    private Session() {
    }

    static void set(AuthUser signedIn) {
        user = signedIn;
    }

    /** Runs {@code then} with the signed-in person, loading them first if the app was restarted. */
    static void require(Activity activity, Consumer<AuthUser> then) {
        if (user != null) {
            then.accept(user);
            return;
        }
        new AuthRepository().currentUser().addOnCompleteListener(activity, t -> {
            AuthUser u = t.isSuccessful() ? t.getResult() : null;
            if (u == null || u.role() == null) {
                toWelcome(activity);
                return;
            }
            user = u;
            BaseActivity.setTagalog(activity, u.role() == com.example.aniprince.data.model.Role.FARMER);
            then.accept(u);
        });
    }

    static void signOut(Activity activity) {
        new AuthRepository().signOut();
        user = null;
        BaseActivity.setTagalog(activity, false);
        toWelcome(activity);
    }

    private static void toWelcome(Activity activity) {
        Intent intent = new Intent(activity, WelcomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
        Transitions.fade(activity);
    }
}
