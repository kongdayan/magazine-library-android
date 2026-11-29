package com.magazinelibrary.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.OverScroller;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Single-page and continuous PDF rendering with zoom, page jump and saved progress. */
public class ReaderActivity extends Activity {
    private Store.Item item;
    private PdfRenderer pdf;
    private PageView pageView;
    private ContinuousView continuousView;
    private TextView pageLabel;
    private FrameLayout viewport;
    private Button modeButton,previousButton,nextButton;
    private LinearLayout pageState;
    private TextView pageStateText, copyProgressText;
    private ProgressBar pageSpinner;
    private Button retryButton;
    private AlertDialog jumpDialog, modeDialog;
    private boolean reopenMode;
    private EditText jumpInput;
    private TextView jumpError;
    private String jumpDraft;
    private boolean jumpInvalid;
    private Bundle pendingJumpEditor;
    private int persistedPage;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private int page, pages;
    private volatile boolean closing;
    private volatile int request;
    private int documentGeneration;
    private File copy;
    private float[] ratios;
    private boolean continuous;
    private boolean initialized;
    private int shownPage = -1;
    private ReadingPosition pendingPosition;
    private LinearLayout controls, topChrome;
    private ProgressBar readerProgress;
    private ChromeAnimator topChromeAnimator, bottomChromeAnimator;
    private boolean readerChromeHidden;
    private ScrollView recoveryPane;
    private boolean pickerPending;
    private String replacementUri, recoveryError;
    private volatile int replacementGeneration;
    private static final int SELECT_REPLACEMENT = 42;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        item = Store.get(this).item(getIntent().getLongExtra("id", -1));
        if (item == null) {
            finish();
            return;
        }
        page = saved == null ? item.page : saved.getInt("page", item.page);
        persistedPage = item.page;
        if (saved != null) {
            jumpDraft = saved.getString("jumpDraft");
            jumpInvalid = saved.getBoolean("jumpInvalid");
            pendingJumpEditor = saved.getBundle("jumpEditor");
            reopenMode = saved.getBoolean("modePickerOpen");
            pickerPending = saved.getBoolean("replacementPicker");
            replacementUri = saved.getString("replacementUri");
            recoveryError = saved.getString("recoveryError");
        }
        continuous = saved == null
                ? getSharedPreferences("settings", 0)
                .getString("readerMode", "single").equals("continuous")
                : saved.getBoolean("continuous");
        pendingPosition = saved == null
                ? ReadingPosition.read(getSharedPreferences("settings", 0).getString("readerViewport." + item.id, null))
                : ReadingPosition.read(saved.getString("readerViewport"));
        if (pendingPosition != null && pendingPosition.page != page) pendingPosition = null;
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        setContentView(root);
        Ui.edgeToEdge(this, root);

        topChrome = Ui.col(this);
        topChrome.setBackgroundColor(Ui.SURFACE);
        root.addView(topChrome);
        LinearLayout top = Ui.row(this);
        Ui.pad(top, 6, 4);
        top.addView(iconButton(R.drawable.ic_previous, getString(R.string.action_back), "readerBack", this::finish));
        TextView title = Ui.heading(this, item.title, 15);
        title.setMaxLines(getResources().getConfiguration().screenHeightDp < 450 ? 1 : 2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setContentDescription(item.title);
        Ui.pad(title, 6, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        modeButton = iconButton(R.drawable.ic_reader_single, getString(R.string.reader_mode), "readerMode", this::chooseMode);
        modeButton.setVisibility(View.INVISIBLE);
        top.addView(modeButton);
        topChrome.addView(top);
        readerProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        readerProgress.setMax(1);
        readerProgress.setProgress(0);
        readerProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        readerProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.CARD_ALT));
        readerProgress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        topChrome.addView(readerProgress, new LinearLayout.LayoutParams(-1, Ui.dp(this, 2)));

