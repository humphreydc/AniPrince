package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.repo.AuthRepository;

/** Splash screen. People who are already signed in go straight to their home screen. */
public class MainActivity extends AppCompatActivity {

    private static final int SPLASH_SCREEN_TIME_OUT = 2000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        new Handler(Looper.getMainLooper()).postDelayed(() ->
                new AuthRepository().currentUser().addOnCompleteListener(this, t -> {
                    AuthUser user = t.isSuccessful() ? t.getResult() : null;
                    if (user != null && user.role() != null) {
                        Navigation.openHome(this, user);
                    } else {
                        startActivity(new Intent(MainActivity.this, WelcomeActivity.class));
                        finish();
                        Transitions.fade(MainActivity.this);
                    }
                }), SPLASH_SCREEN_TIME_OUT);
    }
}
