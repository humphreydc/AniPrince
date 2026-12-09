package com.example.aniprince;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/**
 * Debug builds (Android Studio "Run", emulators): App Check with a debug token. On first launch
 * Logcat prints "Enter this debug secret into the allow list in the Firebase Console": add it under
 * Firebase console > App Check > Apps > AniPrince > Manage debug tokens, once per device/emulator.
 */
final class AppCheckSetup {
    private AppCheckSetup() {
    }

    static void install(FirebaseAppCheck appCheck) {
        appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance());
    }
}
