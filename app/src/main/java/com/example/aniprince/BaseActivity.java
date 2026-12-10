package com.example.aniprince;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * Parent of every screen. Applies the text size the person picked in Profile > Settings on top of
 * the phone's own font size, so farmers who want bigger text get it everywhere in the app.
 * It also applies the language: English (res/values) or Tagalog (res/values-tl). Anyone can pick
 * one in Profile > Settings > Language; until they do, farmers get Tagalog and everyone else
 * English. The pick is kept on this phone, like the text size. Strings missing from values-tl
 * fall back to English.
 */
public abstract class BaseActivity extends AppCompatActivity {

    private static final String PREFS = "ui";
    private static final String KEY_TEXT_SCALE = "textScale";
    /** Role default (true for farmers), set at sign-in. Used only when no language was picked. */
    private static final String KEY_TAGALOG = "tagalog";
    /** The language picked in Settings: "en" or "tl". Missing means "use the role default". */
    private static final String KEY_LANGUAGE = "language";
    static final String LANG_ENGLISH = "en";
    static final String LANG_TAGALOG = "tl";
    private static final Locale TAGALOG = new Locale("tl", "PH");

    /** Choices offered in Settings, with the scale each one applies. */
    static final float[] TEXT_SCALES = {1.0f, 1.15f, 1.3f};

    static float textScale(Context c) {
        return prefs(c).getFloat(KEY_TEXT_SCALE, 1.0f);
    }

    static void setTextScale(Context c, float scale) {
        prefs(c).edit().putFloat(KEY_TEXT_SCALE, scale).apply();
    }

    /**
     * Role default language, remembered across restarts so the first screen after launch is right.
     * A language picked in Settings wins over it.
     */
    static void setTagalog(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_TAGALOG, on).apply();
    }

    /** Language picked in Settings ("en" or "tl"). */
    static void setLanguage(Context c, String lang) {
        prefs(c).edit().putString(KEY_LANGUAGE, lang).apply();
    }

    /** True when screens show in Tagalog: the picked language, or the role default if none. */
    static boolean isTagalog(Context c) {
        String picked = prefs(c).getString(KEY_LANGUAGE, null);
        if (picked != null) {
            return LANG_TAGALOG.equals(picked);
        }
        return prefs(c).getBoolean(KEY_TAGALOG, false);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Override
    protected void attachBaseContext(Context base) {
        float scale = textScale(base);
        boolean tagalog = isTagalog(base);
        if (scale == 1.0f && !tagalog) {
            super.attachBaseContext(base);
            return;
        }
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.fontScale = config.fontScale * scale;
        if (tagalog) {
            config.setLocale(TAGALOG);
        }
        super.attachBaseContext(base.createConfigurationContext(config));
    }
}
