package com.example.aniprince;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;

/**
 * App-wide setup. Every screen lets go of the keyboard and the text cursor when you leave it, so a
 * search box (or any field) doesn't keep its keyboard up or its cursor blinking on the screen you
 * left and come back to.
 *
 * <p>It also turns on Firebase App Check before any Firebase call, so Firestore, Storage, Auth and
 * the payment server can tell the real AniPrince app from a script that copied the public Firebase
 * config. Release builds prove themselves with Google Play Integrity, debug builds with a debug
 * token (see {@code AppCheckSetup} in src/debug and src/release, and FIREBASE_SETUP.md).
 */
public class AniPrinceApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        FirebaseApp.initializeApp(this);
        AppCheckSetup.install(FirebaseAppCheck.getInstance());
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityPaused(@NonNull Activity activity) {
                Ui.dropFocus(activity);
            }

            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
            }
        });
    }
}
