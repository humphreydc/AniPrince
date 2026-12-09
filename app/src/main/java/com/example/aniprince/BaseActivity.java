package com.example.aniprince;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Parent of every screen. Applies the text size the person picked in Profile > Settings on top of
 * the phone's own font size, so farmers who want bigger text get it everywhere in the app.
 */
public abstract class BaseActivity extends AppCompatActivity {

    private static final String PREFS = "ui";
    private static final String KEY_TEXT_SCALE = "textScale";

    /** Choices offered in Settings, with the scale each one applies. */
    static final float[] TEXT_SCALES = {1.0f, 1.15f, 1.3f};

    static float textScale(Context c) {
        return prefs(c).getFloat(KEY_TEXT_SCALE, 1.0f);
    }

    static void setTextScale(Context c, float scale) {
        prefs(c).edit().putFloat(KEY_TEXT_SCALE, scale).apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Override
    protected void attachBaseContext(Context base) {
        float scale = textScale(base);
        if (scale == 1.0f) {
            super.attachBaseContext(base);
            return;
        }
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.fontScale = config.fontScale * scale;
        super.attachBaseContext(base.createConfigurationContext(config));
    }
}
