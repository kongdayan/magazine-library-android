package com.magazinelibrary.app;

import android.os.Handler;
import android.os.Looper;
import android.widget.AbsListView;

/**
 * Shared direction/hysteresis rules for smoothly collapsing and revealing chrome.
 *
 * <p>Works for recycled lists and for a plain ScrollView. ScrollView callers mark touch
 * boundaries so programmatic restoration never hides the chrome.</p>
 */
final class ImmersiveScroll {
    interface Host {
        boolean canHideChrome();
        boolean chromeHidden();
        boolean chromeBusy();
        void setChromeHidden(boolean hidden);
    }

    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable revealTask;
    private boolean touch;
    private int lastFirst = -1, lastTop, direction, distance;
    private int lastY = -1;

    ImmersiveScroll(Host host) {
        this.host = host;
        revealTask = () -> {
            if (host.chromeHidden() && !host.chromeBusy()) host.setChromeHidden(false);
        };
    }

    void cancel() {
        handler.removeCallbacks(revealTask);
    }

    /** Forget the previous scroller when the layout switches between grid and list. */
    void reset() {
        cancel();
        lastFirst = -1;
        lastTop = 0;
        direction = 0;
        distance = 0;
        lastY = -1;
        touch = false;
    }

    private void revealSoon(long delayMs) {
        handler.removeCallbacks(revealTask);
        if (delayMs <= 0) {
            revealTask.run();
        } else {
            handler.postDelayed(revealTask, delayMs);
        }
    }

    void onScrollStateChanged(int state) {
        touch = state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL
                || state == AbsListView.OnScrollListener.SCROLL_STATE_FLING;
        if (state == AbsListView.OnScrollListener.SCROLL_STATE_IDLE
                && host.chromeHidden() && !host.chromeBusy() && lastFirst == 0 && lastTop >= -2) {
            revealSoon(60);
        }
    }

    void onScroll(int first, int top, int visible, int total) {
        if (!touch) return;
        boolean atTop = first == 0 && top >= -2;
        if (atTop) {
            lastFirst = first;
            lastTop = top;
            if (host.chromeHidden() && !host.chromeBusy()) revealSoon(0);
            return;
        }
        if (host.chromeBusy()) {
            lastFirst = first;
            lastTop = top;
            return;
        }
        if (!host.chromeHidden() && !host.canHideChrome()) {
            lastFirst = first;
            lastTop = top;
            return;
        }
        if (lastFirst < 0) {
            lastFirst = first;
            lastTop = top;
            return;
        }
        int nextDirection = 0;
        int delta = 0;
        if (first > lastFirst) {
            nextDirection = 1;
            delta = 40;
        } else if (first < lastFirst) {
            nextDirection = -1;
            delta = 40;
        }
        int topDelta = top - lastTop;
        if (Math.abs(topDelta) >= 2) {
            if (nextDirection == 0) nextDirection = topDelta < 0 ? 1 : -1;
            delta += Math.abs(topDelta);
        }
        lastFirst = first;
        lastTop = top;
        if (nextDirection == 0) return;
        if (nextDirection != direction) {
            direction = nextDirection;
            distance = 0;
        }
        distance += delta;
        if (!host.chromeHidden() && direction == 1 && distance >= 44) {
            handler.removeCallbacks(revealTask);
            host.setChromeHidden(true);
        } else if (host.chromeHidden() && direction == -1 && distance >= 24) {
            revealSoon(0);
        } else if (direction == 1) {
            handler.removeCallbacks(revealTask);
        }
    }

    /** Track finger boundaries for a ScrollView; returns nothing and never consumes events. */
    void touch(int action) {
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            touch = true;
        } else if (action == android.view.MotionEvent.ACTION_MOVE) {
            if (!touch) {
                touch = true;
                lastY = -1;
            }
        } else if (action == android.view.MotionEvent.ACTION_UP
                || action == android.view.MotionEvent.ACTION_CANCEL) {
            touch = false;
            if (lastY <= 4 && host.chromeHidden() && !host.chromeBusy()) revealSoon(40);
        }
    }

    /** ScrollView path: only reacts while the finger owns the scroll. */
    void onScrollY(int y) {
        if (!touch) return;
        if (y <= 4) {
            lastY = y;
            if (host.chromeHidden() && !host.chromeBusy()) revealSoon(0);
            return;
        }
        if (host.chromeBusy()) {
            lastY = y;
            return;
        }
        if (lastY < 0) {
            lastY = y;
            return;
        }
        int delta = y - lastY;
        lastY = y;
        if (delta == 0) return;
        int nextDirection = delta > 0 ? 1 : -1;
        if (nextDirection != direction) {
            direction = nextDirection;
            distance = 0;
        }
        distance += Math.abs(delta);
        if (!host.chromeHidden() && direction == 1 && distance >= 48 && host.canHideChrome()) {
            handler.removeCallbacks(revealTask);
            host.setChromeHidden(true);
        } else if (host.chromeHidden() && direction == -1 && distance >= 20) {
            revealSoon(0);
        } else if (direction == 1) {
            handler.removeCallbacks(revealTask);
        }
    }
}
