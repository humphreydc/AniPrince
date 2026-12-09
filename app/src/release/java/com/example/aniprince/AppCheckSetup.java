package com.example.aniprince;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/**
 * Release builds: App Check through Google Play Integrity, which vouches that the request comes
 * from the genuine AniPrince app (signed with our key) on a real Android device.
 */
final class AppCheckSetup {
    private AppCheckSetup() {
    }

    static void install(FirebaseAppCheck appCheck) {
        appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance());
    }
}
