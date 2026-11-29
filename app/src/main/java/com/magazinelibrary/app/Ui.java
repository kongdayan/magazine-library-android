package com.magazinelibrary.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shared Material 3 dark tonal colours, spacing, motion and small view factories.
 *
 * <p>Near-black tonal surfaces, warm paper-white text and a luminous jade primary palette,
 * relying on tonal elevation and full-pill / 8dp M3 shapes rather than heavy borders.</p>
 */
final class Ui {
    static final int BG = 0xff0d0f12;
    static final int SURFACE = 0xff13161b;
    static final int CARD = 0xff191d24;
    static final int CARD_ALT = 0xff222731;
    static final int SURFACE_HIGHEST = 0xff2b313d;
    static final int STROKE = 0xff272c36;
    static final int TEXT = 0xfff2f0eb;
    static final int MUTED = 0xff9e9fa8;
    static final int FAINT = 0xff7a7e89;
    static final int SCRIM = 0x8f0d0f12;
    static final int ACCENT = 0xff52cfa8;
    static final int ACCENT_PRESSED = 0xff3eb590;
    static final int ACCENT_SOFT = 0xff162c25;
    static final int ACCENT_TEXT = 0xffa4ecd4;
    static final int ON_ACCENT = 0xff0a1a15;
    static final int GOLD = 0xffe6b676;
    static final int GREEN = ACCENT;
    static final int DANGER = 0xfff26b6b;
    static final int DANGER_SOFT = 0xff2e191a;
    static final int WARNING = 0xffe6b676;
    static final int WARNING_SOFT = 0xff2e2316;

    /* Legacy names kept so every screen follows the theme from one place. */
    static final int INK = TEXT;
    static final int LINE = STROKE;
    static final int TONAL = CARD_ALT;
    static final int WHITE = Color.WHITE;

    static final int TOUCH_TARGET = 48;

    static final Interpolator EASE_EMPHASIZED = new PathInterpolator(0.2f, 0f, 0f, 1f);
    static final Interpolator EASE_STANDARD = new PathInterpolator(0.4f, 0f, 0.2f, 1f);

    private Ui() {}

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    static android.app.AlertDialog.Builder dialog(Context context) {
        return new android.app.AlertDialog.Builder(context, R.style.DialogTheme);
    }

