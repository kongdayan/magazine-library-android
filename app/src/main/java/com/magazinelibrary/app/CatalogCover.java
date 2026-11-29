package com.magazinelibrary.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

/** A stable cover area: loading, ready, retryable failure, or no advertised image. */
@android.annotation.SuppressLint("ViewConstructor") // Created in code with a required magazine title.
final class CatalogCover extends FrameLayout {
    private final ImageView image;
    private final ProgressBar progress;
    private final TextView loading;
    private final Button retry;
    private final String title;

    CatalogCover(Context context, String title) {
        this(context, title, 0);
    }

    CatalogCover(Context context, String title, int cornerDp) {
        super(context);this.title = title;
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (cornerDp > 0) {
            setBackground(Ui.bg(Ui.CARD_ALT, Ui.dp(context, cornerDp)));
            Ui.clipRounded(this, cornerDp);
        } else {
            setBackgroundColor(Ui.CARD_ALT);
        }
        image = new ImageView(context);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(image, new FrameLayout.LayoutParams(-1, -1));
        progress = new ProgressBar(context);progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        progress.getIndeterminateDrawable().setTint(Ui.ACCENT);
        addView(progress, new FrameLayout.LayoutParams(Ui.dp(context, 24), Ui.dp(context, 24), Gravity.CENTER));
        loading = Ui.text(context, context.getString(R.string.catalog_cover_loading), 11.5f, Ui.MUTED);
        loading.setGravity(Gravity.CENTER);loading.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Ui.pad(loading, 8, 4);addView(loading, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        retry = Ui.button(context, context.getString(R.string.action_retry), () -> {});
        retry.setContentDescription(context.getString(R.string.catalog_cover_retry, title));
        retry.setTextSize(12);retry.setSingleLine(false);retry.setMaxLines(3);Ui.pad(retry, 8, 8);
        addView(retry, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        unavailable();
    }
    void bind(String url, Runnable action) {setTag(url);retry.setOnClickListener(v -> action.run());}
    void loading(boolean active) {
        image.setImageDrawable(null);image.setAlpha(1f);image.setImageAlpha(255);
        image.setContentDescription(getContext().getString(R.string.catalog_cover_loading_desc, title));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        boolean animate = active && ValueAnimator.areAnimatorsEnabled();
        progress.setVisibility(animate ? View.VISIBLE : View.GONE);
        loading.setVisibility(animate ? View.GONE : View.VISIBLE);retry.setVisibility(View.GONE);
    }
    void ready(Bitmap bitmap) {
        image.setAlpha(1f);image.setImageAlpha(255);image.setImageBitmap(bitmap);
        image.setContentDescription(getContext().getString(R.string.catalog_cover_desc, title));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        progress.setVisibility(View.GONE);loading.setVisibility(View.GONE);retry.setVisibility(View.GONE);
    }
    void failed() {
        image.setImageResource(R.drawable.ic_library);image.setAlpha(.12f);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        progress.setVisibility(View.GONE);loading.setVisibility(View.GONE);retry.setVisibility(View.VISIBLE);
    }
    void unavailable() {
        image.setImageResource(R.drawable.ic_library);image.setAlpha(.18f);
        image.setContentDescription(getContext().getString(R.string.catalog_cover_missing, title));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        progress.setVisibility(View.GONE);loading.setVisibility(View.GONE);retry.setVisibility(View.GONE);
    }
}
