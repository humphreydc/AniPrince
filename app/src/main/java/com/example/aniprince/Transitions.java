package com.example.aniprince;

import android.app.Activity;

/**
 * One-off screen changes that should not slide. The normal slide in / slide back comes from the
 * theme (Animation.AniPrince.Screen); these swap it for a quick cross-fade.
 */
final class Transitions {

    private Transitions() {
    }

    /** Call right after startActivity() or finish(): bottom-bar tabs, sign-in to home, sign-out. */
    @SuppressWarnings("deprecation")   // overrideActivityTransition (API 34) is sticky, not one-off
    static void fade(Activity a) {
        a.overridePendingTransition(R.anim.screen_fade_in, R.anim.screen_fade_out);
    }
}