        viewport = new FrameLayout(this);
        root.addView(viewport, new LinearLayout.LayoutParams(-1, 0, 1));
        pageView = new PageView(this, this::move);
        continuousView = new ContinuousView(this);
        viewport.addView(pageView, new FrameLayout.LayoutParams(-1, -1));
        viewport.addView(continuousView, new FrameLayout.LayoutParams(-1, -1));
        continuousView.setVisibility(View.GONE);
        pageAccessibility(pageView);
        pageAccessibility(continuousView);
        pageState = Ui.col(this);
        pageState.setGravity(Gravity.CENTER);
        Ui.pad(pageState, 20, 8);
        pageState.setBackground(Ui.surface(Ui.BG, Ui.dp(this, 12)));
        pageSpinner = new ProgressBar(this);
        pageSpinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        pageState.addView(pageSpinner, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        pageStateText = Ui.text(this, getString(R.string.reader_opening), 14, Ui.MUTED);
        pageStateText.setGravity(Gravity.CENTER);
        pageStateText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        pageState.addView(pageStateText, new LinearLayout.LayoutParams(-1, -2));
        copyProgressText = Ui.text(this, "", 12, Ui.MUTED);
        copyProgressText.setTag("readerCopyProgress");copyProgressText.setGravity(Gravity.CENTER);
        copyProgressText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        copyProgressText.setVisibility(View.GONE);
        pageState.addView(copyProgressText, new LinearLayout.LayoutParams(-1, -2));
        retryButton = Ui.button(this, getString(R.string.action_retry), this::render);
        retryButton.setTag("readerRetry");retryButton.setVisibility(View.GONE);
        pageState.addView(retryButton);
        viewport.addView(pageState, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        controls = Ui.row(this);
        controls.setBackgroundColor(Ui.SURFACE);
        Ui.pad(controls, 8, 4);
        previousButton=iconButton(R.drawable.ic_previous,getString(R.string.reader_previous),"readerPrevious",()->move(-1));
        previousButton.setBackground(Ui.insetSurface(this, Ui.CARD_ALT, 999, 4, 4));
        previousButton.setEnabled(false);controls.addView(previousButton);
        pageLabel = Ui.text(this, getString(R.string.reader_opening), 13.5f, Ui.ACCENT_TEXT);
        pageLabel.setTypeface(Ui.medium());
        pageLabel.setGravity(Gravity.CENTER);
        pageLabel.setMinHeight(Ui.dp(this, 48));
        pageLabel.setContentDescription(getString(R.string.reader_opening));
        pageLabel.setEnabled(false);
        pageLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        pageLabel.setTooltipText(getString(R.string.reader_page_accessibility));
        pageLabel.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        pageLabel.setTag("readerPage");pageLabel.setOnClickListener(v -> jump());pageLabel.setFocusable(true);
        pageLabel.setBackground(Ui.insetSurface(this, Ui.ACCENT_SOFT, 999, 8, 5));
        controls.addView(pageLabel, new LinearLayout.LayoutParams(0, -2, 1));
        nextButton=iconButton(R.drawable.ic_next,getString(R.string.reader_next),"readerNext",()->move(1));
        nextButton.setBackground(Ui.insetSurface(this, Ui.CARD_ALT, 999, 4, 4));
        nextButton.setEnabled(false);controls.addView(nextButton);
        root.addView(controls);
        topChromeAnimator = new ChromeAnimator(root, topChrome, true);
        bottomChromeAnimator = new ChromeAnimator(root, controls, false);
        pageView.setTapAction(this::toggleChrome);
        continuousView.setTapAction(this::toggleChrome);

        restoreReplacement();
    }

    private void toggleChrome() {
        boolean hide = !readerChromeHidden;
        readerChromeHidden = hide;
        if (topChromeAnimator != null) topChromeAnimator.setHidden(hide);
        if (bottomChromeAnimator != null) bottomChromeAnimator.setHidden(hide);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                if (hide) {
                    controller.hide(android.view.WindowInsets.Type.systemBars());
                    controller.setSystemBarsBehavior(
                            android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    controller.show(android.view.WindowInsets.Type.systemBars());
                }
            }
        } else if (hide) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    private void restoreReplacement() {
        int generation=++replacementGeneration;pageState(true,false);controls.setVisibility(View.GONE);modeButton.setEnabled(false);
        worker.execute(()->{
            FileRecovery.pruneValidation(this,item.id);FileRecovery.Pending selected=FileRecovery.restore(this,item.id);
            boolean resume=selected!=null&&item.uri.equals(selected.previous);
            if(selected!=null&&!resume)FileRecovery.finish(this,selected);
            main.post(()->{
                if(closing||generation!=replacementGeneration)return;
                if(selected!=null){pickerPending=false;replacementUri=resume?selected.selected:null;if(!resume)page=item.page;}
                if(item.uri.equals(replacementUri)){replacementUri=null;pickerPending=false;}
                if(replacementUri!=null)validateReplacement();else if(pickerPending)showRecovery();else loadDocument();
            });
        });
    }

    private void loadDocument() {
        if (recoveryPane != null) recoveryPane.setVisibility(View.GONE);
        controls.setVisibility(View.GONE);modeButton.setVisibility(View.INVISIBLE);modeButton.setEnabled(false);
        pageState(true, false);
        int generation = ++documentGeneration;
        worker.execute(() -> {
            try {
                closeDocument();
                ReaderCopies.prune(this);
                open(generation);
                int loadedPages = pdf.getPageCount();
                float[] loadedRatios = new float[loadedPages];
                for (int n = 0; n < loadedPages && !closing; n++) {
                    try (PdfRenderer.Page page = pdf.openPage(n)) {
                        loadedRatios[n] = page.getHeight() / (float) page.getWidth();
                    }
                }
                main.post(() -> {
                    if (closing || generation != documentGeneration) return;
                    pages = loadedPages;
                    ratios = loadedRatios;
                    page = Math.max(0, Math.min(page, pages - 1));
                    if (pendingPosition != null && pendingPosition.page != page) pendingPosition = null;
                    controls.setVisibility(View.VISIBLE);modeButton.setVisibility(View.VISIBLE);modeButton.setEnabled(true);
                    setMode(continuous);
                    if (jumpDraft != null) jump();
                    else if (reopenMode) chooseMode();
                });
            } catch (Exception e) {
                closeDocument();
                main.post(() -> {
                    if (closing || generation != documentGeneration) return;
                    showRecovery();
                });
            }
        });
    }

    private void showRecovery() {
        pageState.setVisibility(View.GONE);pageView.setVisibility(View.GONE);
        continuousView.setVisibility(View.GONE);controls.setVisibility(View.GONE);
        modeButton.setVisibility(View.GONE);
        if (recoveryPane != null) viewport.removeView(recoveryPane);
        recoveryPane = new ScrollView(this);recoveryPane.setFillViewport(true);
        LinearLayout body = Ui.col(this);Ui.pad(body, 24, 20);
        TextView heading = Ui.heading(this, getString(R.string.reader_open_failed_title), 22);
        heading.setAccessibilityHeading(true);body.addView(heading);
        TextView message = Ui.text(this, getString(R.string.recovery_explanation), 16, Ui.MUTED);
        Ui.pad(message, 0, 12);body.addView(message);
        if (recoveryError != null) {
            TextView error = Ui.text(this, recoveryError, 15, Ui.INK);
            error.setTag("recoveryError");error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            Ui.pad(error, 0, 12);body.addView(error);
        }
        recoveryAction(body, R.string.recovery_select, "recoverySelect", true, this::chooseReplacement);
        if (CatalogRoutes.site(item.source) && !Names.downloadUrl(item.source))
            recoveryAction(body, R.string.recovery_source, "recoverySource", false, () -> {
                getSharedPreferences("settings", 0).edit().putLong("recoveryBook", item.id).apply();
                startActivity(new Intent(this, MainActivity.class).putExtra("recoverBook", item.id)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                finish();
            });
        recoveryAction(body, R.string.action_retry, "recoveryRetry", false, () -> {
            item = Store.get(this).item(item.id);
            if (item == null) {finish();return;}
            recoveryError = null;loadDocument();
        });
        recoveryPane.addView(body);viewport.addView(recoveryPane, new FrameLayout.LayoutParams(-1, -1));
    }

    private void recoveryAction(LinearLayout body, int label, String tag, boolean primary, Runnable action) {
        Button button = primary ? Ui.primaryButton(this, getString(label), action)
                : Ui.textButton(this, getString(label), action);
        button.setTag(tag);button.setSingleLine(false);button.setMaxLines(5);
        Ui.pad(button, 12, 12);body.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }

    private void chooseReplacement() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {pickerPending = true;startActivityForResult(intent, SELECT_REPLACEMENT);}
        catch (android.content.ActivityNotFoundException error) {
            pickerPending = false;recoveryError = getString(R.string.recovery_picker_unavailable);showRecovery();
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != SELECT_REPLACEMENT) return;
        pickerPending = false;
        if (result != RESULT_OK || data == null || data.getData() == null) {showRecovery();return;}
        Uri selected = data.getData();
        try {
            FileRecovery.retain(this, selected, data.getFlags());
            replacementUri = selected.toString();validateReplacement();
        } catch (SecurityException error) {
            recoveryError = getString(R.string.recovery_file_invalid);showRecovery();
        }
    }

    private void validateReplacement() {
        final String selected = replacementUri, previous = item.uri;
        final int generation=++replacementGeneration;
        if (recoveryPane != null) recoveryPane.setVisibility(View.GONE);
        pageState(true, false);pageStateText.setText(R.string.recovery_checking);controls.setVisibility(View.GONE);modeButton.setEnabled(false);
        worker.execute(() -> {
            File validation = null;
            FileRecovery.Pending pending=null;
            try {
                pending=FileRecovery.remember(this,item.id,previous,selected);
                validation = FileRecovery.validationFile(this,item.id);
                try (InputStream in = getContentResolver().openInputStream(Uri.parse(selected));
                     OutputStream out = new FileOutputStream(validation)) {
                    if (in == null) throw new IOException();
                    byte[] buffer = new byte[65536];int count;
                    while ((count = in.read(buffer)) != -1) {
                        if (closing) throw new IOException();
                        out.write(buffer, 0, count);
                    }
                }
                int count = Files.validate(validation);long size = validation.length();
                FileRecovery.Pending operation=pending;
                main.post(() -> {
                    if (closing||generation!=replacementGeneration) return;
                    Store store = Store.get(this);
                    Store.Item linked = FileRecovery.publish(this,operation,count,size);
                    worker.execute(()->FileRecovery.finish(this,operation));
                    if (linked == null) {
                        replacementUri = null;
                        Store.Item current = store.item(item.id);
                        if (current == null) {finish();return;}
                        item = current;recoveryError = getString(R.string.recovery_changed);showRecovery();return;
                    }
                    Files.cover(this, item.id).delete();item = linked;page = item.page;
                    if (pendingPosition != null && pendingPosition.page != page) pendingPosition = null;
                    replacementUri = null;recoveryError = null;
                    worker.execute(()->FileRecovery.releaseUnused(this,previous));
                    sendBroadcast(new Intent(DownloadService.EVENT).setPackage(getPackageName())
                            .putExtra("id", item.id).putExtra("metadataChanged", true));
                    loadDocument();
                });
            } catch (Exception error) {
                if(!closing&&generation==replacementGeneration){FileRecovery.finish(this,pending);if(pending==null)FileRecovery.releaseUnused(this,selected);}
                main.post(() -> {
                    if (closing||generation!=replacementGeneration) return;
                    replacementUri = null;
                    Store.Item current=Store.get(this).item(item.id);
                    if(current==null){finish();return;}
                    recoveryError=getString(previous.equals(current.uri)?R.string.recovery_file_invalid:R.string.recovery_changed);
                    item=current;showRecovery();
                });
            } finally {FileRecovery.releaseValidation(validation);}
        });
    }

    private Button iconButton(int icon, String label, String tag, Runnable action) {
        Button button = Ui.textButton(this, "", action);
        button.setTag(tag);
        button.setContentDescription(label);
        button.setTooltipText(label);
        button.setMinWidth(Ui.dp(this, 48));button.setMinimumWidth(Ui.dp(this, 48));
        Drawable drawable = getDrawable(icon);
        drawable.setBounds(0, 0, Ui.dp(this, 24), Ui.dp(this, 24));
        button.setCompoundDrawables(drawable, null, null, null);
        button.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        return button;
    }

    private void pageAccessibility(View view) {
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        view.setFocusable(true);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.ImageView.class.getName());
                info.setScrollable(pages > 1);
                if (page > 0) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, getString(R.string.reader_previous)));
                if (page + 1 < pages) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, getString(R.string.reader_next)));
            }
            @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (!closing && pages > 0) {
                    if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD && page + 1 < pages) { move(1);return true; }
                    if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD && page > 0) { move(-1);return true; }
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
    }

    private void pageState(boolean loading, boolean failed) {
        copyProgressText.setVisibility(View.GONE);
        pageState.setVisibility(loading || failed ? View.VISIBLE : View.GONE);
        pageSpinner.setVisibility(loading ? View.VISIBLE : View.GONE);
        retryButton.setVisibility(failed ? View.VISIBLE : View.GONE);
        pageStateText.setText(failed ? getString(R.string.reader_page_retry)
                : pages > 0 ? getString(R.string.reader_page_loading, page + 1, pages) : getString(R.string.reader_opening));
    }

    private void closeDocument() {
        try {if (pdf != null) pdf.close();}
        finally {pdf = null;ReaderCopies.release(copy);copy = null;}
    }

    private long sourceBytes() {
        try (android.database.Cursor cursor = getContentResolver().query(Uri.parse(item.uri),
                new String[]{android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0);
        } catch (Exception ignored) {}
        return -1;
    }

    private void copyProgress(int generation, long done, long total) {
        main.post(() -> {
            if (closing || generation != documentGeneration) return;
            String phase = getString(R.string.reader_preparing);
            if (!phase.contentEquals(pageStateText.getText())) pageStateText.setText(phase);
            copyProgressText.setText(Ui.size(done) + (total > 0 ? " / " + Ui.size(total) : ""));
            copyProgressText.setVisibility(View.VISIBLE);
        });
    }

    private void open(int generation) throws Exception {
        ParcelFileDescriptor fd = getContentResolver()
                .openFileDescriptor(Uri.parse(item.uri), "r");
        if (fd == null) throw new IOException(getString(R.string.reader_open_failed));
        try {
            pdf = new PdfRenderer(fd);
            return;
        } catch (Exception e) {
            fd.close();
        }
        copy = ReaderCopies.create(this, item.id);
        long total = sourceBytes(), done = 0, last = 0;
        copyProgress(generation, done, total);
        try (InputStream in = getContentResolver().openInputStream(Uri.parse(item.uri));
             OutputStream out = new FileOutputStream(copy)) {
            if (in == null) throw new IOException(getString(R.string.reader_open_failed));
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (closing) throw new IOException(getString(R.string.error_read_closed));
                out.write(buffer, 0, n);
                done += n;
                long now = android.os.SystemClock.uptimeMillis();
                if (now - last >= 200) {copyProgress(generation, done, total);last = now;}
            }
        }
        copyProgress(generation, done, total);
        ParcelFileDescriptor local = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY);
        try {pdf = new PdfRenderer(local);}
        catch (Exception error) {local.close();throw error;}
    }

    private void chooseMode() {
        if (modeDialog != null) return;
        reopenMode = false;
        android.widget.RadioGroup choices = new android.widget.RadioGroup(this);
        choices.setOrientation(LinearLayout.VERTICAL);Ui.pad(choices, 16, 8);
        int single = View.generateViewId(), scrolling = View.generateViewId();
        for (int id : new int[]{single, scrolling}) {
            android.widget.RadioButton choice = new android.widget.RadioButton(this);
            choice.setId(id);choice.setText(id == single ? R.string.reader_single : R.string.reader_continuous);
            choice.setTextSize(16);choice.setTextColor(Ui.INK);choice.setMinHeight(Ui.dp(this, 48));
            choice.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.GREEN));
            Ui.pad(choice, 8, 10);
            choices.addView(choice, new android.widget.RadioGroup.LayoutParams(-1, -2));
        }
        choices.check(continuous ? scrolling : single);
        ScrollView body = new ScrollView(this);body.addView(choices);
        AlertDialog dialog = Ui.dialog(this).setTitle(R.string.reader_mode)
                .setView(body).setNegativeButton(R.string.action_close, null).create();
        modeDialog = dialog;
        for (int n = 0; n < choices.getChildCount(); n++) {
            View choice = choices.getChildAt(n);
            choice.setOnClickListener(v -> {
                setMode(v.getId() == scrolling);
                getSharedPreferences("settings", 0).edit()
                        .putString("readerMode", v.getId() == scrolling ? "continuous" : "single").apply();
                dialog.dismiss();
            });
        }
        dialog.setOnDismissListener(d -> {if (modeDialog == dialog) modeDialog = null;});
        dialog.show();
    }

    void setMode(boolean mode) {
        if (initialized && continuous == mode) return;
        ReadingPosition position = initialized ? readingPosition() : pendingPosition;
        continuous = mode;
        initialized = pages > 0;
        pendingPosition = position;
        ++request;
        pageView.clear();
        shownPage = -1;
        continuousView.clear();
        pageView.setVisibility(mode ? View.GONE : View.VISIBLE);
        continuousView.setVisibility(mode ? View.VISIBLE : View.GONE);
        Drawable modeIcon = getDrawable(mode ? R.drawable.ic_reader_continuous : R.drawable.ic_reader_single);
        modeIcon.setBounds(0, 0, Ui.dp(this, 24), Ui.dp(this, 24));
        modeButton.setCompoundDrawables(modeIcon, null, null, null);
        String modeLabel = getString(R.string.reader_mode_selected,
                getString(mode ? R.string.reader_continuous : R.string.reader_single));
        modeButton.setContentDescription(modeLabel);modeButton.setTooltipText(modeLabel);
        if (mode && pages > 0) pageState(false, false);
        if (pages > 0) {
            updatePage(page);
            if (mode) {
                continuousView.configure(ratios);
                if (position != null) continuousView.restore(position);
                else continuousView.go(page);
                pendingPosition = null;
                updatePage(page);
            } else {
                render();
            }
        }
    }

    private void move(int delta) {
        goToPage(Math.max(0, Math.min(pages - 1, page + delta)));
    }

    void goToPage(int target) {
        if (pages <= 0) return;
        int selected = Math.max(0, Math.min(pages - 1, target));
        pendingPosition = null;
        if (selected == page && !continuous) shownPage = -1;
        updatePage(selected);
        if (continuous) {
            continuousView.go(selected);
            updatePage(selected);
        } else {
            render();
        }
    }

    private void jump() {
        if (pages <= 0 || jumpDialog != null) return;
        Bundle restored = pendingJumpEditor;
        pendingJumpEditor = null;
        jumpInput = new EditText(this);
        jumpInput.setTag("readerJumpInput");
        jumpInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        jumpInput.setSingleLine(true);
        jumpInput.setMinHeight(Ui.dp(this, 48));
        jumpInput.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        jumpInput.setContentDescription(getString(R.string.reader_page_prompt, pages));
        jumpInput.setText(jumpDraft == null ? String.valueOf(page + 1) : jumpDraft);
        restoreJumpSelection(jumpInput, restored);
        jumpError = Ui.text(this, getString(R.string.reader_page_invalid, pages), 14, Ui.DANGER);
        jumpError.setTag("readerJumpError");
        jumpError.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        jumpError.setVisibility(jumpInvalid ? View.VISIBLE : View.GONE);
        jumpInput.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view, info);
                info.setContentInvalid(jumpInvalid);
                if (jumpInvalid) info.setError(jumpError.getText());
            }
        });
        LinearLayout form = Ui.col(this);Ui.pad(form, 20, 8);
        TextView heading = Ui.heading(this, getString(R.string.reader_page_prompt, pages), 16);
        heading.setTag("readerJumpHeading");Ui.pad(heading, 20, 12);
        jumpInput.setId(View.generateViewId());heading.setLabelFor(jumpInput.getId());
        form.addView(jumpInput, new LinearLayout.LayoutParams(-1, -2));
        form.addView(jumpError, new LinearLayout.LayoutParams(-1, -2));
        ScrollView body = new ScrollView(this);body.setFillViewport(false);body.addView(form);
        jumpInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                jumpInvalid = false;jumpError.setVisibility(View.GONE);
            }
            public void afterTextChanged(Editable text) {}
        });
        AlertDialog dialog = Ui.dialog(this).setCustomTitle(heading)
                .setView(body).setPositiveButton(R.string.reader_go, null)
                .setNegativeButton(R.string.action_cancel, (d, w) -> {jumpDraft = null;jumpInvalid = false;}).create();
        jumpDialog = dialog;
        Runnable submit = () -> {
            try {
                int selected = Integer.parseInt(jumpInput.getText().toString().trim());
                if (selected < 1 || selected > pages) throw new NumberFormatException();
                getSystemService(InputMethodManager.class).hideSoftInputFromWindow(jumpInput.getWindowToken(), 0);
                jumpDraft = null;jumpInvalid = false;goToPage(selected - 1);dialog.dismiss();
            } catch (NumberFormatException invalid) {
                jumpInvalid = true;jumpError.setVisibility(View.VISIBLE);
                jumpInput.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
                android.graphics.Rect available = new android.graphics.Rect();
                dialog.getWindow().getDecorView().getWindowVisibleDisplayFrame(available);
                if (available.height() / getResources().getDisplayMetrics().density < 240) {
                    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(jumpInput.getWindowToken(), 0);
                }
            }
        };
        jumpInput.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_GO) {submit.run();return true;}return false;
        });
        dialog.setOnCancelListener(d -> {jumpDraft = null;jumpInvalid = false;});
        dialog.setOnDismissListener(d -> {if (jumpDialog == dialog) jumpDialog = null;});
        dialog.setOnShowListener(d -> {
            Button go = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            go.setOnClickListener(v -> submit.run());
            if (getResources().getConfiguration().fontScale >= 1.4f) {
                go.setText("");go.setContentDescription(getString(R.string.reader_go));
                go.setTooltipText(getString(R.string.reader_go));
                Drawable icon = getDrawable(R.drawable.ic_next);
                icon.setBounds(0, 0, Ui.dp(this, 24), Ui.dp(this, 24));
                go.setCompoundDrawables(icon, null, null, null);
                go.setMinWidth(Ui.dp(this, 48));go.setMinimumWidth(Ui.dp(this, 48));
            }
        });
        boolean keyboard = restored == null || restored.getBoolean("keyboard");
        boolean focus = restored == null || restored.getBoolean("focus");
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | (keyboard ? WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                : WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN));
        if (focus) jumpInput.requestFocus();
        dialog.show();
        EditText input = jumpInput;
        input.post(() -> {
            if (closing || jumpDialog != dialog) return;
            if (focus) input.requestFocus();
            restoreJumpSelection(input, restored);
            if (keyboard) requestJumpKeyboard(dialog, input);
        });
        View decor = dialog.getWindow().getDecorView();
        decor.setAccessibilityPaneTitle(getString(R.string.reader_jump_title));
        decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (!dialog.isShowing()) return;
            android.graphics.Rect available = new android.graphics.Rect();
            decor.getWindowVisibleDisplayFrame(available);
            // Keep the input and native actions reachable when the IME leaves little height.
            heading.setVisibility(available.height() / getResources().getDisplayMetrics().density < 240
                    ? View.GONE : View.VISIBLE);
        });
    }

    private void restoreJumpSelection(EditText input, Bundle state) {
        int length = input.length();
        int start = state == null ? 0 : Math.max(0, Math.min(length, state.getInt("start", 0)));
        int end = state == null ? length : Math.max(0, Math.min(length, state.getInt("end", length)));
        input.setSelection(Math.min(start, end), Math.max(start, end));
    }

    private boolean jumpKeyboardVisible() {
        android.view.WindowInsets insets = jumpInput.getRootWindowInsets();
        if (android.os.Build.VERSION.SDK_INT >= 30)
            return insets != null && insets.isVisible(android.view.WindowInsets.Type.ime());
        android.graphics.Rect frame = new android.graphics.Rect();
        jumpInput.getWindowVisibleDisplayFrame(frame);
        return jumpInput.getRootView().getHeight() - frame.height() > Ui.dp(this, 160);
    }

    private void requestJumpKeyboard(AlertDialog dialog, EditText input) {
        input.requestFocus();
        Runnable show = () -> {
            if (!closing && jumpDialog == dialog && input.isShown() && input.hasFocus() && input.hasWindowFocus())
                getSystemService(InputMethodManager.class).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        };
        if (input.hasWindowFocus()) input.post(show);
        else input.getViewTreeObserver().addOnWindowFocusChangeListener(new android.view.ViewTreeObserver.OnWindowFocusChangeListener() {
            @Override public void onWindowFocusChanged(boolean focused) {
                if (!focused) return;
                if (input.getViewTreeObserver().isAlive()) input.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
                input.post(show);
            }
        });
    }

    private void updatePage(int target) {
        page = target;
        previousButton.setEnabled(target > 0);nextButton.setEnabled(target + 1 < pages);
        previousButton.setAlpha(target > 0 ? 1f : .35f);nextButton.setAlpha(target + 1 < pages ? 1f : .35f);
        pageLabel.setEnabled(true);
        pageLabel.setText(getString(R.string.reader_page_counter, target + 1, pages));
        if (readerProgress != null) {
            readerProgress.setMax(Math.max(1, pages));
            readerProgress.setProgress(pages > 0 ? target + 1 : 0);
        }
        pageLabel.setContentDescription(getString(R.string.reader_page_position, target + 1, pages));
        String description = getString(R.string.reader_pdf_page, target + 1, pages);
        pageView.setContentDescription(description);continuousView.setContentDescription(description);
        if (target != persistedPage) {
            ContentValues values = new ContentValues();values.put("page", target);
            Store.get(this).update(item.id, values);persistedPage = target;
        }
    }

    private Bitmap bitmap(int target, int width, int maxPixels) {
        try (PdfRenderer.Page page = pdf.openPage(target)) {
            float aspect = page.getHeight() / (float) page.getWidth();
            width = Math.max(1, Math.min(width, (int) Math.sqrt(maxPixels / aspect)));
            int height = Math.max(1, Math.round(width * aspect));
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return bitmap;
        }
    }

    private void render() {
        int target = page, version = ++request;
        ReadingPosition position = pendingPosition != null && pendingPosition.page == target
                ? pendingPosition : shownPage == target ? pageView.position(target) : null;
        pageState(true, false);
        pageView.setVisibility(View.INVISIBLE);
        int width = Math.min(2200, getResources().getDisplayMetrics().widthPixels * 2);
        worker.execute(() -> {
            if (closing || version != request || pdf == null) return;
            try {
                Bitmap bitmap = bitmap(target, width, 8000000);
                main.post(() -> {
                    if (closing || version != request) {
                        bitmap.recycle();
                        return;
                    }
                    pageView.show(bitmap, position);
                    shownPage = target;
                    pendingPosition = null;
                    pageView.setVisibility(View.VISIBLE);
                    pageState(false, false);
                    updatePage(target);
                });
            } catch (Exception | OutOfMemoryError e) {
                main.post(() -> {
                    if (!closing && version == request) {
                        pageState(false, true);
                    }
                });
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("page", page);
        out.putBoolean("continuous", continuous);
        out.putBoolean("modePickerOpen", modeDialog != null && modeDialog.isShowing());
        out.putBoolean("replacementPicker", pickerPending);
        out.putString("replacementUri", replacementUri);
        out.putString("recoveryError", recoveryError);
        ReadingPosition position = readingPosition();
        if (position != null) out.putString("readerViewport", position.json());
        if (pendingJumpEditor != null) {
            out.putString("jumpDraft", jumpDraft);
            out.putBoolean("jumpInvalid", jumpInvalid);
            out.putBundle("jumpEditor", pendingJumpEditor);
        } else if (jumpDialog != null && jumpDialog.isShowing()) {
            out.putString("jumpDraft", jumpInput.getText().toString());
            out.putBoolean("jumpInvalid", jumpInvalid);
            Bundle editor = new Bundle();
            editor.putInt("start", jumpInput.getSelectionStart());
            editor.putInt("end", jumpInput.getSelectionEnd());
            editor.putBoolean("focus", jumpInput.hasFocus());
            editor.putBoolean("keyboard", jumpInput.hasFocus() && jumpKeyboardVisible());
            out.putBundle("jumpEditor", editor);
        }
    }

    private ReadingPosition readingPosition() {
        if (pendingPosition != null) return pendingPosition;
        if (!initialized || pages <= 0) return null;
        return continuous ? continuousView.position() : shownPage == page ? pageView.position(page) : null;
    }

    @Override protected void onStop() {
        ReadingPosition position = readingPosition();
        if (item != null && position != null)
            getSharedPreferences("settings", 0).edit().putString("readerViewport." + item.id, position.json()).apply();
        super.onStop();
    }

    /** PDF coordinates at the viewport centre, independent of rendered bitmap dimensions. */
    private static final class ReadingPosition {
        final int page;
        final float zoom, x, y;
        ReadingPosition(int page, float zoom, float x, float y) {
            this.page = page;this.zoom = zoom;this.x = x;this.y = y;
        }
        String json() {
            try {return new org.json.JSONObject().put("page", page).put("zoom", zoom).put("x", x).put("y", y).toString();}
            catch (org.json.JSONException ignored) {return null;}
        }
        static ReadingPosition read(String text) {
            if (text == null) return null;
            try {
                org.json.JSONObject data = new org.json.JSONObject(text);
                int page = data.getInt("page");float zoom = (float)data.getDouble("zoom"), x = (float)data.getDouble("x"), y = (float)data.getDouble("y");
                if (page < 0 || !Float.isFinite(zoom) || zoom < 1 || zoom > 5
                        || !Float.isFinite(x) || x < 0 || x > 1 || !Float.isFinite(y) || Math.abs(y) > 10000) return null;
                return new ReadingPosition(page, zoom, x, y);
            } catch (org.json.JSONException ignored) {return null;}
        }
    }

    @Override protected void onDestroy() {
        closing = true;
        ++request;
        main.removeCallbacksAndMessages(null);
        if (jumpDialog != null) jumpDialog.dismiss();
        if (modeDialog != null) modeDialog.dismiss();
        if (pageView != null) pageView.clear();
        if (continuousView != null) continuousView.clear();
        worker.execute(() -> {
            closeDocument();
            if (isFinishing() && replacementUri != null) {FileRecovery.cancelPending(this,item.id);FileRecovery.releaseUnused(this,replacementUri);}
        });
        worker.shutdown();
        super.onDestroy();
    }

    int currentPage() {
        return page;
    }

    int cachedPages() {
        return continuousView.cache.size();
    }

    boolean isContinuous() {
        return continuous;
    }

    final class ContinuousView extends View {
        private final LinkedHashMap<Integer, Bitmap> cache =
                new LinkedHashMap<>(8, 0.75f, true);
        private final Set<Integer> pending = new HashSet<>(), failed = new HashSet<>();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF rect = new RectF();
        private float[] offsets = new float[0];
        private float[] aspects = new float[0];
        private float position, zoom = 1, pan;
        private volatile int generation;
        private long bytes;
        private int pendingTarget = -1;
        private ReadingPosition pendingViewport;
        private final OverScroller scroller;
        private final GestureDetector gestures;
        private final ScaleGestureDetector scale;
        private Runnable tapAction;

        ContinuousView(Context c) {
            super(c);
            setBackgroundColor(Ui.SURFACE);
            scroller = new OverScroller(c);
            gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                public boolean onDown(MotionEvent e) {
                    scroller.forceFinished(true);
                    return true;
                }

                public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    if (!scale.isInProgress()) {
                        pan -= dx;
                        if (zoom == 1) pan = 0;
                        position += dy;
                        clamp();
                        changed();
                    }
                    return true;
                }

                public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                    scroller.fling(0, (int) position, 0, (int) -vy, 0, 0, 0, (int) maxScroll());
                    postInvalidateOnAnimation();
                    return true;
                }

                public boolean onDoubleTap(MotionEvent e) {
                    rescale(zoom > 1 ? 1 : 2, e.getY());
                    return true;
                }

                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (tapAction != null) tapAction.run();
                    return true;
                }
            });
            scale = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                public boolean onScale(ScaleGestureDetector d) {
                    rescale(Math.max(1, Math.min(4, zoom * d.getScaleFactor())), d.getFocusY());
                    return true;
                }
            });
        }

        void setTapAction(Runnable action) {
            tapAction = action;
        }

        void configure(float[] data) {
            aspects = data;
            zoom = 1;
            pan = 0;
            layoutPages();
        }

        void layoutPages() {
            offsets = new float[aspects.length + 1];
            float width = Math.max(1, getWidth() - Ui.dp(getContext(), 12));
            for (int n = 0; n < aspects.length; n++) {
                offsets[n + 1] = offsets[n] + width * aspects[n] + Ui.dp(getContext(), 8);
            }
        }

        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            ReadingPosition previous = pendingViewport != null ? pendingViewport
                    : pendingTarget < 0 ? position(oldw, oldh) : null;
            int target = pendingTarget >= 0 ? pendingTarget : page;
            clear();
            layoutPages();
            if (previous != null) restore(previous);
            else go(target);
        }

        ReadingPosition position() {return pendingViewport != null ? pendingViewport : position(getWidth(), getHeight());}
        private ReadingPosition position(int width, int height) {
            if (width <= 0 || height <= 0 || page < 0 || page >= aspects.length || offsets.length <= page) return null;
            float paper = Math.max(1, width - Ui.dp(getContext(), 12)) * zoom;
            return new ReadingPosition(page, zoom, .5f - pan / paper,
                    (position + height / 2f - offsets[page] * zoom) / (paper * aspects[page]));
        }
        void restore(ReadingPosition state) {
            if (state.page < 0 || state.page >= aspects.length) return;
            if (getWidth() == 0 || getHeight() == 0) {pendingViewport = state;pendingTarget = -1;return;}
            pendingViewport = null;pendingTarget = -1;
            generation++;pending.clear();failed.clear();scroller.forceFinished(true);
            zoom = Math.max(1, Math.min(4, state.zoom));
            float width = (getWidth() - Ui.dp(getContext(), 12)) * zoom;
            pan = (.5f - state.x) * width;
            position = offsets[state.page] * zoom + width * aspects[state.page] * state.y - getHeight() / 2f;
            clamp();updatePage(state.page);invalidate();
        }

        void go(int target) {
            if (target < 0 || target >= aspects.length) return;
            pendingViewport = null;
            if (getWidth() == 0 || getHeight() == 0) {
                pendingTarget = target;
                return;
            }
            pendingTarget = -1;
            generation++;
            pending.clear();
            failed.clear();
            scroller.forceFinished(true);
            position = offsets[target] * zoom;
            clamp();
            // A short last page may share the viewport with its predecessor.
            // Keep the explicit destination; only user scrolling changes the reading page.
            updatePage(target);
            invalidate();
        }

        private float maxScroll() {
            return offsets.length < 2 ? 0
                    : Math.max(0, offsets[offsets.length - 1] * zoom - getHeight());
        }

        private void clamp() {
            position = Math.max(0, Math.min(maxScroll(), position));
            float bound = Math.max(0, (getWidth() - Ui.dp(getContext(), 12)) * zoom - getWidth()) / 2;
            pan = Math.max(-bound, Math.min(bound, pan));
        }

        private int at(float y) {
            if (aspects.length == 0) return 0;
            int lo = 0, hi = aspects.length - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) / 2;
                if (offsets[mid] <= y) lo = mid;
                else hi = mid - 1;
            }
            return lo;
        }

        private void changed() {
            if (closing || !continuous) return;
            if (aspects.length > 0) {
                int top = maxScroll() > 0 && position >= maxScroll() - 1
                        ? aspects.length - 1 : at((position + Ui.dp(getContext(), 12)) / zoom);
                if (top != page) updatePage(top);
            }
            invalidate();
        }

        private void rescale(float next, float focus) {
            float factor = next / zoom;
            position = (position + focus) * factor - focus;
            zoom = next;
            if (zoom == 1) pan = 0;
            clamp();
            changed();
        }

        public void computeScroll() {
            if (scroller.computeScrollOffset()) {
                position = scroller.getCurrY();
                clamp();
                changed();
                postInvalidateOnAnimation();
            }
        }

        protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (aspects.length == 0) return;
            int first = at(position / zoom), last = at((position + getHeight()) / zoom);
            float width = (getWidth() - Ui.dp(getContext(), 12)) * zoom,
                    left = (getWidth() - width) / 2 + pan;
            for (int n = first; n <= last; n++) {
                float y = offsets[n] * zoom - position,
                        h = (getWidth() - Ui.dp(getContext(), 12)) * aspects[n] * zoom;
                rect.set(left, y, left + width, y + h);
                paint.setColor(Color.WHITE);
                c.drawRect(rect, paint);
                Bitmap bitmap = cache.get(n);
                if (bitmap != null) {
                    c.drawBitmap(bitmap, null, rect, paint);
                } else {
                    paint.setColor(Ui.MUTED);
                    paint.setTextSize(Ui.dp(getContext(), 15));
                    c.drawText(getContext().getString(R.string.reader_page_placeholder, n + 1,
                                    getContext().getString(failed.contains(n)
                                            ? R.string.reader_page_failed_short
                                            : R.string.reader_page_loading_short)),
                            Ui.dp(getContext(), 20),
                            Math.max(Ui.dp(getContext(), 30), y + Ui.dp(getContext(), 35)), paint);
                }
                requestPage(n);
            }
            if (last + 1 < aspects.length) requestPage(last + 1);
            if (first > 0) requestPage(first - 1);
        }

        private void requestPage(int target) {
            if (closing || !continuous || cache.containsKey(target)
                    || pending.contains(target) || failed.contains(target)) return;
            pending.add(target);
            int token = generation;
            int width = Math.min(1600, Math.max(600, getWidth()));
            worker.execute(() -> {
                if (closing || token != generation) return;
                try {
                    Bitmap bitmap = bitmap(target, width, 2000000);
                    main.post(() -> {
                        if (closing || token != generation || !continuous) {
                            bitmap.recycle();
                            return;
                        }
                        pending.remove(target);
                        int first = at(position / zoom), last = at((position + getHeight()) / zoom);
                        if (target < first - 1 || target > last + 1) {
                            bitmap.recycle();
                            return;
                        }
                        cache.put(target, bitmap);
                        bytes += bitmap.getAllocationByteCount();
                        trim(first, last);
                        invalidate();
                    });
                } catch (Exception | OutOfMemoryError e) {
                    main.post(() -> {
                        if (token == generation && !closing) {
                            pending.remove(target);
                            failed.add(target);
                            invalidate();
                        }
                    });
                }
            });
        }

        private void trim(int first, int last) {
            Iterator<Map.Entry<Integer, Bitmap>> iterator = cache.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, Bitmap> entry = iterator.next();
                if (entry.getKey() < first - 1 || entry.getKey() > last + 1) {
                    bytes -= entry.getValue().getAllocationByteCount();
                    entry.getValue().recycle();
                    iterator.remove();
                }
            }
            while ((bytes > 24000000 || cache.size() > 8) && cache.size() > 1) {
                Integer victim = null;
                for (Integer key : cache.keySet()) {
                    if (key < first || key > last) {
                        victim = key;
                        break;
                    }
                }
                if (victim == null) victim = cache.keySet().iterator().next();
                Bitmap bitmap = cache.remove(victim);
                bytes -= bitmap.getAllocationByteCount();
                bitmap.recycle();
            }
        }

        void clear() {
            scroller.forceFinished(true);
            generation++;
            pending.clear();
            failed.clear();
            for (Bitmap bitmap : cache.values()) bitmap.recycle();
            cache.clear();
            bytes = 0;
        }

        public boolean onTouchEvent(MotionEvent e) {
            scale.onTouchEvent(e);
            gestures.onTouchEvent(e);
            if (e.getActionMasked() == MotionEvent.ACTION_UP) performClick();
            return true;
        }

        public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    interface Turn {
        void page(int delta);
    }

    @android.annotation.SuppressLint("ViewConstructor")
    static class PageView extends View {
        private Bitmap bitmap;
        private ReadingPosition pendingViewport;
        private float zoom = 1, dx, dy, lastX, lastY, downX, downY;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF destination = new RectF();
        private final ScaleGestureDetector scale;
        private final GestureDetector gestures;
        private final Turn turn;
        private Runnable tapAction;

        PageView(Context c, Turn turn) {
            super(c);
            this.turn = turn;
            setBackgroundColor(Ui.SURFACE);
            scale = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                public boolean onScale(ScaleGestureDetector d) {
                    zoom = Math.max(1, Math.min(5, zoom * d.getScaleFactor()));
                    if (zoom == 1) dx = dy = 0;
                    invalidate();
                    return true;
                }
            });
            gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                public boolean onDoubleTap(MotionEvent e) {
                    zoom = zoom > 1 ? 1 : 2;
                    dx = dy = 0;
                    invalidate();
                    return true;
                }

                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (tapAction != null) tapAction.run();
                    return true;
                }
            });
        }

        void setTapAction(Runnable action) {
            tapAction = action;
        }

        void show(Bitmap bitmap, ReadingPosition position) {
            Bitmap old = this.bitmap;
            this.bitmap = bitmap;
            pendingViewport = null;
            zoom = 1;
            dx = dy = 0;
            if (position != null) restore(position);
            invalidate();
            if (old != null) old.recycle();
        }

        void clear() {
            pendingViewport = null;
            if (bitmap != null) {
                bitmap.recycle();
                bitmap = null;
            }
        }

        float testZoom() {
            return zoom;
        }

        ReadingPosition position(int page) {
            return pendingViewport != null ? new ReadingPosition(page, pendingViewport.zoom, pendingViewport.x, pendingViewport.y)
                    : position(page, getWidth(), getHeight());
        }
        private ReadingPosition position(int page, int width, int height) {
            if (bitmap == null || width <= 0 || height <= 0) return null;
            float fit = Math.min((width - 16f) / bitmap.getWidth(), (height - 16f) / bitmap.getHeight());
            return new ReadingPosition(page, zoom, .5f - dx / (bitmap.getWidth() * fit * zoom),
                    .5f - dy / (bitmap.getHeight() * fit * zoom));
        }
        private void restore(ReadingPosition state) {
            if (getWidth() <= 0 || getHeight() <= 0) {pendingViewport = state;return;}
            pendingViewport = null;
            zoom = Math.max(1, Math.min(5, state.zoom));
            float fit = Math.min((getWidth() - 16f) / bitmap.getWidth(), (getHeight() - 16f) / bitmap.getHeight());
            dx = (.5f - state.x) * bitmap.getWidth() * fit * zoom;
            dy = (.5f - state.y) * bitmap.getHeight() * fit * zoom;
        }
        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            ReadingPosition state = pendingViewport != null ? pendingViewport : position(0, oldw, oldh);
            if (state != null) restore(state);
        }

        protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (bitmap == null) return;
            float fit = Math.min((getWidth() - 16f) / bitmap.getWidth(),
                    (getHeight() - 16f) / bitmap.getHeight());
            float w = bitmap.getWidth() * fit * zoom, h = bitmap.getHeight() * fit * zoom;
            dx = Math.max(-Math.max(0, (w - getWidth()) / 2),
                    Math.min(Math.max(0, (w - getWidth()) / 2), dx));
            dy = Math.max(-Math.max(0, (h - getHeight()) / 2),
                    Math.min(Math.max(0, (h - getHeight()) / 2), dy));
            destination.set((getWidth() - w) / 2 + dx,
                    (getHeight() - h) / 2 + dy,
                    (getWidth() + w) / 2 + dx,
                    (getHeight() + h) / 2 + dy);
            c.drawBitmap(bitmap, null, destination, paint);
        }

        public boolean onTouchEvent(MotionEvent e) {
            gestures.onTouchEvent(e);
            scale.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    lastX = downX = e.getX();
                    lastY = downY = e.getY();
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (!scale.isInProgress() && zoom > 1 && e.getPointerCount() == 1) {
                        dx += e.getX() - lastX;
                        dy += e.getY() - lastY;
                        invalidate();
                    }
                    lastX = e.getX();
                    lastY = e.getY();
                }
                case MotionEvent.ACTION_UP -> {
                    float x = e.getX() - downX, y = e.getY() - downY;
                    if (zoom == 1 && Math.abs(x) > Ui.dp(getContext(), 80)
                            && Math.abs(x) > Math.abs(y) * 1.5) {
                        turn.page(x < 0 ? 1 : -1);
                    }
                    performClick();
                }
            }
            return true;
        }

        public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
