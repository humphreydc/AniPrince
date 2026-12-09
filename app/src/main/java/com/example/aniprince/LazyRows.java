package com.example.aniprince;

import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows a long list a screenful at a time. The first {@link #BATCH} rows are added right away and
 * the next batch is added as the person scrolls near the end of the list, so a screen with
 * hundreds of items doesn't build every row (and load every photo) before it can be used.
 *
 * Works with the plain LinearLayout-in-a-ScrollView lists the app already uses: callers hand over
 * the finished (filtered, sorted) list and a function that adds one row.
 */
final class LazyRows {

    /** Rows added at a time. */
    static final int BATCH = 20;
    /** Start adding the next batch when the end of the list is this close below the screen. */
    private static final int NEAR_END_DP = 400;

    interface Binder<T> {
        void bind(LinearLayout list, T item);
    }

    private LazyRows() {
    }

    /**
     * Clears the list and shows {@code items} in it, a batch at a time. Calling it again on the
     * same list (a reload or a new filter) replaces the earlier items and stops their loading.
     */
    static <T> void show(LinearLayout list, List<? extends T> items, Binder<T> binder) {
        stop(list);
        list.removeAllViews();
        State<T> state = new State<>(list, new ArrayList<>(items), binder);
        list.setTag(R.id.tag_lazy_rows, state);
        state.addBatch();
        state.start();
    }

    private static void stop(LinearLayout list) {
        Object tag = list.getTag(R.id.tag_lazy_rows);
        if (tag instanceof State) {
            ((State<?>) tag).stop();
        }
        list.setTag(R.id.tag_lazy_rows, null);
    }

    /** True when the bottom of {@code view} is on screen or within {@link #NEAR_END_DP} below it. */
    private static boolean isNearEnd(View view) {
        if (!view.isShown()) {
            return false;
        }
        ScrollView scroll = scrollOf(view);
        if (scroll == null) {
            return true;
        }
        int[] v = new int[2];
        int[] s = new int[2];
        view.getLocationInWindow(v);
        scroll.getLocationInWindow(s);
        int viewBottom = v[1] + view.getHeight();
        int screenBottom = s[1] + scroll.getHeight();
        return viewBottom - screenBottom < Ui.dp(view.getContext(), NEAR_END_DP);
    }

    private static ScrollView scrollOf(View v) {
        ViewParent p = v.getParent();
        while (p != null) {
            if (p instanceof ScrollView) {
                return (ScrollView) p;
            }
            p = p.getParent();
        }
        return null;
    }

    private static final class State<T> implements ViewTreeObserver.OnScrollChangedListener {
        final LinearLayout list;
        final List<T> items;
        final Binder<T> binder;
        int shown;
        boolean stopped;
        boolean listening;

        State(LinearLayout list, List<T> items, Binder<T> binder) {
            this.list = list;
            this.items = items;
            this.binder = binder;
        }

        void addBatch() {
            int end = Math.min(items.size(), shown + BATCH);
            for (int i = shown; i < end; i++) {
                binder.bind(list, items.get(i));
            }
            shown = end;
        }

        void start() {
            if (shown >= items.size()) {
                return;
            }
            list.getViewTreeObserver().addOnScrollChangedListener(this);
            listening = true;
            // A tall screen may show the whole first batch with room to spare: keep filling.
            list.post(this::fillIfNearEnd);
        }

        void stop() {
            stopped = true;
            if (listening) {
                list.getViewTreeObserver().removeOnScrollChangedListener(this);
                listening = false;
            }
        }

        @Override
        public void onScrollChanged() {
            fillIfNearEnd();
        }

        private void fillIfNearEnd() {
            if (stopped || shown >= items.size() || !isNearEnd(list)) {
                return;
            }
            addBatch();
            if (shown >= items.size()) {
                stop();
            } else {
                // Rows just added need a layout pass before we can tell if more fit.
                list.post(this::fillIfNearEnd);
            }
        }
    }
}
