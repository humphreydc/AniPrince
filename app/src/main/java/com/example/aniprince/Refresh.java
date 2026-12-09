package com.example.aniprince;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

/**
 * Pull down to refresh. attach() wraps the screen's scroll view in a SwipeRefreshLayout, so no
 * layout needs changing; the screen calls done() when its data has loaded to stop the spinner.
 */
final class Refresh {

    /** If a load never reports back (offline, error path), stop the spinner after this long. */
    private static final long GIVE_UP_MS = 10_000;

    private Refresh() {
    }

    static void attach(Activity a, Runnable reload) {
        if (a.findViewById(R.id.swipeRefresh) != null) {
            return;
        }
        ScrollView scroll = findScroll(a.findViewById(android.R.id.content));
        if (scroll == null || !(scroll.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) scroll.getParent();
        int index = parent.indexOfChild(scroll);
        ViewGroup.LayoutParams params = scroll.getLayoutParams();
        parent.removeViewAt(index);

        SwipeRefreshLayout swipe = new SwipeRefreshLayout(a);
        swipe.setId(R.id.swipeRefresh);
        swipe.setColorSchemeResources(R.color.leaf);
        swipe.addView(scroll, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        parent.addView(swipe, index, params);

        Runnable giveUp = () -> swipe.setRefreshing(false);
        swipe.setOnRefreshListener(() -> {
            swipe.removeCallbacks(giveUp);
            swipe.postDelayed(giveUp, GIVE_UP_MS);
            reload.run();
        });
    }

    /** Stops the pull-to-refresh spinner, if it is showing. Safe to call from any load. */
    static void done(Activity a) {
        View v = a.findViewById(R.id.swipeRefresh);
        if (v instanceof SwipeRefreshLayout) {
            ((SwipeRefreshLayout) v).setRefreshing(false);
        }
    }

    private static ScrollView findScroll(View v) {
        if (v instanceof ScrollView) {
            return (ScrollView) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ScrollView found = findScroll(g.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
