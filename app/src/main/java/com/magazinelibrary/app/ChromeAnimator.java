package com.magazinelibrary.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;

/** Collapses one browsing chrome row with Material 3 emphasized easing. */
final class ChromeAnimator {
    private final ViewGroup root;
    private final View view;
    private final boolean slideUp;
    private int naturalHeight;
    private boolean hidden, animating;
    private int generation;
    private ValueAnimator animator;

    ChromeAnimator(ViewGroup root, View view, boolean slideUp) {
        this.root = root;
        this.view = view;
        this.slideUp = slideUp;
    }

    boolean isHidden() { return hidden; }

    boolean isAnimating() { return animating; }

    int naturalHeight() { return naturalHeight; }

    void reveal() {
        if (hidden) setHidden(false);
    }

    void setHidden(final boolean hide) {
        if (hidden == hide) return;
        final int request = ++generation;
        if (animator != null) animator.cancel();
        if (hide) {
            int height = view.getHeight();
            if (height <= 0) return;
            naturalHeight = height;
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            hidden = hide;
            animating = false;
            view.setVisibility(hide ? View.GONE : View.VISIBLE);
            setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        if (!hide) {
            if (naturalHeight <= 0) {
                view.setVisibility(View.VISIBLE);
                setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
                view.setAlpha(1f);
                view.setTranslationY(0f);
                hidden = false;
                return;
            }
            view.setVisibility(View.VISIBLE);
            setHeight(0);
            view.setAlpha(0f);
            if (slideUp) view.setTranslationY(-naturalHeight * 0.35f);
        }
        hidden = hide;
        final int from = hide ? view.getHeight() : 0;
        final int to = hide ? 0 : naturalHeight;
        animating = true;
        ValueAnimator value = ValueAnimator.ofFloat(0f, 1f);
        value.setDuration(hide ? 210 : 240);
        value.setInterpolator(Ui.EASE_EMPHASIZED);
        value.addUpdateListener(animation -> {
            if (request != ChromeAnimator.this.generation) return;
            float fraction = (float) animation.getAnimatedValue();
            int height = Math.round(from + (to - from) * fraction);
            setHeight(height);
            view.setAlpha(hide ? 1f - fraction : fraction);
            if (slideUp) {
                view.setTranslationY(hide ? -from * 0.35f * fraction
                        : -naturalHeight * 0.35f * (1f - fraction));
            }
            root.requestLayout();
        });
        value.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (request != ChromeAnimator.this.generation) return;
                animating = false;
                if (hide) view.setVisibility(View.GONE);
                setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
                view.setAlpha(1f);
                view.setTranslationY(0f);
                root.requestLayout();
            }
        });
        animator = value;
        value.start();
    }

    void cancel() {
        generation++;
        if (animator != null) animator.cancel();
        animating = false;
    }

    /** Restore the visible, fully expanded chrome without animating. */
    void reset() {
        cancel();
        hidden = false;
        naturalHeight = 0;
        view.setVisibility(View.VISIBLE);
        view.setAlpha(1f);
        view.setTranslationY(0f);
        setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
        root.requestLayout();
    }

    private void setHeight(int height) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params == null || params.height == height) return;
        params.height = height;
        view.requestLayout();
    }
}
