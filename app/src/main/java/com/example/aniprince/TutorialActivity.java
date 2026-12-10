package com.example.aniprince;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aniprince.data.model.Role;

/**
 * Short first-launch tour: three or four pages for the person's role (Tagalog for farmers, from
 * values-tl), with Skip, Next, swipe, and dots. It shows once per role on this phone, on top of the
 * home screen, and can be replayed from Profile > App tour. Staff have a single screen and no tour.
 */
public class TutorialActivity extends BaseActivity {

    private static final String PREFS = "tutorial";
    private static final String EXTRA_ROLE = "role";

    /** A page: icon, title, body. */
    private record Page(int icon, int title, int body) {
    }

    private Page[] pages;
    private int index;

    static boolean hasTour(Role role) {
        return role.isBuyer() || role == Role.FARMER || role == Role.COURIER;
    }

    /** True the first time this role signs in on this phone. */
    static boolean shouldShow(Context c, Role role) {
        return role != null && hasTour(role) && !prefs(c).getBoolean(key(role), false);
    }

    static Intent intent(Context c, Role role) {
        return new Intent(c, TutorialActivity.class).putExtra(EXTRA_ROLE, role.name());
    }

    /** Replay from Profile. */
    static void open(Activity from, Role role) {
        from.startActivity(intent(from, role));
        Transitions.fade(from);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(Role role) {
        return "seen_" + role.name();
    }

    private static Page[] pagesFor(Role role) {
        if (role == Role.FARMER) {
            return new Page[]{
                    new Page(R.drawable.ic_dashboard, R.string.tour_farmer_1_title, R.string.tour_farmer_1_body),
                    new Page(R.drawable.ic_store, R.string.tour_farmer_2_title, R.string.tour_farmer_2_body),
                    new Page(R.drawable.ic_payments, R.string.tour_farmer_3_title, R.string.tour_farmer_3_body),
                    new Page(R.drawable.ic_help, R.string.tour_farmer_4_title, R.string.tour_farmer_4_body)};
        }
        if (role == Role.COURIER) {
            return new Page[]{
                    new Page(R.drawable.ic_truck, R.string.tour_courier_1_title, R.string.tour_courier_1_body),
                    new Page(R.drawable.ic_payments, R.string.tour_courier_2_title, R.string.tour_courier_2_body),
                    new Page(R.drawable.ic_check, R.string.tour_courier_3_title, R.string.tour_courier_3_body)};
        }
        return new Page[]{
                new Page(R.drawable.ic_store, R.string.tour_customer_1_title, R.string.tour_customer_1_body),
                new Page(R.drawable.ic_cart, R.string.tour_customer_2_title, R.string.tour_customer_2_body),
                new Page(R.drawable.ic_truck, R.string.tour_customer_3_title, R.string.tour_customer_3_body),
                new Page(R.drawable.ic_favorite, R.string.tour_customer_4_title, R.string.tour_customer_4_body)};
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_tutorial);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        Role role;
        try {
            role = Role.valueOf(getIntent().getStringExtra(EXTRA_ROLE));
        } catch (RuntimeException e) {
            role = Role.CUSTOMER;
        }
        // Marked as seen as soon as it opens, so it never comes back on its own, even if the app closes.
        prefs(this).edit().putBoolean(key(role), true).apply();
        pages = pagesFor(role);
        index = savedInstanceState == null ? 0 : savedInstanceState.getInt("index", 0);

        findViewById(R.id.tvSkip).setOnClickListener(v -> close());
        findViewById(R.id.btnNext).setOnClickListener(v -> {
            if (index == pages.length - 1) close();
            else show(index + 1);
        });
        findViewById(R.id.tvBack).setOnClickListener(v -> show(index - 1));
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (index > 0) show(index - 1);
                else close();
            }
        });

        GestureDetector swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || Math.abs(vx) < Math.abs(vy)) return false;
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dx) < Ui.dp(TutorialActivity.this, 48)) return false;
                if (dx < 0 && index < pages.length - 1) show(index + 1);
                else if (dx > 0 && index > 0) show(index - 1);
                return true;
            }
        });
        findViewById(R.id.llPage).setOnTouchListener((v, e) -> swipe.onTouchEvent(e));

        buildDots();
        render(false);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("index", index);
    }

    private void show(int to) {
        if (to < 0 || to >= pages.length || to == index) return;
        index = to;
        render(true);
    }

    private void render(boolean animate) {
        Page p = pages[index];
        View page = findViewById(R.id.llPage);
        Runnable fill = () -> {
            ((ImageView) findViewById(R.id.ivTourIcon)).setImageResource(p.icon());
            ((TextView) findViewById(R.id.tvTourTitle)).setText(p.title());
            ((TextView) findViewById(R.id.tvTourBody)).setText(p.body());
        };
        if (animate) {
            page.animate().cancel();
            page.animate().alpha(0f).setDuration(120).withEndAction(() -> {
                fill.run();
                page.animate().alpha(1f).setDuration(180).start();
            }).start();
        } else {
            fill.run();
        }
        boolean last = index == pages.length - 1;
        ((Button) findViewById(R.id.btnNext)).setText(last ? R.string.tour_done : R.string.tour_next);
        findViewById(R.id.tvSkip).setVisibility(last ? View.INVISIBLE : View.VISIBLE);
        findViewById(R.id.tvBack).setVisibility(index == 0 ? View.INVISIBLE : View.VISIBLE);
        LinearLayout dots = findViewById(R.id.llDots);
        for (int i = 0; i < dots.getChildCount(); i++) {
            View d = dots.getChildAt(i);
            boolean on = i == index;
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) d.getLayoutParams();
            lp.width = Ui.dp(this, on ? 22 : 8);
            d.setLayoutParams(lp);
            d.setBackgroundResource(on ? R.drawable.bg_tour_dot_on : R.drawable.bg_tour_dot_off);
        }
        findViewById(R.id.llPage).setContentDescription(
                getString(R.string.tour_page_of, index + 1, pages.length));
    }

    private void buildDots() {
        LinearLayout dots = findViewById(R.id.llDots);
        dots.removeAllViews();
        for (int i = 0; i < pages.length; i++) {
            View d = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8));
            lp.setMarginStart(i == 0 ? 0 : Ui.dp(this, 6));
            dots.addView(d, lp);
        }
    }

    private void close() {
        finish();
        Transitions.fade(this);
    }
}
