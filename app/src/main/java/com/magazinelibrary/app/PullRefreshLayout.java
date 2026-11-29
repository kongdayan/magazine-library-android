package com.magazinelibrary.app;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Small native pull-to-refresh container; avoids an AndroidX dependency. */
final class PullRefreshLayout extends FrameLayout {
    interface Listener {
        void onRefresh();
    }

    private final int slop;
    private final int maxOffset;
    private final int threshold;
    private final ProgressBar spinner;
    private final TextView hint;
    private View target;
    private Listener listener;
    private float startX, startY;
    private boolean blocked;
    private boolean dragging;
    private boolean refreshing;
    private boolean refreshEnabled = true;

    PullRefreshLayout(Context context) {
        super(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        maxOffset = Ui.dp(context, 110);
        threshold = Ui.dp(context, 58);
        setClipChildren(true);
        setClipToPadding(true);
        spinner = new ProgressBar(context);
        spinner.setIndeterminate(true);
        spinner.setVisibility(GONE);
        addView(spinner, new LayoutParams(Ui.dp(context, 30), Ui.dp(context, 30),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        hint = Ui.text(context, context.getString(R.string.pull_to_refresh), 11, Ui.MUTED);
        hint.setGravity(Gravity.CENTER);
        hint.setVisibility(GONE);
        LayoutParams hintParams = new LayoutParams(-1, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hintParams.topMargin = Ui.dp(context, 34);
        addView(hint, hintParams);
    }

    void addContent(View view) {
        addView(view, new LayoutParams(-1, -1));
        bringChildToFront(hint);
        bringChildToFront(spinner);
    }

    void setTarget(View value) {
        target = value;
    }

    void setListener(Listener value) {
        listener = value;
    }

    /** Keep child scrolling and actions available while a replacement already owns the request. */
    void setRefreshEnabled(boolean enabled) {
        if (refreshEnabled == enabled) return;
        refreshEnabled = enabled;
        if (!enabled) {
            blocked = true;
            View content = content();
            if (dragging || refreshing || content != null && content.getTranslationY() != 0f)
                finishRefresh();
        }
    }

    void finishRefresh() {
        refreshing = false;
        dragging = false;
        spinner.setVisibility(GONE);
        hint.setVisibility(GONE);
        View content = content();
        if (content != null) {
            content.animate().cancel();
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) content.animate().translationY(0f).setDuration(180).start();
            else content.setTranslationY(0f);
        }
    }

    private View content() {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child != spinner && child != hint) return child;
        }
        return null;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (!refreshEnabled || refreshing || target == null) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            startX = event.getX();
            startY = event.getY();
            dragging = false;
            blocked = false;
            return false;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) { blocked = true; finishRefresh(); return false; }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float dx = Math.abs(event.getX() - startX), dy = event.getY() - startY;
            if (!dragging && (dx > slop && dx > Math.abs(dy) || target.canScrollVertically(-1) || dy < -slop)) blocked = true;
            if (!blocked && dy > slop && dy > dx * 1.4f) {
                View content = content(); if (content != null) content.animate().cancel();
                dragging = true;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!refreshEnabled) return false;
        if (refreshing) return true;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX(); blocked = false;
                startY = event.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!blocked && target != null && !target.canScrollVertically(-1)) {
                    float offset = Math.min(maxOffset, Math.max(0, (event.getY() - startY) * 0.55f));
                    View content = content();
                    if (content != null) content.setTranslationY(offset);
                    if (offset > 0) {
                        hint.setVisibility(VISIBLE);
                        hint.setText(offset > threshold ? R.string.release_to_refresh
                                : R.string.pull_to_refresh);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                View content = content();
                float offset = content == null ? 0 : content.getTranslationY();
                if (!blocked && dragging && offset > threshold) {
                    trigger();
                } else {
                    finishRefresh();
                }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                blocked = true; finishRefresh(); return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void trigger() {
        refreshing = true;
        dragging = false;
        hint.setVisibility(GONE);
        spinner.setVisibility(VISIBLE);
        spinner.setTranslationY(Ui.dp(getContext(), 8));
        View content = content();
        if (content != null) {
            content.animate().cancel();
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) content.animate().translationY(Ui.dp(getContext(), 48)).setDuration(120).start();
            else content.setTranslationY(Ui.dp(getContext(), 48));
        }
        if (listener != null) listener.onRefresh();
    }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (!focus && dragging) { blocked = true; finishRefresh(); } }
    @Override protected void onDetachedFromWindow() { finishRefresh(); View content = content(); if (content != null) { content.animate().cancel(); content.setTranslationY(0); } super.onDetachedFromWindow(); }
}