    static void edgeToEdge(Activity activity, View root) {
        Window window = activity.getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        Runnable darkBars = () -> {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility()
                    & ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController controller = window.getInsetsController();
                if (controller != null) controller.setSystemBarsAppearance(0,
                        android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        };
        darkBars.run();
        root.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused) darkBars.run();
        });
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                top = bars.top;
                bottom = bars.bottom;
                left = bars.left;
                right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            view.setPadding(left, top, right, bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    static int dp(Context c, int n) {
        return Math.round(n * c.getResources().getDisplayMetrics().density);
    }

    static void clipRounded(View view, int radiusDp) {
        view.setClipToOutline(true);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View target, Outline outline) {
                outline.setRoundRect(0, 0, target.getWidth(), target.getHeight(),
                        dp(target.getContext(), radiusDp));
            }
        });
    }

    static void haptic(View view) {
        if (view != null) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    static TextView text(Context c, CharSequence s, float size, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setFontFeatureSettings("kern");
        t.setLineSpacing(0f, 1.15f);
        return t;
    }

    static TextView heading(Context c, CharSequence s, float size) {
        TextView t = text(c, s, size, TEXT);
        t.setTypeface(medium());
        t.setAccessibilityHeading(true);
        return t;
    }

    static TextView label(Context c, CharSequence s, float size) {
        return text(c, s, size, MUTED);
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static GradientDrawable bg(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    static GradientDrawable bordered(int fill, int stroke, int radius) {
        GradientDrawable g = bg(fill, radius);
        g.setStroke(2, stroke);
        return g;
    }

    static RippleDrawable surface(int color, int radius) {
        Drawable content = color == Color.TRANSPARENT ? null : bg(color, radius);
        return new RippleDrawable(ColorStateList.valueOf(0x28ffffff),
                content, bg(WHITE, radius));
    }

    static RippleDrawable surface(int color, int radius, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x28ffffff),
                bordered(color, stroke, radius), bg(WHITE, radius));
    }

    static Drawable insetSurface(Context c, int color, int radiusDp, int insetX, int insetY) {
        return new InsetDrawable(surface(color, dp(c, radiusDp)),
                dp(c, insetX), dp(c, insetY), dp(c, insetX), dp(c, insetY));
    }

    static Drawable insetSurface(Context c, int color, int radiusDp, int stroke, int insetX, int insetY) {
        return new InsetDrawable(surface(color, dp(c, radiusDp), stroke),
                dp(c, insetX), dp(c, insetY), dp(c, insetX), dp(c, insetY));
    }

    /** Material 3 Filled Tonal Pill Button (preserves 48dp touch target). */
    static Button button(Context c, CharSequence s, Runnable action) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTypeface(medium());
        b.setTextColor(ACCENT_TEXT);
        b.setTextSize(13.5f);
        b.setMinHeight(dp(c, TOUCH_TARGET));
        b.setMinimumHeight(dp(c, TOUCH_TARGET));
        b.setMinWidth(dp(c, 64));
        b.setMinimumWidth(dp(c, 64));
        b.setStateListAnimator(null);
        b.setBackground(insetSurface(c, CARD_ALT, 999, 0, 3));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    /** Material 3 Filled Primary Pill Button (luminous jade + crisp dark ink). */
    static Button primaryButton(Context c, CharSequence text, Runnable action) {
        Button button = button(c, text, action);
        button.setTextColor(new ColorStateList(new int[][]{
                {-android.R.attr.state_enabled}, {}}, new int[]{0xff6e8b81, ON_ACCENT}));
        button.setTypeface(medium());
        RippleDrawable ripple = new RippleDrawable(ColorStateList.valueOf(0x28000000),
                bg(ACCENT, dp(c, 999)), bg(WHITE, dp(c, 999)));
        button.setBackground(new InsetDrawable(ripple, 0, dp(c, 3), 0, dp(c, 3)));
        return button;
    }

    /** Material 3 Text / Borderless Pill Button. */
    static Button textButton(Context c, CharSequence text, Runnable action) {
        Button button = button(c, text, action);
        button.setTextColor(TEXT);
        button.setBackground(insetSurface(c, Color.TRANSPARENT, 999, 0, 3));
        return button;
    }

    /** Material 3 Filter Chip (36dp visual inside 48dp touch target, 8dp corners). */
    static Button chip(Context c, CharSequence text, Runnable action) {
        Button button = textButton(c, text, action);
        button.setTextSize(12.5f);
        button.setTextColor(MUTED);
        button.setBackground(insetSurface(c, CARD, 10, 0, 5));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(c, 11), 0, dp(c, 11), 0);
        return button;
    }

    static void chipState(Button button, boolean selected) {
        Context c = button.getContext();
        button.setSelected(selected);
        button.setTextColor(selected ? ACCENT_TEXT : MUTED);
        button.setBackground(selected
                ? insetSurface(c, ACCENT_SOFT, 10, 0x5552cfa8, 0, 5)
                : insetSurface(c, CARD, 10, 0, 5));
    }

    /** Sleek borderless Material 3 tonal pill badge. */
    static TextView badge(Context c, CharSequence text, int color) {
        TextView view = text(c, text, 10.5f, color == ACCENT ? ACCENT_TEXT : color);
        view.setTypeface(medium());
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(dp(c, 9), dp(c, 3), dp(c, 9), dp(c, 3));
        int fill = color == DANGER ? DANGER_SOFT
                : color == WARNING ? WARNING_SOFT
                : color == MUTED ? CARD_ALT : ACCENT_SOFT;
        view.setBackground(bg(fill, dp(c, 999)));
        return view;
    }

    static ImageView icon(Context c, int resource, int tint, int sizeDp) {
        ImageView view = new ImageView(c);
        view.setImageResource(resource);
        view.setColorFilter(tint);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return view;
    }

    static View divider(Context c) {
        View view = new View(c);
        view.setBackgroundColor(0xff232832);
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
        return view;
    }

    /** Material 3 NavigationBar pill state while preserving Button layout & adaptive labels. */
    static void navigationState(Button button, boolean selected) {
        Context c = button.getContext();
        button.setSelected(selected);
        button.setTextColor(selected ? TEXT : MUTED);
        button.setTypeface(selected ? medium() : Typeface.DEFAULT);
        button.setCompoundDrawableTintList(ColorStateList.valueOf(selected ? ACCENT : MUTED));
        button.setBackground(insetSurface(c, selected ? ACCENT_SOFT : Color.TRANSPARENT, 999, 6, 4));
    }

    static void pad(View v, int x, int y) {
        v.setPadding(dp(v.getContext(), x), dp(v.getContext(), y),
                dp(v.getContext(), x), dp(v.getContext(), y));
    }

    static void pad(View v, int left, int top, int right, int bottom) {
        v.setPadding(dp(v.getContext(), left), dp(v.getContext(), top),
                dp(v.getContext(), right), dp(v.getContext(), bottom));
    }

    static void space(LinearLayout l, int h) {
        View v = new View(l.getContext());
        l.addView(v, new LinearLayout.LayoutParams(1, dp(l.getContext(), h)));
    }

    static void margins(View v, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams params = v.getLayoutParams();
        if (!(params instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams margin = (ViewGroup.MarginLayoutParams) params;
        margin.setMargins(dp(v.getContext(), left), dp(v.getContext(), top),
                dp(v.getContext(), right), dp(v.getContext(), bottom));
        v.setLayoutParams(margin);
    }

    static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    static LinearLayout.LayoutParams lp(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(width, height, weight);
    }

    /** A rounded M3 tonal card used by settings, download history and detail summaries. */
    static LinearLayout card(Context c) {
        LinearLayout card = col(c);
        card.setBackground(surface(CARD, dp(c, 16)));
        clipRounded(card, 16);
        pad(card, 14, 12);
        return card;
    }

    static TextView sectionTitle(Context c, CharSequence title) {
        TextView view = heading(c, title, 12.5f);
        view.setTextColor(ACCENT);
        view.setLetterSpacing(.04f);
        pad(view, 6, 0);
        return view;
    }

    static void enter(View view) {
        view.animate().cancel();
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        view.setAlpha(.78f);
        view.setTranslationY(dp(view.getContext(), 5));
        view.animate().alpha(1f).translationY(0f).setDuration(200)
                .setInterpolator(EASE_EMPHASIZED).start();
    }

    static void buttonSemantics(View view) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }

    static void actionEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : .38f);
    }

    static String str(Context context, int resource, Object... args) {
        return args == null || args.length == 0
                ? context.getString(resource) : context.getString(resource, args);
    }

    static Drawable tinted(Context c, int resource, int tint) {
        Drawable drawable = c.getDrawable(resource);
        if (drawable != null) drawable.setTint(tint);
        return drawable;
    }

    static String size(long n) {
        if (n < 0) return T.s(R.string.size_unknown);
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format(java.util.Locale.ROOT, "%.1f KB", n / 1024.0);
        return String.format(java.util.Locale.ROOT, "%.1f MB", n / 1048576.0);
    }
}
