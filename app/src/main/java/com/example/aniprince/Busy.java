package com.example.aniprince;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.view.animation.LinearInterpolator;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

/**
 * Shows a spinning loader on a button while its action runs, instead of swapping the label for
 * "Saving..." style text. The label stays in place (just hidden), so the button keeps its size, and
 * the spinner is drawn in the label's color on top of it.
 */
final class Busy {

    private Busy() {
    }

    /** Turns the spinner on (and disables the button) or off (and enables it again). */
    static void set(View button, boolean busy) {
        if (busy) {
            start(button);
        } else {
            stop(button, true);
        }
    }

    /** Takes the spinner off without enabling the button, for buttons that stay disabled after. */
    static void clear(View button) {
        stop(button, false);
    }

    /**
     * A spinner over the whole screen, for actions that have no button left to put it on (a dialog's
     * Save, which closes the dialog). Call dismiss() on the result when the action finishes.
     */
    static Dialog screen(Activity a) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCancelable(false);
        FrameLayout box = new FrameLayout(a);
        int pad = Math.round(20 * a.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        box.setBackgroundResource(R.drawable.bg_dialog);
        ProgressBar bar = new ProgressBar(a);
        bar.setIndeterminateTintList(ColorStateList.valueOf(ContextCompat.getColor(a, R.color.leaf)));
        box.addView(bar, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setDimAmount(0.15f);
        }
        d.show();
        return d;
    }

    static boolean isBusy(View button) {
        return button.getTag(R.id.tag_busy) != null;
    }

    private static void start(View button) {
        button.setEnabled(false);
        if (isBusy(button)) {
            return;
        }
        int color = 0xFFFFFFFF;
        State state = new State();
        if (button instanceof TextView) {
            TextView t = (TextView) button;
            color = t.getCurrentTextColor();
            state.textColors = t.getTextColors();
            state.drawables = t.getCompoundDrawablesRelative();
            t.setTextColor(0x00000000);
            t.setCompoundDrawablesRelative(null, null, null, null);
        }
        Spinner spinner = new Spinner(button, color);
        state.spinner = spinner;
        button.setTag(R.id.tag_busy, state);
        Runnable place = () -> spinner.place(button.getWidth(), button.getHeight());
        place.run();
        state.layoutListener = (v, l, t, r, b, ol, ot, or, ob) -> place.run();
        button.addOnLayoutChangeListener(state.layoutListener);
        button.getOverlay().add(spinner);
        spinner.start();
    }

    private static void stop(View button, boolean enable) {
        Object tag = button.getTag(R.id.tag_busy);
        if (tag instanceof State) {
            State state = (State) tag;
            state.spinner.stop();
            button.getOverlay().remove(state.spinner);
            button.removeOnLayoutChangeListener(state.layoutListener);
            if (button instanceof TextView) {
                TextView t = (TextView) button;
                t.setTextColor(state.textColors);
                Drawable[] d = state.drawables;
                t.setCompoundDrawablesRelative(d[0], d[1], d[2], d[3]);
            }
            button.setTag(R.id.tag_busy, null);
        }
        if (enable) {
            button.setEnabled(true);
        }
    }

    private static final class State {
        Spinner spinner;
        ColorStateList textColors;
        Drawable[] drawables = new Drawable[4];
        View.OnLayoutChangeListener layoutListener;
    }

    /** A small arc that turns and stretches, like Material's indeterminate circular indicator. */
    private static final class Spinner extends Drawable implements Animatable {
        private final View host;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();
        private final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        private float progress;

        Spinner(View host, int color) {
            this.host = host;
            // Stop turning when the screen goes away, so the animation never outlives it.
            host.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View v) {
                    animator.cancel();
                    v.removeOnAttachStateChangeListener(this);
                }
            });
            float density = host.getResources().getDisplayMetrics().density;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(2.5f * density);
            paint.setColor(color);
            animator.setDuration(1200);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidateSelf();
                host.invalidate();
            });
        }

        void place(int width, int height) {
            int size = Math.round(22 * host.getResources().getDisplayMetrics().density);
            size = Math.min(size, Math.max(0, Math.min(width, height) - 8));
            int left = (width - size) / 2;
            int top = (height - size) / 2;
            setBounds(left, top, left + size, top + size);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            float inset = paint.getStrokeWidth() / 2f;
            arc.set(getBounds());
            arc.inset(inset, inset);
            // The arc grows to ~270 degrees and shrinks back while the whole thing turns.
            float wave = (float) (0.5 - 0.5 * Math.cos(progress * 2 * Math.PI));
            float sweep = 30f + 240f * wave;
            float rotation = progress * 720f;
            canvas.drawArc(arc, rotation - 90f, sweep, false, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public void start() {
            animator.start();
        }

        @Override
        public void stop() {
            animator.cancel();
        }

        @Override
        public boolean isRunning() {
            return animator.isRunning();
        }
    }
}
