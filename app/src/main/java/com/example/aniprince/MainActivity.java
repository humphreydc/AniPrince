package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;


import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.repo.AuthRepository;

/** Splash screen. People who are already signed in go straight to their home screen. */
public class MainActivity extends BaseActivity {

    /** The logo shows at least this long; the sign-in check runs during it, not after it. */
    private static final long SPLASH_MIN_MILLIS = 1200;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        long shownAt = android.os.SystemClock.uptimeMillis();
        new AuthRepository().currentUser().addOnCompleteListener(this, t -> {
            AuthUser user = t.isSuccessful() ? t.getResult() : null;
            long wait = Math.max(0, SPLASH_MIN_MILLIS - (android.os.SystemClock.uptimeMillis() - shownAt));
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (isFinishing()) {
                    return;
                }
                if (user != null && user.role() != null) {
                    Navigation.openHome(this, user);
                } else {
                    startActivity(new Intent(MainActivity.this, WelcomeActivity.class));
                    finish();
                    Transitions.fade(MainActivity.this);
                }
            }, wait);
        });
    }
}
