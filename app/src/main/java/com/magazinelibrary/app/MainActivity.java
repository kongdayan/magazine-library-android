package com.magazinelibrary.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Switch;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Discover, library, downloads and settings, with the site rendered in a system WebView. */
public class MainActivity extends Activity {
    static final String HOME = "https://magazinelib.com/";

    private Store store;
    private SharedPreferences prefs;
    private LinearLayout root, header, browserPane, listPane;
    private TextView brand;
    private LinearLayout librarySearchBar;
    private EditText librarySearch;
    private Button libraryClear;
    private FrameLayout content;
    private ScrollView scroll;
    private LibraryPane libraryPane;
    private Bundle libraryState;
    private WebView web;
    private TextView browserStatus;
    private ProgressBar webProgress;
    private NativeCatalog catalog;
    private AlertDialog inputDialog;
    private LinearLayout recoveryBar;
    private AlertDialog recoveryDialog;
    private String recoveryUrl, recoveryTitle, recoverySource;
    private LinearLayout browserToolbar;
    private boolean browserVisible;
    private TextView headerSubtitle;
    private ChromeAnimator headerChrome, navChrome;
    private ImmersiveScroll immersive;
    private boolean chromeHidden;
    private LinearLayout verificationCard;
    private TextView verificationTitle, verificationMessage, verificationStatus;
    private ProgressBar verificationSpinner;
    private Runnable verifyPoll;
    private int verifyChecks, verifyClearCount;
    private boolean verificationResumed;
    private String verificationHost = "";
    private long verificationShownAt;
    private final Map<String, Integer> scrollPositions = new HashMap<>();
    private String renderedTab = "";
    private String currentTab = "discover", libraryQuery = "";
    private long verifyingId = -1;
    private long pendingFolderJob = -1;
    private String allowedVerification = "";
    private String browserEvents = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean registered, resumedOnce;
    private Runnable clearBackCallback=()->{};
    private TextView cleanupSummary;
    private int cleanupSummaryGeneration;
    private final ExecutorService fileWorker = Executors.newSingleThreadExecutor();
    private Click clicked, touchSelection;
    private String capturedKey = "";
    private int touchToken;
    private float touchStartX, touchStartY;
    private long touchStarted;
    private boolean touchMoved, touchRead;
    private final java.util.Set<Long> libraryVisibleIds=new java.util.HashSet<>();
    private final LinkedHashMap<Long,DownloadRow> downloadRows=new LinkedHashMap<>();
    private static final class DownloadRow {
        final TextView title,size,status;final ProgressBar progress;
        DownloadRow(TextView title,TextView size,TextView status,ProgressBar progress){this.title=title;this.size=size;this.status=status;this.progress=progress;}
    }

    private static class Click {
        String url, title, source, key;

        Click(String url, String title, String source, String key) {
            this.url = url;
            this.title = Names.clickedTitle(title, url, Names.fromUrl(url));
            this.source = source;
            this.key = key;
        }
    }

    private final BroadcastReceiver updates = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            if(intent.getBooleanExtra("cleanupChanged",false)){if(currentTab.equals("settings"))refreshCleanupSummary();return;}
            Store.Item job = store.item(intent.getLongExtra("id", -1));
            if (currentTab.equals("downloads")) {
                refreshDownloadRows();
            } else if(currentTab.equals("library")) {
                long id = intent.getLongExtra("id", -1);
                boolean metadata = intent.getBooleanExtra("metadataChanged", false);
                boolean membership = id < 0 || (job != null && job.replaces == 0 && Store.READY.equals(job.status)) != libraryVisibleIds.contains(id);
                if (metadata || membership) {
                    if (libraryPane != null) libraryPane.invalidateCover(id);
                    renderList();
                }
            } else if (!currentTab.equals("discover")) {
                return;
            } else if (job != null && (Store.WAITING.equals(job.status) || Store.AUTH.equals(job.status))
                    && verifyingId != job.id && verifyingId < 0) {
                beginVerification(job, Store.AUTH.equals(job.status));
            } else if (job != null && catalog != null && catalog.snapshot() != null
                    && job.source.equals(catalog.snapshot().optString("url"))) {
                if (Store.READY.equals(job.status)) {
                    catalog.downloadStatus(getString(R.string.downloads_finished_toast));
                } else if (Store.FAILED.equals(job.status)) {
                    catalog.downloadStatus(getString(R.string.downloads_failed_toast));
                } else if (Store.SAVE_FAILED.equals(job.status)) {
                    catalog.downloadStatus(getString(R.string.downloads_save_pending_note));
                }
            }
        }
    };

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(base));
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if(Build.VERSION.SDK_INT>=33){
            android.window.OnBackInvokedDispatcher dispatcher=getOnBackInvokedDispatcher();
            android.window.OnBackInvokedCallback callback=this::onBackPressed;
            dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
            clearBackCallback=()->dispatcher.unregisterOnBackInvokedCallback(callback);
        }
        store = Store.get(this);
        if (!DownloadService.isAlive) store.recover();
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        root = Ui.col(this);
        root.setFocusableInTouchMode(true);
        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.requestFocus();
        root.setBackgroundColor(Ui.BG);
        setContentView(root);
        Ui.edgeToEdge(this, root);

        header = Ui.col(this);
        Ui.pad(header, 16, 8, 16, 4);
        root.addView(header);
        brand = Ui.heading(this, getString(R.string.library_title), 20);
        header.addView(brand);
        headerSubtitle = Ui.text(this, "", 11, Ui.MUTED);
        headerSubtitle.setVisibility(View.GONE);
        header.addView(headerSubtitle);
        libraryQuery = saved == null ? "" : saved.getString("libraryQuery", "");
        if (saved != null) pendingFolderJob = saved.getLong("pendingFolderJob", -1);
        if (saved != null && saved.containsKey("libraryAnchor")) {
            libraryState = new Bundle();
            libraryState.putString("libraryAnchor", saved.getString("libraryAnchor"));
            libraryState.putInt("libraryAnchorTop", saved.getInt("libraryAnchorTop"));
        }
        buildLibrarySearch();
        recoveryBar = Ui.row(this);Ui.pad(recoveryBar, 16, 6);
        recoveryBar.setTag("recoveryBar");recoveryBar.setBackgroundColor(Ui.TONAL);
        root.addView(recoveryBar);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        if (saved != null) {
            verifyingId = saved.getLong("waitingJob", -1);
            Store.Item job = store.item(verifyingId);
            if (job != null) {
                clicked = new Click(job.link, job.title, job.source, "job:" + job.id);
                allowedVerification = job.verification;
            }
        }
        buildBrowser(saved);

        LinearLayout nav = Ui.row(this);
        Ui.pad(nav, 8, 4);
        android.graphics.drawable.LayerDrawable navBg = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{
                        new android.graphics.drawable.ColorDrawable(Ui.STROKE),
                        new android.graphics.drawable.ColorDrawable(Ui.SURFACE)
                });
        navBg.setLayerInset(1, 0, Math.max(1, Ui.dp(this, 1)), 0, 0);
        nav.setBackground(navBg);
        String[][] tabs = {
                {"discover", getString(R.string.nav_discover)},
                {"library", getString(R.string.nav_library)},
                {"downloads", getString(R.string.nav_downloads)},
                {"settings", getString(R.string.nav_settings)}};
        for (String[] tab : tabs) {
            Button button = Ui.button(this, tab[1], () -> {
                Ui.haptic(nav);
                showTab(tab[0]);
            });
            button.setTag(tab[0]);
            // Longer translations (Russian, Japanese) must stay on one line in equal-width tabs.
            button.setTextSize(11.5f);
            button.setSingleLine(true);
            button.setEllipsize(android.text.TextUtils.TruncateAt.END);
            button.setPadding(0, 6, 0, 4);
            int icon=switch(tab[0]){case "library"->R.drawable.ic_nav_books;case "downloads"->R.drawable.ic_nav_downloads;case "settings"->R.drawable.ic_nav_settings;default->R.drawable.ic_nav_discover;};
            android.graphics.drawable.Drawable drawable=getDrawable(icon).mutate();drawable.setBounds(0,0,Ui.dp(this,21),Ui.dp(this,21));button.setCompoundDrawables(null,drawable,null,null);button.setCompoundDrawablePadding(Ui.dp(this,3));
            button.setContentDescription(tab[1]);button.setTooltipText(tab[1]);
            nav.addView(button, new LinearLayout.LayoutParams(0, Ui.dp(this, 60), 1));
        }
        root.addView(nav);
        navChrome = new ChromeAnimator(root, nav, false);
        headerChrome = new ChromeAnimator(root, header, true);
        immersive = new ImmersiveScroll(new ImmersiveScroll.Host() {
            @Override public boolean canHideChrome() {
                if (currentTab.equals("library"))
                    return libraryPane != null && libraryPane.view.canScrollVertically(1)
                            && libraryPane.view.getFirstVisiblePosition() >= 3
                            && !librarySearch.hasFocus();
                return scroll != null && scroll.canScrollVertically(1)
                        && scroll.getScrollY() > Ui.dp(MainActivity.this, 200);
            }
            @Override public boolean chromeHidden() { return chromeHidden; }
            @Override public boolean chromeBusy() {
                return headerChrome != null && headerChrome.isAnimating()
                        || navChrome != null && navChrome.isAnimating();
            }
            @Override public void setChromeHidden(boolean hidden) {
                MainActivity.this.setChromeHidden(hidden);
            }
        });

        String start = prefs.getString("startTab", "last");
        currentTab = start.equals("last") ? prefs.getString("tab", "discover") : start;
        if (saved != null) {
            currentTab = saved.getString("tab", "discover");
            browserVisible = saved.getBoolean("browserVisible", false);
        }
        catalog = new NativeCatalog(this, saved);
        content.addView(catalog.view, new FrameLayout.LayoutParams(-1, -1));
        catalog.start(saved);
        if (saved == null) handleIntent(getIntent());
        showTab(currentTab);
        if (saved != null && saved.getString("recoveryUrl") != null)
            root.post(() -> offerRecovery(saved.getString("recoveryUrl"),
                    saved.getString("recoveryTitle"), saved.getString("recoverySource")));
    }

    private Store.Item recoveryBook() {
        Store.Item book = store.item(prefs.getLong("recoveryBook", -1));
        return book != null && book.replaces == 0 && Store.READY.equals(book.status)
                && CatalogRoutes.site(book.source) && !Names.downloadUrl(book.source) ? book : null;
    }

    private void clearRecovery() {
        prefs.edit().remove("recoveryBook").apply();refreshRecoveryBar();
    }

    private void refreshRecoveryBar() {
        if (recoveryBar == null) return;
        recoveryBar.removeAllViews();Store.Item book = recoveryBook();
        recoveryBar.setVisibility(book != null && currentTab.equals("discover") ? View.VISIBLE : View.GONE);
        if (book == null) return;
        TextView text = Ui.text(this, getString(R.string.recovery_context, book.title), 14, Ui.INK);
        text.setMaxLines(2);text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.setContentDescription(getString(R.string.recovery_context, book.title));
        recoveryBar.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        Button cancel = Ui.textButton(this, getString(R.string.action_cancel), () -> {
            if (recoveryDialog != null) recoveryDialog.dismiss();clearRecovery();
        });
        cancel.setTag("recoveryCancel");recoveryBar.addView(cancel);
    }

    /** A selected link is never silently substituted for an existing personal book. */
    private boolean offerRecovery(String url, String title, String source) {
        Store.Item book = recoveryBook();
        if (book == null || !book.source.equals(source) || !Names.https(url)) return false;
        if (recoveryDialog != null) return true;
        for (Store.Item job : store.all()) if (job.replaces == book.id
                && !Store.READY.equals(job.status) && !Store.FAILED.equals(job.status)) {
            clearRecovery();showTab("downloads");downloadDetails(job);return true;
        }
        recoveryUrl = url;recoveryTitle = title;recoverySource = source;
        LinearLayout body = Ui.col(this);Ui.pad(body, 20, 12);
        TextView heading = Ui.heading(this, getString(R.string.recovery_confirm_title), 22);
        heading.setAccessibilityHeading(true);body.addView(heading);
        TextView message = Ui.text(this, getString(R.string.recovery_confirm_message, title, book.title), 16, Ui.INK);
        Ui.pad(message, 0, 12);body.addView(message);
        ScrollView scroll = new ScrollView(this);scroll.addView(body);
        AlertDialog dialog = Ui.dialog(this).setView(scroll).create();
        Button confirm = Ui.primaryButton(this, getString(R.string.recovery_confirm), () -> {
                    dialog.dismiss();
                    Store.Item job = store.addRecovery(book.id, url, source, title,
                            prefs.getString("tree", ""), web.getSettings().getUserAgentString());
                    if (job == null) {clearRecovery();return;}
                    clearRecovery();catalog.download(url, title, source);
                });
        Button cancel = Ui.textButton(this, getString(R.string.action_cancel), dialog::dismiss);
        confirm.setTag("recoveryConfirm");cancel.setTag("recoveryKeepOriginal");
        for (Button button : new Button[]{confirm, cancel}) {
            button.setSingleLine(false);button.setMaxLines(5);Ui.pad(button, 12, 12);
            body.addView(button, new LinearLayout.LayoutParams(-1, -2));
        }
        recoveryDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (recoveryDialog == dialog) {recoveryDialog = null;recoveryUrl = recoveryTitle = recoverySource = null;}
        });
        dialog.show();return true;
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private void buildBrowser(Bundle saved) {
        browserPane = Ui.col(this);
        content.addView(browserPane, new FrameLayout.LayoutParams(-1, -1));
        browserToolbar = Ui.row(this);
        Ui.pad(browserToolbar, 10, 6);
        browserToolbar.setBackgroundColor(Ui.SURFACE);
        Button nativeView = Ui.chip(this, "‹ " + getString(R.string.browser_return_native),
                () -> {
                    stopVerificationPoll();
                    showBrowser(false);
                    catalog.sync();
                });
        nativeView.setTag("returnNative");
        browserToolbar.addView(nativeView);
        browserStatus = Ui.text(this, "", 11, Ui.MUTED);
        browserStatus.setMaxLines(2);
        browserStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
        Ui.pad(browserStatus, 10, 0);
        browserToolbar.addView(browserStatus, new LinearLayout.LayoutParams(0, -2, 1));
        Button refresh = Ui.chip(this, "↻", () -> web.reload());
        refresh.setTag("browserReload");
        refresh.setContentDescription(getString(R.string.action_refresh));
        browserToolbar.addView(refresh);
        browserPane.addView(browserToolbar);
        browserToolbar.setVisibility(View.GONE);
        buildVerificationCard();

        webProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        webProgress.setMax(100);
        browserPane.addView(webProgress, new LinearLayout.LayoutParams(-1, Ui.dp(this, 2)));

        web = new WebView(this);
        web.setBackgroundColor(Ui.WHITE);
        browserPane.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setTextZoom(prefs.getInt("webTextZoom", 100));
        settings.setDomStorageEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        settings.setSupportMultipleWindows(true);

        web.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                browserEvents += "navigation(main=" + request.isForMainFrame() + ");";
                if (!request.isForMainFrame()) return false;
                String url = request.getUrl().toString();
                if (Names.downloadUrl(url)) {
                    readClick(() -> {
                        if (verifyingId > 0 && !url.contains("action=vkpd_file")) {
                            receiveDownload(url, view.getSettings().getUserAgentString(), null, view.getUrl());
                        } else {
                            enqueueSelected(url, clicked, view.getUrl(),
                                    view.getSettings().getUserAgentString());
                        }
                    });
                    return true;
                }
                if (url.equals(allowedVerification) || verifyingId > 0) {
                    return !Names.https(url) && !url.startsWith("about:");
                }
                if (Names.https(url) || url.startsWith("about:")) return false;
                toast(getString(R.string.browser_insecure));
                return true;
            }

            public void onPageStarted(WebView view, String url, Bitmap icon) {
                if (verificationCard != null && verificationVisible()) {
                    verifyClearCount = 0;
                    verificationSpinner.setVisibility(View.VISIBLE);
                    verificationStatus.setText(R.string.verify_status_waiting);
                }
                if (catalog != null) catalog.pageStarted(url);
                if (clicked != null
                        && Objects.equals(Uri.parse(url).getHost(), "magazinelib.com")
                        && !url.contains("action=vkpd_file")
                        && !Objects.equals(url, clicked.source)) {
                    clearBinding();
                }
                if (verifyingId > 0 && Uri.parse(url).getHost() != null
                        && Uri.parse(url).getHost().equals("magazinelib.com")) {
                    Store.Item job = store.item(verifyingId);
                    if (job == null || !Objects.equals(url, job.source)) clearBinding();
                }
            }

            public void onPageCommitVisible(WebView view, String url) {
                installClickCapture(view);
            }

            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
                if (!Objects.equals(url, view.getUrl())) return;
                if (Names.https(url)) prefs.edit().putString("lastUrl", url).apply();
                // Capture the exact anchor text before site handlers redirect or create a popup.
                installClickCapture(view);
                String title = view.getTitle();
                String lower = title == null ? "" : title.toLowerCase(Locale.ROOT);
                boolean challenge = lower.contains("just a moment")
                        || lower.contains("attention required")
                        || lower.contains("checking your browser")
                        || lower.contains("verify you are human");
                if (challenge) {
                    browserStatus.setText(R.string.browser_verify_hint);
                    if (verifyingId > 0) {
                        store.status(verifyingId, Store.AUTH, getString(R.string.browser_verify_hint));
                    }
                    if (catalog != null) catalog.challenge();
                    updateVerificationCard();
                    if (verificationVisible()) startVerificationPoll();
                } else {
                    browserStatus.setText(verifyingId > 0
                            ? R.string.browser_wait_hint : R.string.browser_tap_hint);
                }
                if (catalog != null) catalog.pageFinished(url);
            }

            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                String description = String.valueOf(error.getDescription());
                browserStatus.setText(getString(R.string.browser_network_error, description));
                if (catalog != null && CatalogRoutes.site(request.getUrl().toString())
                        && !Names.downloadUrl(request.getUrl().toString())) {
                    catalog.pageError(request.getUrl().toString(), getString(R.string.browser_network_error_short));
                }
            }

            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                browserStatus.setText(R.string.browser_cert_error);
                if (catalog != null) catalog.pageError(error.getUrl(), getString(R.string.browser_cert_error));
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            public void onProgressChanged(WebView view, int progress) {
                webProgress.setProgress(progress);
                webProgress.setVisibility(progress >= 100 || !prefs.getBoolean("webLoading", true)
                        ? View.GONE : View.VISIBLE);
            }

            public boolean onCreateWindow(WebView parent, boolean dialog, boolean userGesture,
                                          Message message) {
                browserEvents += "popup(gesture=" + userGesture + ");";
                if (!userGesture) return false;
                String source = parent.getUrl();
                WebView popup = new WebView(MainActivity.this);
                WebSettings popupSettings = popup.getSettings();
                popupSettings.setJavaScriptEnabled(true);
                popupSettings.setDomStorageEnabled(true);
                popupSettings.setAllowFileAccess(false);
                popupSettings.setAllowContentAccess(false);
                CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true);
                popup.setWebViewClient(new WebViewClient() {
                    public boolean shouldOverrideUrlLoading(WebView p, WebResourceRequest request) {
                        if (!request.isForMainFrame()) return false;
                        String url = request.getUrl().toString();
                        readClick(() -> {
                            if (Names.https(url)) {
                                if (Names.downloadUrl(url)) {
                                    enqueueSelected(url, clicked, source,
                                            parent.getSettings().getUserAgentString());
                                } else if ((verifyingId > 0 && isFileHost(url))
                                        || Objects.equals(Uri.parse(url).getHost(),
                                        Uri.parse(source).getHost())) {
                                    web.loadUrl(url);
                                }
                            }
                            p.destroy();
                        });
                        return true;
                    }
                });
                popup.setDownloadListener((url, userAgent, contentDisposition, mimeType, size) ->
                        readClick(() -> {
                            receiveDownload(url, userAgent, contentDisposition, source);
                            popup.destroy();
                        }));
                ((WebView.WebViewTransport) message.obj).setWebView(popup);
                message.sendToTarget();
                return true;
            }
        });
        configurePdfTaps();
        web.setDownloadListener((url, userAgent, contentDisposition, mimeType, size) ->
                readClick(() -> receiveDownload(url, userAgent, contentDisposition, web.getUrl())));
        if (saved == null || web.restoreState(saved) == null) {
            web.loadUrl(prefs.getBoolean("restoreWebPage", true)
                    ? prefs.getString("lastUrl", HOME) : HOME);
        }
    }

    private void buildVerificationCard() {
        verificationCard = Ui.col(this);
        verificationCard.setTag("verificationCard");
        verificationCard.setBackground(Ui.surface(Ui.CARD, Ui.dp(this, 18)));
        Ui.clipRounded(verificationCard, 18);
        Ui.pad(verificationCard, 16, 14, 16, 14);
        verificationCard.setVisibility(View.GONE);

        LinearLayout head = Ui.row(this);
        verificationSpinner = new ProgressBar(this);
        verificationSpinner.setIndeterminate(true);
        verificationSpinner.getIndeterminateDrawable().setTint(Ui.ACCENT);
        verificationSpinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(verificationSpinner,
                new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        verificationTitle = Ui.heading(this, getString(R.string.verify_title), 16);
        Ui.pad(verificationTitle, 10, 0, 0, 0);
        head.addView(verificationTitle, new LinearLayout.LayoutParams(0, -2, 1));
        Button reload = Ui.chip(this, getString(R.string.verify_reload), () -> {
            verificationStatus.setText(R.string.verify_status_waiting);
            verificationSpinner.setVisibility(View.VISIBLE);
            verificationTitle.setText(R.string.verify_title);
            web.reload();
            startVerificationPoll();
        });
        reload.setTag("verificationReload");
        head.addView(reload);
        verificationCard.addView(head);

        verificationMessage = Ui.text(this, getString(R.string.verify_message), 12, Ui.MUTED);
        verificationMessage.setLineSpacing(Ui.dp(this, 3), 1.05f);
        Ui.pad(verificationMessage, 0, 8, 0, 0);
        verificationCard.addView(verificationMessage);

        verificationStatus = Ui.text(this, getString(R.string.verify_status_waiting), 11, Ui.ACCENT);
        verificationStatus.setTag("verificationStatus");
        verificationStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.pad(verificationStatus, 0, 8, 0, 0);
        verificationCard.addView(verificationStatus);

        LinearLayout actions = Ui.row(this);
        Ui.pad(actions, 0, 10, 0, 0);
        Button done = Ui.primaryButton(this, getString(R.string.verify_done_action),
                () -> checkVerification(true));
        done.setTag("verificationDone");
        actions.addView(done, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1));
        Button nativeAction = Ui.chip(this, getString(R.string.browser_return_native), () -> {
            stopVerificationPoll();
            showBrowser(false);
            if (catalog != null) catalog.sync();
        });
        nativeAction.setTag("verificationNative");
        LinearLayout.LayoutParams nativeLayout =
                new LinearLayout.LayoutParams(-2, Ui.dp(this, 46));
        nativeLayout.setMargins(Ui.dp(this, 8), 0, 0, 0);
        actions.addView(nativeAction, nativeLayout);
        verificationCard.addView(actions);

        LinearLayout.LayoutParams cardLayout =
                new LinearLayout.LayoutParams(-1, -2);
        cardLayout.setMargins(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 4));
        browserPane.addView(verificationCard, cardLayout);
    }

    private boolean verificationVisible() {
        return verificationCard != null && verificationCard.getVisibility() == View.VISIBLE;
    }

    private void updateVerificationCard() {
        if (verificationCard == null) return;
        boolean visible = browserVisible && (verifyingId > 0
                || catalog != null && catalog.challengeActive());
        verificationCard.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            if (verificationShownAt == 0) verificationShownAt = android.os.SystemClock.uptimeMillis();
            startVerificationPoll();
        } else {
            verificationShownAt = 0;
            verificationHost = "";
            stopVerificationPoll();
        }
    }

    private void startVerificationPoll() {
        if (verificationCard == null || verificationCard.getVisibility() != View.VISIBLE) return;
        if (verifyPoll != null) return;
        verifyChecks = 0;
        verifyClearCount = 0;
        verificationResumed = false;
        verificationSpinner.setVisibility(View.VISIBLE);
        verificationTitle.setText(R.string.verify_title);
        verificationStatus.setText(R.string.verify_status_waiting);
        verifyPoll = new Runnable() {
            @Override public void run() {
                if (isFinishing() || isDestroyed() || !verificationVisible()) {
                    verifyPoll = null;
                    return;
                }
                verifyChecks++;
                checkVerification(false);
                if (verifyChecks < 240) {
                    handler.postDelayed(this, 1000);
                } else {
                    verificationStatus.setText(R.string.verify_status_timeout);
                    verificationSpinner.setVisibility(View.GONE);
                    verifyPoll = null;
                }
            }
        };
        handler.postDelayed(verifyPoll, 900);
    }

    private void stopVerificationPoll() {
        if (verifyPoll != null) handler.removeCallbacks(verifyPoll);
        verifyPoll = null;
    }

    private void checkVerification(boolean manual) {
        if (web == null || web.getUrl() == null) return;
        if (!manual) {
            // Do not read the page that was on screen before the challenge finished loading.
            if (web.getProgress() < 100) return;
            String currentHost = String.valueOf(Uri.parse(web.getUrl()).getHost());
            if (verificationHost != null && !verificationHost.isEmpty()
                    && !verificationHost.equals(currentHost)
                    && !currentHost.endsWith("." + verificationHost)
                    && !verificationHost.endsWith("." + currentHost))
                return;
            if (android.os.SystemClock.uptimeMillis() - verificationShownAt < 2500) return;
        }
        String script = "JSON.stringify((()=>{const t=(document.title||'').trim();"
                + "const b=((document.body&&document.body.innerText)||'').slice(0,4000);"
                + "const h=/just a moment|attention required|checking your browser|"
                + "verifying you are human|verify you are human|security verification|"
                + "ddos protection|enable javascript and cookies/i.test(t+' '+b)"
                + "||!!document.querySelector('#challenge-form,#challenge-stage,#challenge-running,"
                + ".cf-challenge,.cf-turnstile,iframe[src*=\"challenges.cloudflare.com\"],"
                + "#cf-please-wait,.cf-browser-verification');"
                + "return {title:t,ready:document.readyState,hard:h,href:location.href};})())";
        web.evaluateJavascript(script, raw -> {
            if (isFinishing() || isDestroyed() || !verificationVisible()) return;
            try {
                Object value = new JSONTokener(raw).nextValue();
                if (!(value instanceof String)) return;
                JSONObject state = new JSONObject((String) value);
                String href = state.optString("href");
                boolean hard = state.optBoolean("hard");
                boolean ready = "complete".equals(state.optString("ready"));
                String host = Uri.parse(href).getHost();
                String cookie = host == null ? null
                        : CookieManager.getInstance().getCookie("https://" + host);
                boolean clearance = cookie != null && cookie.contains("cf_clearance");
                if (hard || !ready || href.isEmpty() || href.startsWith("about:")) {
                    verifyClearCount = 0;
                    if (manual) {
                        verificationStatus.setText(R.string.verify_status_still);
                    } else if (verifyChecks % 6 == 1) {
                        verificationStatus.setText(R.string.verify_status_waiting);
                    }
                    return;
                }
                verifyClearCount = clearance ? 2 : verifyClearCount + 1;
                if (manual || verifyClearCount >= 2) {
                    verificationStatus.setText(R.string.verify_status_done);
                    verificationTitle.setText(R.string.verify_title_done);
                    verificationSpinner.setVisibility(View.GONE);
                    stopVerificationPoll();
                    handler.postDelayed(this::resumeAfterVerification, 350);
                } else {
                    verificationStatus.setText(R.string.verify_status_waiting);
                }
            } catch (Exception ignored) {
            }
        });
    }

    private void resumeAfterVerification() {
        if (verificationResumed || isFinishing() || isDestroyed()) return;
        verificationResumed = true;
        try { CookieManager.getInstance().flush(); } catch (Exception ignored) {}
        Store.Item job = store.item(verifyingId);
        verifyingId = -1;
        allowedVerification = "";
        clicked = null;
        if (job != null && (Store.AUTH.equals(job.status) || Store.WAITING.equals(job.status))) {
            ContentValues values = new ContentValues();
            values.put("status", Store.QUEUED);
            values.put("error", "");
            store.update(job.id, values);
            DownloadService.start(this);
            toast(getString(R.string.verify_toast_download));
            browserVisible = false;
            showTab("downloads");
            return;
        }
        boolean catalogChallenge = catalog != null && catalog.challengeActive();
        browserVisible = false;
        showTab("discover");
        if (catalogChallenge) catalog.verified();
        else if (catalog != null) catalog.sync();
        toast(getString(R.string.verify_toast_done));
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void configurePdfTaps() {
        web.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                installClickCapture(web);
                int token = ++touchToken;
                touchStartX = event.getX();
                touchStartY = event.getY();
                touchStarted = event.getEventTime();
                touchMoved = false;
                touchRead = false;
                touchSelection = null;
                float x = event.getX() / Math.max(1, web.getWidth());
                float y = event.getY() / Math.max(1, web.getWidth());
                String script = "JSON.stringify((()=>{let v=visualViewport,"
                        + "a=document.elementFromPoint(v.offsetLeft+" + x
                        + "*v.width,v.offsetTop+" + y
                        + "*v.width)?.closest('a');if(a&&a.href.includes('action=vkpd_file'))"
                        + "return {url:a.href,title:a.innerText.trim()||a.title||'',source:location.href};"
                        + "return null;})())";
                web.evaluateJavascript(script, raw -> {
                    if (token != touchToken) return;
                    touchRead = true;
                    try {
                        Object value = new JSONTokener(raw).nextValue();
                        if (value instanceof String && !value.equals("null")) {
                            JSONObject object = new JSONObject((String) value);
                            if (Names.downloadUrl(object.optString("url"))) {
                                touchSelection = new Click(object.getString("url"),
                                        object.optString("title"), object.optString("source"),
                                        "touch:" + token);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                });
            } else if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                touchMoved = true;
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (Math.abs(event.getX() - touchStartX) > Ui.dp(this, 12)
                        || Math.abs(event.getY() - touchStartY) > Ui.dp(this, 12)) {
                    touchMoved = true;
                }
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    && !touchMoved && event.getEventTime() - touchStarted < 700) {
                int token = touchToken;
                handler.postDelayed(() -> finishPdfTap(token, 0), 180);
            }
            return false;
        });
    }

    private void finishPdfTap(int token, int attempt) {
        if (isDestroyed() || token != touchToken) return;
        if (!touchRead) {
            if (attempt < 10) handler.postDelayed(() -> finishPdfTap(token, attempt + 1), 100);
            return;
        }
        Click selection = touchSelection;
        if (selection == null || !Objects.equals(selection.source, web.getUrl())) return;
        Store.Item active = store.item(verifyingId);
        if (active != null && !selection.url.equals(active.link)) {
            verifyingId = -1;
            allowedVerification = "";
        }
        clicked = selection;
        // A site popup may stop DOM click listeners. Continue the user's tap through the
        // site's own preparation handler.
        web.evaluateJavascript("(()=>{let o=document.querySelector('#mzl-sl-ov');if(!o)return false;"
                + "let s=getComputedStyle(o);return s.display!=='none'&&s.visibility!=='hidden'"
                + "&&s.opacity!=='0';})()", shown -> {
            if (token != touchToken || isDestroyed()) return;
            if ("true".equals(shown)) {
                awaitPrepared(selection.url, selection.title, selection.source,
                        web.getSettings().getUserAgentString(), 0);
            } else {
                preparePageDownload(selection.url, selection.title, selection.source,
                        web.getSettings().getUserAgentString());
            }
        });
    }

    private void installClickCapture(WebView view) {
        view.evaluateJavascript("(()=>{if(window.__mlInstalled)return;window.__mlInstalled=true;"
                + "window.addEventListener('click',e=>{let a=e.target.closest?.('a');"
                + "if(a&&(a.href.includes('action=vkpd_file')||/\\.pdf(?:[?#]|$)/i.test(a.href)"
                + "||/\\.pdf$/i.test(a.innerText.trim()))){window.__mlClick={url:a.href,"
                + "title:a.innerText.trim()||a.title||'',source:location.href,"
                + "key:location.href+'#'+Date.now()};}},true);})()", null);
    }

    private boolean isFileHost(String url) {
        String host = Uri.parse(url).getHost();
        return host != null && (host.equals("vk.com") || host.equals("m.vk.com")
                || host.endsWith(".userapi.com") || host.endsWith(".vkuserphoto.ru"));
    }

    private void clearBinding() {
        verifyingId = -1;
        allowedVerification = "";
        clicked = null;
    }

    private void readClick(Runnable after) {
        web.evaluateJavascript("JSON.stringify(window.__mlClick||null)", raw -> {
            try {
                Object value = new JSONTokener(raw).nextValue();
                if (value instanceof String && !value.equals("null")) {
                    JSONObject object = new JSONObject((String) value);
                    String key = object.optString("key");
                    if (!key.equals(capturedKey) && Names.https(object.optString("url"))) {
                        Click selection = new Click(object.getString("url"),
                                object.optString("title"), object.optString("source", HOME), key);
                        Store.Item active = store.item(verifyingId);
                        if (active != null && !selection.url.equals(active.link)) {
                            verifyingId = -1;
                            allowedVerification = "";
                        }
                        clicked = selection;
                        capturedKey = key;
                    }
                }
            } catch (Exception ignored) {
            }
            after.run();
        });
    }

    private void enqueueSelected(String url, Click selection, String source, String userAgent) {
        if (selection != null) {
            if (offerRecovery(url, selection.title, selection.source)) return;
            Store.Item pending = store.findDownload(selection.url);
            if (pending != null && pending.replaces > 0 && !Store.READY.equals(pending.status)) {
                ContentValues values = new ContentValues();values.put("url", url);store.update(pending.id, values);
            }
            enqueue(url, selection.title, selection.source, userAgent);
            Store.Item job = store.all().stream()
                    .filter(i -> url.equals(i.url)).findFirst().orElse(null);
            if (job != null) {
                ContentValues values = new ContentValues();
                values.put("link", selection.url);
                store.update(job.id, values);
            }
        } else {
            enqueue(url, Names.fromUrl(url), source, userAgent);
        }
    }

    void receiveDownload(String url, String userAgent, String disposition, String source) {
        browserEvents += "download;";
        if (!Names.https(url)) {
            toast(getString(R.string.downloads_choose_https_pdf));
            return;
        }
        String fallback = Names.fromUrl(url);
        if (disposition != null && !disposition.isEmpty()) {
            fallback = Names.title(URLUtil.guessFileName(url, disposition, "application/pdf"));
        }
        Store.Item job = store.item(verifyingId);
        if (job != null && (Store.WAITING.equals(job.status) || Store.AUTH.equals(job.status))
                && (clicked == null || clicked.url.equals(job.link))) {
            ContentValues values = new ContentValues();
            values.put("url", url);
            values.put("ua", userAgent);
            values.put("status", Store.QUEUED);
            values.put("error", "");
            store.update(job.id, values);
            String back = job.source;
            clearBinding();
            DownloadService.start(this);
            toast(getString(R.string.downloads_started, job.title));
            if (Names.https(back)) web.loadUrl(back);
        } else {
            if (clicked != null) enqueueSelected(url, clicked, source, userAgent);
            else enqueue(url, fallback, source, userAgent);
            clearBinding();
        }
    }

    void downloadOnPage() {
        String source = web.getUrl(), userAgent = web.getSettings().getUserAgentString();
        web.evaluateJavascript("JSON.stringify(Array.from(document.querySelectorAll('a'))"
                + ".filter(a=>a.innerText.toLowerCase().includes('.pdf')"
                + "||a.href.toLowerCase().split('?')[0].endsWith('.pdf'))"
                + ".map(a=>({url:a.href,title:a.innerText.trim()})))", raw -> {
            try {
                if (!Objects.equals(source, web.getUrl())) {
                    toast(getString(R.string.downloads_page_changed));
                    return;
                }
                Object value = new JSONTokener(raw).nextValue();
                JSONArray array = new JSONArray((String) value);
                ArrayList<String> urls = new ArrayList<>(), titles = new ArrayList<>();
                for (int n = 0; n < array.length(); n++) {
                    JSONObject item = array.getJSONObject(n);
                    String url = item.getString("url");
                    if (Names.https(url) && !urls.contains(url)) {
                        urls.add(url);
                        String title = item.optString("title");
                        titles.add(title.isEmpty() ? Names.fromUrl(url) : Names.title(title));
                    }
                }
                if (urls.isEmpty()) {
                    toast(getString(R.string.downloads_no_pdf_page));
                    return;
                }
                if (urls.size() == 1) {
                    preparePageDownload(urls.get(0), titles.get(0), source, userAgent);
                } else {
                    Ui.dialog(this)
                            .setTitle(R.string.downloads_choose_pdf)
                            .setItems(titles.toArray(new String[0]), (dialog, which) ->
                                    preparePageDownload(urls.get(which), titles.get(which),
                                            source, userAgent))
                            .setNegativeButton(R.string.action_cancel, null)
                            .show();
                }
            } catch (Exception e) {
                toast(getString(R.string.downloads_pdf_link_later));
            }
        });
    }

    private void preparePageDownload(String url, String title, String source, String userAgent) {
        if (offerRecovery(url, title, source)) return;
        clearBinding();
        clicked = new Click(url, title, source, "native:" + System.currentTimeMillis());
        if (!url.contains("action=vkpd_file")) {
            enqueue(url, title, source, userAgent);
            return;
        }
        // Let the site's own preparation handler establish its short-lived download cookie.
        browserStatus.setText(R.string.downloads_status_preparing);
        if (catalog != null) catalog.downloadStatus(getString(R.string.downloads_status_preparing));
        String quoted = JSONObject.quote(url);
        web.evaluateJavascript("(()=>{let u=" + quoted + ",a=Array.from(document.querySelectorAll('a'))"
                + ".find(a=>a.href===u||new URL(a.getAttribute('data-mzl-href')||a.href,"
                + "location.href).href===u);if(a){a.focus({preventScroll:true});a.click();"
                + "return true;}return false;})()",
                value -> awaitPrepared(url, title, source, userAgent, 0));
    }

    private void awaitPrepared(String url, String title, String source, String userAgent, int count) {
        if (isFinishing() || isDestroyed() || !Objects.equals(source, web.getUrl())) return;
        web.evaluateJavascript("!!document.querySelector('#mzl-sl-ov.rdy')", ready -> {
            String cookies = CookieManager.getInstance().getCookie(url);
            if ("true".equals(ready) && cookies != null && cookies.contains("mzl_dlt=")) {
                CookieManager.getInstance().flush();
                enqueue(url, title, source, userAgent);
                browserStatus.setText(R.string.downloads_status_file_ready);
                if (catalog != null) {
                    catalog.downloadStatus(getString(R.string.downloads_status_file_ready));
                }
            } else if (count < 50) {
                handler.postDelayed(() -> awaitPrepared(url, title, source, userAgent, count + 1), 500);
            } else {
                browserStatus.setText(R.string.downloads_status_file_pending);
                if (catalog != null) {
                    catalog.downloadStatus(getString(R.string.downloads_status_file_pending));
                }
            }
        });
    }

    void enqueue(String url, String title, String source, String userAgent) {
        if (!Names.https(url)) {
            toast(getString(R.string.downloads_https_only));
            return;
        }
        if (offerRecovery(url, title, source)) return;
        Store.Item item = store.add(url, Names.https(source) ? source : HOME, title,
                prefs.getString("tree", ""), userAgent);
        if (Store.READY.equals(item.status)) {
            toast(getString(R.string.library_already));
            openReader(item);
            return;
        }
        if (Store.SAVE_FAILED.equals(item.status)) {
            clearBinding();showTab("downloads");downloadDetails(item);return;
        }
        if (Store.PAUSED.equals(item.status) || Store.FAILED.equals(item.status)
                || Store.AUTH.equals(item.status) || Store.WAITING.equals(item.status)) {
            store.status(item.id, Store.QUEUED, "");
        }
        notifyPermission();
        DownloadService.start(this);
        toast(getString(R.string.downloads_added, item.title));
        DownloadService.changed(this);
    }

    private void notifyPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("askedNotify", false)) {
            prefs.edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 21);
        }
    }

    void setChromeHidden(boolean hidden) {
        if (chromeHidden == hidden) return;
        chromeHidden = hidden;
        if (navChrome != null) navChrome.setHidden(hidden);
        if (!currentTab.equals("discover") && headerChrome != null) headerChrome.setHidden(hidden);
    }

    void revealChrome() {
        setChromeHidden(false);
    }

    void setNavHidden(boolean hidden) {
        if (navChrome != null) navChrome.setHidden(hidden);
    }

    public void showTab(String tab) {
        if (!tab.equals("library")) hideLibraryKeyboard();
        currentTab = tab;
        refreshRecoveryBar();
        librarySearchBar.setVisibility(tab.equals("library") ? View.VISIBLE : View.GONE);
        if (tab.equals("library") && !librarySearch.getText().toString().trim().equals(libraryQuery)) {
            librarySearch.setText(libraryQuery);
        }
        if (immersive != null) immersive.reset();
        if (headerChrome != null) headerChrome.reset();
        if (navChrome != null) navChrome.reset();
        chromeHidden = false;
        header.setVisibility(tab.equals("discover") ? View.GONE : View.VISIBLE);
        brand.setText(switch (tab) {
            case "library" -> getString(R.string.library_title);
            case "downloads" -> getString(R.string.downloads_title);
            case "settings" -> getString(R.string.settings_title);
            default -> "";
        });
        headerSubtitle.setText(switch (tab) {
            case "library" -> getString(R.string.header_library_detail);
            case "downloads" -> getString(R.string.header_downloads_detail);
            case "settings" -> getString(R.string.header_settings_detail);
            default -> "";
        });
        if (catalog != null && tab.equals("discover")) catalog.revealChrome();
        prefs.edit().putString("tab", tab).apply();
        browserPane.setVisibility(tab.equals("discover") && browserVisible
                ? View.VISIBLE : View.INVISIBLE);
        boolean exposeBrowser=tab.equals("discover")&&browserVisible;
        browserPane.setImportantForAccessibility(exposeBrowser
                ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        web.setImportantForAccessibility(exposeBrowser
                ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        browserPane.setDescendantFocusability(exposeBrowser
                ? ViewGroup.FOCUS_AFTER_DESCENDANTS:ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if(!exposeBrowser&&web.hasFocus()){
            web.clearFocus();
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(web.getWindowToken(),0);
        }
        browserToolbar.setVisibility(browserVisible ? View.VISIBLE : View.GONE);
        updateVerificationCard();
        if (catalog != null) {
            catalog.view.setVisibility(tab.equals("discover") && !browserVisible
                    ? View.VISIBLE : View.GONE);
        }
        LinearLayout nav = (LinearLayout) root.getChildAt(root.getChildCount() - 1);
        for (int n = 0; n < nav.getChildCount(); n++) {
            Button button = (Button)nav.getChildAt(n);
            Ui.navigationState(button,tab.equals(button.getTag()));
        }
        fitNavigationLabels();
        if (tab.equals("discover")) {
            if (libraryPane != null) libraryPane.view.setVisibility(View.GONE);
            if (scroll != null) scroll.setVisibility(View.GONE);
        } else {
            renderList();
        }
    }

    private void fitNavigationLabels() {
        LinearLayout nav = (LinearLayout)root.getChildAt(root.getChildCount() - 1);
        int width = Ui.dp(this, Math.max(1, getResources().getConfiguration().screenWidthDp - 20));
        boolean crowded = false;
        for (int n = 0; n < nav.getChildCount(); n++) {
            Button button = (Button)nav.getChildAt(n);
            crowded |= button.getPaint().measureText(button.getContentDescription().toString())
                    > width / (float)nav.getChildCount() - Ui.dp(this, 8);
        }
        // Match the platform navigation bar's selected-label mode when large text needs room.
        boolean selectedLabels = crowded && getResources().getConfiguration().fontScale >= 1.5f;
        int inactiveWidth = Ui.dp(this, 48);
        int selectedWidth = Math.max(inactiveWidth, width - inactiveWidth * (nav.getChildCount() - 1));
        int height = Ui.dp(this, 64);
        for (int n = 0; n < nav.getChildCount(); n++) {
            Button button = (Button)nav.getChildAt(n);
            String label = !selectedLabels || button.isSelected() ? button.getContentDescription().toString() : "";
            button.setText(label);
            int itemWidth = selectedLabels ? (button.isSelected() ? selectedWidth : inactiveWidth)
                    : width / nav.getChildCount();
            int available = itemWidth - Ui.dp(this, 8);
            int lines = button.getPaint().measureText(label) > available ? 2 : 1;
            button.setSingleLine(lines == 1);
            button.setMaxLines(lines);
            button.setGravity(Gravity.CENTER_HORIZONTAL | (crowded ? Gravity.TOP : Gravity.CENTER_VERTICAL));
            button.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 4));
            LinearLayout.LayoutParams layout = (LinearLayout.LayoutParams)button.getLayoutParams();
            layout.width = selectedLabels ? itemWidth : 0;
            layout.weight = selectedLabels ? 0 : 1;
            button.setLayoutParams(layout);
            height = Math.max(height, Ui.dp(this, 36) + button.getLineHeight() * lines);
        }
        for (int n = 0; n < nav.getChildCount(); n++) {
            LinearLayout.LayoutParams layout = (LinearLayout.LayoutParams)nav.getChildAt(n).getLayoutParams();
            if (layout.height != height) { layout.height = height; nav.getChildAt(n).setLayoutParams(layout); }
        }
    }

    private void renderList() {
        if (scroll != null && !renderedTab.isEmpty() && !renderedTab.equals("library")) {
            scrollPositions.put(renderedTab, scroll.getScrollY());
        }
        if (currentTab.equals("library")) {
            if (scroll != null) scroll.setVisibility(View.GONE);
            if (libraryPane == null) {
                libraryPane = new LibraryPane(this, prefs, new LibraryPane.Actions() {
                    public void open(Store.Item item) {openReader(item);}
                    public void manage(Store.Item item) {bookMenu(item);}
                    public void layout() {chooseLibraryLayout();}
                    public void recover(boolean searching) {if (searching) librarySearch.setText("");else showBrowser(false);}
                    public void ready(java.util.Set<Long> ids) {libraryVisibleIds.clear();libraryVisibleIds.addAll(ids);}
                }, libraryState);
                content.addView(libraryPane.view, new FrameLayout.LayoutParams(-1, -1));
                libraryPane.view.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
                    @Override public void onScrollStateChanged(android.widget.AbsListView view, int state) {
                        immersive.onScrollStateChanged(state);
                    }
                    @Override public void onScroll(android.widget.AbsListView view, int first, int visible,
                                                   int total) {
                        android.view.View child = view.getChildAt(0);
                        int top = child == null ? 0 : child.getTop() - view.getPaddingTop();
                        immersive.onScroll(first, top, visible, total);
                    }
                });
            }
            renderedTab = "library";libraryPane.view.setVisibility(View.VISIBLE);
            libraryPane.refresh(store, libraryQuery, false);
            return;
        }
        if (libraryPane != null) libraryPane.view.setVisibility(View.GONE);
        int y = scrollPositions.getOrDefault(currentTab, 0);
        renderedTab = currentTab;
        if (scroll != null) content.removeView(scroll);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOnScrollChangeListener((sv, sx, sy, oldSx, oldSy) -> immersive.onScrollY(sy));
        scroll.setOnTouchListener((v, event) -> {
            immersive.touch(event.getActionMasked());
            return false;
        });
        listPane = Ui.col(this);
        Ui.pad(listPane, 14, 6, 14, 24);
        scroll.addView(listPane);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        if (currentTab.equals("settings")) renderSettings();
        else renderDownloads();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void singleLine(TextView text) {
        text.setSingleLine(true);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    private Button more(String description, Runnable action) {
        Button button = Ui.button(this, "⋮", action);
        button.setContentDescription(description);
        button.setMinimumWidth(Ui.dp(this, 48));
        button.setMinWidth(Ui.dp(this, 48));
        button.setPadding(0, 0, 0, 0);
        button.setBackground(new android.graphics.drawable.InsetDrawable(
                Ui.surface(Ui.CARD_ALT, Ui.dp(this, 14)), Ui.dp(this, 8)));
        return button;
    }

    private void applyLibraryFilter() {
        if (currentTab.equals("library") && !isDestroyed()) {
            if (libraryPane != null) libraryPane.refresh(store, libraryQuery, true);
            else renderList();
        }
    }

    private void buildLibrarySearch() {
        librarySearchBar = Ui.row(this);
        librarySearchBar.setBackground(Ui.bg(Ui.CARD_ALT, Ui.dp(this, 999)));
        librarySearchBar.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 4), 0);
        LinearLayout.LayoutParams barLayout = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        barLayout.topMargin = Ui.dp(this, 8);
        barLayout.bottomMargin = Ui.dp(this, 4);
        librarySearchBar.setVisibility(View.GONE);
        librarySearchBar.addView(Ui.icon(this, R.drawable.ic_search, Ui.MUTED, 18));
        librarySearch = new EditText(this);
        librarySearch.setTag("librarySearch");
        librarySearch.setHint(R.string.library_search_hint);
        librarySearch.setContentDescription(getString(R.string.library_search_hint));
        librarySearch.setTextSize(14);
        librarySearch.setSingleLine(true);
        librarySearch.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        librarySearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        librarySearch.setTextColor(Ui.TEXT);
        librarySearch.setHintTextColor(Ui.MUTED);
        librarySearch.setBackgroundColor(Color.TRANSPARENT);
        Ui.pad(librarySearch, 10, 0);
        librarySearch.setMinHeight(Ui.dp(this, 48));
        librarySearch.setText(libraryQuery);
        librarySearchBar.addView(librarySearch, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        libraryClear = Ui.textButton(this, "×", () -> librarySearch.setText(""));
        libraryClear.setTextSize(20);
        libraryClear.setTextColor(Ui.MUTED);
        libraryClear.setMinWidth(Ui.dp(this, 48));
        libraryClear.setMinimumWidth(Ui.dp(this, 48));
        libraryClear.setPadding(0, 0, 0, 0);
        libraryClear.setTag("libraryClearSearch");
        libraryClear.setContentDescription(getString(R.string.library_clear_search));
        libraryClear.setVisibility(libraryQuery.isEmpty() ? View.GONE : View.VISIBLE);
        librarySearchBar.addView(libraryClear,
                new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        header.addView(librarySearchBar, barLayout);
        librarySearch.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                libraryQuery = text.toString().trim();
                libraryClear.setVisibility(libraryQuery.isEmpty() ? View.GONE : View.VISIBLE);
                // Local filtering already runs on the library worker. Dispatch now so
                // its generation rejects older results as soon as the text changes.
                applyLibraryFilter();
            }
            public void afterTextChanged(Editable text) {}
        });
        librarySearch.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            applyLibraryFilter();
            hideLibraryKeyboard();
            return true;
        });
    }

    private void hideLibraryKeyboard() {
        if (librarySearch != null && librarySearch.hasFocus()) {
            getSystemService(InputMethodManager.class)
                    .hideSoftInputFromWindow(librarySearch.getWindowToken(), 0);
            librarySearch.clearFocus();
            root.requestFocus();
        }
    }

    private String libraryLayout() {
        return prefs.getString("libraryLayout", "grid");
    }

    void chooseLibraryLayout() {
        choice(getString(R.string.library_layout),
                new String[]{getString(R.string.library_grid), getString(R.string.library_list)},
                new String[]{"grid", "list"}, "libraryLayout", libraryLayout());
    }

    private String downloadState(Store.Item item) {
        return switch (item.status) {
            case Store.READY -> getString(R.string.downloads_state_ready);
            case Store.RUNNING -> saving(item) ? getString(R.string.downloads_saving) : item.total > 0
                    ? (item.done * 100 / item.total) + "%"
                    : getString(R.string.downloads_state_running);
            case Store.QUEUED -> getString(R.string.downloads_state_queued);
            case Store.AUTH -> getString(R.string.downloads_state_auth);
            case Store.WAITING -> getString(R.string.downloads_state_waiting);
            case Store.PAUSED -> getString(R.string.downloads_state_paused);
            case Store.SAVE_FAILED -> getString(R.string.downloads_state_save_failed);
            default -> getString(R.string.downloads_state_failed);
        };
    }

    private boolean saving(Store.Item item) {
        return Store.RUNNING.equals(item.status) && item.pages > 0 && item.total > 0 && item.done == item.total;
    }

    private int downloadColor(Store.Item item) {
        return Store.FAILED.equals(item.status) || Store.SAVE_FAILED.equals(item.status) ? Ui.DANGER : Ui.ACCENT;
    }

    private String itemDirectory(Store.Item item) {
        if (item.url.isEmpty()) return getString(R.string.downloads_location_original);
        if (item.tree.isEmpty()) return getString(R.string.downloads_location_default);
        try {
            return getString(R.string.downloads_location_internal,
                    DocumentsContract.getTreeDocumentId(Uri.parse(item.tree))
                            .replace("primary:", ""));
        } catch (Exception e) {
            return getString(R.string.downloads_location_selected);
        }
    }

    private void renderDownloads() {
        downloadRows.clear();
        List<Store.Item> history = store.history();
        boolean canClear = history.stream().anyMatch(i ->
                Store.READY.equals(i.status) || Store.FAILED.equals(i.status));
        boolean stacked = getResources().getConfiguration().fontScale >= 1.4f
                || getResources().getConfiguration().screenWidthDp < 360;
        LinearLayout folder = Ui.row(this);
        TextView location = Ui.text(this, getString(R.string.downloads_save_to, directoryLabel()), 12, Ui.GREEN);
        location.setTag("downloadDirectory");singleLine(location);
        location.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        location.setMinHeight(Ui.dp(this,48));location.setGravity(Gravity.CENTER_VERTICAL);
        location.setFocusable(true);location.setBackground(Ui.surface(Color.TRANSPARENT,Ui.dp(this,10)));
        location.setOnClickListener(view->chooseFolder());
        if(stacked)listPane.addView(location,new LinearLayout.LayoutParams(-1,-2));
        else folder.addView(location,new LinearLayout.LayoutParams(0,-2,1));
        Button filter = Ui.button(this, getString(prefs.getBoolean("showCompleted",true)
                ? R.string.downloads_show_all : R.string.downloads_show_unfinished)+" ▾",()->{});
        filter.setTag("downloadFilter");
        filter.setOnClickListener(view->{
            android.widget.PopupMenu menu=new android.widget.PopupMenu(this,filter);
            menu.getMenu().add(0,1,0,R.string.downloads_show_all).setCheckable(true).setChecked(prefs.getBoolean("showCompleted",true));
            menu.getMenu().add(0,2,1,R.string.downloads_show_unfinished).setCheckable(true).setChecked(!prefs.getBoolean("showCompleted",true));
            menu.setOnMenuItemClickListener(item->{prefs.edit().putBoolean("showCompleted",item.getItemId()==1).apply();renderList();return true;});
            menu.show();
        });
        Button clear=Ui.button(this,getString(R.string.downloads_clear),this::clearDownloadHistory);
        clear.setTag("clearDownloadHistory");clear.setContentDescription(getString(R.string.downloads_clear_desc));
        clear.setTextSize(12);clear.setEnabled(canClear);clear.setAlpha(canClear?1f:.45f);
        folder.addView(filter,new LinearLayout.LayoutParams(stacked?0:-2,-2,stacked?1:0));
        LinearLayout.LayoutParams clearLayout=new LinearLayout.LayoutParams(stacked?0:-2,-2,stacked?1:0);
        clearLayout.setMargins(Ui.dp(this,6),0,0,0);folder.addView(clear,clearLayout);
        listPane.addView(folder);Ui.space(listPane,4);

        List<Store.Item> items = new ArrayList<>();
        for (Store.Item item : history) {
            if (prefs.getBoolean("showCompleted", true) || !Store.READY.equals(item.status)) {
                items.add(item);
            }
        }
        if (items.isEmpty()) {
            boolean filtered = !prefs.getBoolean("showCompleted",true) && !history.isEmpty();
            empty(getString(filtered?R.string.downloads_no_unfinished:R.string.downloads_empty_title),
                    getString(filtered?R.string.downloads_show_all_hint:R.string.downloads_empty_desc));
            Button recovery=Ui.primaryButton(this,getString(filtered?R.string.downloads_show_all:R.string.library_go_discover),()->{
                if(filtered){prefs.edit().putBoolean("showCompleted",true).apply();renderList();}
                else showBrowser(false);
            });recovery.setTag(filtered?"downloadsShowAll":"downloadsFindMagazines");listPane.addView(recovery);
            return;
        }
        for (Store.Item item : items) {
            LinearLayout cell = Ui.col(this);
            cell.setTag("download:" + item.id);
            cell.setBackground(Ui.surface(Ui.CARD, Ui.dp(this, 16)));
            Ui.clipRounded(cell, 16);
            LinearLayout line = Ui.row(this);
            Ui.pad(line, 14, stacked ? 8 : 6, 4, stacked ? 8 : 6);
            line.setMinimumHeight(Ui.dp(this, 56));
            LinearLayout info = Ui.col(this);
            TextView title = Ui.heading(this, item.title, 13.5f);
            if(stacked){title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);}
            else{singleLine(title);title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);}
            info.addView(title);
            TextView size=null;
            if (prefs.getBoolean("downloadSizes", false)) {
                size = Ui.text(this, Ui.size(item.done)
                        + (item.total > 0 ? " / " + Ui.size(item.total) : ""), 11, Ui.MUTED);
                singleLine(size);
                Ui.pad(size, 0, 2, 0, 0);
                info.addView(size);
            }
            line.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            TextView status = Ui.badge(this, downloadState(item), downloadColor(item));
            status.setTag("downloadStatus:"+item.id);
            if(stacked){
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
                sp.topMargin = Ui.dp(this, 4);
                info.addView(status, sp);
            } else {
                status.setMaxWidth(Ui.dp(this, 110));
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
                sp.leftMargin = Ui.dp(this, 8);
                line.addView(status, sp);
            }
            Button action = more(getString(R.string.downloads_details) + " " + item.title,
                    () -> downloadMenu(store.item(item.id)));
            action.setTag("downloadMenu:" + item.id);
            action.setTextColor(Ui.MUTED);
            action.setBackground(Ui.insetSurface(this, Color.TRANSPARENT, 999, 4, 4));
            line.addView(action, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
            cell.addView(line);
            ProgressBar progress = new ProgressBar(this, null,
                        android.R.attr.progressBarStyleHorizontal);
                progress.setMax(100);
                progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
                progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.CARD_ALT));
                progress.setIndeterminate(item.total <= 0 || saving(item));
                if (item.total > 0) progress.setProgress((int) (item.done * 100 / item.total));
                cell.addView(progress, new LinearLayout.LayoutParams(-1, Ui.dp(this, 3)));
                progress.setVisibility(Store.RUNNING.equals(item.status)||Store.QUEUED.equals(item.status)?View.VISIBLE:View.GONE);
            downloadRows.put(item.id,new DownloadRow(title,size,status,progress));
            cell.setOnClickListener(v -> downloadDetails(store.item(item.id)));
            listPane.addView(cell);
            Ui.space(listPane, 8);
        }
    }

    private void refreshDownloadRows(){
        List<Store.Item> visible=new ArrayList<>();for(Store.Item item:store.history())if(prefs.getBoolean("showCompleted",true)||!Store.READY.equals(item.status))visible.add(item);
        List<Long> ids=new ArrayList<>();for(Store.Item item:visible)ids.add(item.id);
        if(!ids.equals(new ArrayList<>(downloadRows.keySet()))){renderList();return;}
        for(Store.Item item:visible){DownloadRow row=downloadRows.get(item.id);if(!item.title.contentEquals(row.title.getText()))row.title.setText(item.title);String state=downloadState(item);if(!state.contentEquals(row.status.getText()))row.status.setText(state);int c=downloadColor(item);row.status.setTextColor(c==Ui.ACCENT?Ui.ACCENT_TEXT:c);row.status.setBackground(Ui.bg(c==Ui.DANGER?Ui.DANGER_SOFT:Ui.ACCENT_SOFT,Ui.dp(this,999)));if(row.size!=null)row.size.setText(Ui.size(item.done)+(item.total>0?" / "+Ui.size(item.total):""));row.progress.setVisibility(Store.RUNNING.equals(item.status)||Store.QUEUED.equals(item.status)?View.VISIBLE:View.GONE);row.progress.setIndeterminate(item.total<=0||saving(item));if(item.total>0)row.progress.setProgress((int)(item.done*100/item.total));}
        View clear=listPane.findViewWithTag("clearDownloadHistory");if(clear!=null){boolean enabled=store.history().stream().anyMatch(i->Store.READY.equals(i.status)||Store.FAILED.equals(i.status));clear.setEnabled(enabled);clear.setAlpha(enabled?1f:.45f);}
    }

    private void clearDownloadHistory() {
        int count = store.clearDownloadHistory();
        renderList();
        toast(count > 0 ? getString(R.string.downloads_cleared, count)
                : getString(R.string.downloads_nothing_to_clear));
    }

    private void downloadMenu(Store.Item item) {
        if(item==null)return;
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        labels.add(getString(R.string.downloads_details));
        actions.add(() -> downloadDetails(store.item(item.id)));
        if (Store.READY.equals(item.status)) {
            Store.Item book = item.replaces > 0 ? store.item(item.replaces) : item;
            labels.add(getString(R.string.downloads_read));
            actions.add(() -> openReader(item));
            labels.add(getString(R.string.downloads_delete_pdf));
            actions.add(() -> {if (book != null) deleteBook(book);});
        } else {
            if (Store.RUNNING.equals(item.status) || Store.QUEUED.equals(item.status)) {
                labels.add(getString(R.string.downloads_pause));
                actions.add(() -> {
                    store.status(item.id, Store.PAUSED, "");
                    renderList();
                });
            } else {
                labels.add(Store.PAUSED.equals(item.status)
                        ? getString(R.string.downloads_resume)
                        : getString(Store.SAVE_FAILED.equals(item.status) ? R.string.downloads_retry_save : R.string.downloads_retry));
                actions.add(() -> retry(item));
            }
            if (Store.SAVE_FAILED.equals(item.status)) {
                labels.add(getString(R.string.downloads_choose_save_folder));actions.add(() -> chooseFolder(item.id));
                labels.add(getString(R.string.downloads_save_default));actions.add(() -> saveToDefault(item.id));
            }
            if (Store.WAITING.equals(item.status) || Store.AUTH.equals(item.status)) {
                labels.add(Store.AUTH.equals(item.status)
                        ? getString(R.string.downloads_open_verify)
                        : getString(R.string.downloads_open_page));
                actions.add(() -> verify(item));
            }
            labels.add(getString(R.string.downloads_remove));
            actions.add(() -> Ui.dialog(this)
                    .setTitle(R.string.downloads_remove_title)
                    .setMessage(R.string.downloads_remove_message)
                    .setPositiveButton(R.string.downloads_remove_action, (dialog, which) -> {
                        store.status(item.id, Store.PAUSED, "");
                        removeBook(store.item(item.id), true);
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show());
        }
        if (Names.https(item.source)) {
            labels.add(getString(R.string.downloads_open_source));
            actions.add(() -> {
                clearBinding();
                showTab("discover");
                web.loadUrl(item.source);
            });
        }
        Ui.dialog(this)
                .setTitle(item.title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> actions.get(which).run())
                .setNegativeButton(R.string.action_close, null)
                .show();
    }

    private void downloadDetails(Store.Item item) {
        if (item == null) return;
        LinearLayout detail = Ui.col(this);Ui.pad(detail, 18, 12);
        String size = Ui.size(item.done) + (item.total > 0 ? " / " + Ui.size(item.total) : "");
        String status = getString(R.string.downloads_details_status, downloadState(item), size)
                + (item.pages > 0 ? " · " + getString(R.string.library_meta_pages, item.pages) : "");
        detail.addView(Ui.text(this, status, 13, Ui.GREEN));
        boolean saveFailed = Store.SAVE_FAILED.equals(item.status);
        AlertDialog[] window = {null};
        if (saveFailed) {
            int[] names = {R.string.downloads_choose_save_folder, R.string.downloads_retry_save, R.string.downloads_save_default};
            String[] tags = {"chooseSaveFolder:", "retrySave:", "saveToDefault:"};
            Runnable[] actions = {() -> chooseFolder(item.id), () -> retry(store.item(item.id)), () -> saveToDefault(item.id)};
            for (int n=0;n<names.length;n++) {
                int index=n;Runnable action=()->{window[0].dismiss();actions[index].run();};
                Button button=n==0?Ui.primaryButton(this,getString(names[n]),action):Ui.textButton(this,getString(names[n]),action);
                button.setTag(tags[n]+item.id);button.setSingleLine(false);button.setMaxLines(3);
                button.setPadding(Ui.dp(this,12),Ui.dp(this,8),Ui.dp(this,12),Ui.dp(this,8));
                detail.addView(button,new LinearLayout.LayoutParams(-1,-2));
                if (n==0) {
                    TextView note=Ui.text(this,getString(R.string.downloads_save_pending_note),13,Ui.MUTED);
                    Ui.pad(note,0,8);detail.addView(note);
                }
            }
        } else {
            int primary = switch (item.status) {
                case Store.PAUSED -> R.string.downloads_resume;
                case Store.FAILED -> R.string.downloads_retry;
                case Store.WAITING -> R.string.downloads_open_page;
                case Store.AUTH -> R.string.downloads_open_verify;
                case Store.READY -> R.string.downloads_read;
                default -> 0;
            };
            if (primary != 0) {
                Button action = Ui.primaryButton(this, getString(primary), () -> {
                    Store.Item current = store.item(item.id);
                    window[0].dismiss();
                    if (current == null) return;
                    if (!item.status.equals(current.status)) {downloadDetails(current);return;}
                    switch (current.status) {
                        case Store.PAUSED, Store.FAILED -> retry(current);
                        case Store.WAITING, Store.AUTH -> verify(current);
                        case Store.READY -> openReader(current);
                    }
                });
                action.setTag("downloadPrimary:" + item.id);
                action.setSingleLine(false);action.setMaxLines(3);
                action.setContentDescription(getString(primary) + " · " + item.title);
                action.setPadding(Ui.dp(this,12),Ui.dp(this,8),Ui.dp(this,12),Ui.dp(this,8));
                detail.addView(action,new LinearLayout.LayoutParams(-1,-2));
            }
        }
        detail.addView(Ui.text(this,getString(R.string.downloads_details_location,itemDirectory(item)),13,Ui.INK));
        if (!item.error.isEmpty() && !saveFailed)
            detail.addView(Ui.text(this,getString(R.string.downloads_details_note,item.error),12,Ui.MUTED));
        String address=item.link.isEmpty()?item.url:item.link;
        if (!item.url.equals(address)) {
            TextView resolved=Ui.text(this,getString(R.string.downloads_details_resolved,item.url),12,Ui.MUTED);
            resolved.setTextIsSelectable(true);Ui.pad(resolved,0,8);detail.addView(resolved);
        }
        TextView url=Ui.text(this,getString(R.string.downloads_details_url,address),12,Ui.MUTED);
        url.setTextIsSelectable(true);Ui.pad(url,0,8);detail.addView(url);
        Runnable copyAddress=()->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(getString(R.string.downloads_clip_label),address));
            if (Build.VERSION.SDK_INT < 33) toast(getString(R.string.downloads_copied));
        };
        Button copy = Ui.textButton(this,getString(R.string.downloads_copy),copyAddress);
        copy.setTag("downloadCopyAddress:" + item.id);
        copy.setSingleLine(false);copy.setMaxLines(3);
        copy.setPadding(Ui.dp(this,12),Ui.dp(this,8),Ui.dp(this,12),Ui.dp(this,8));
        detail.addView(copy,new LinearLayout.LayoutParams(-1,-2));
        ScrollView body=new ScrollView(this);body.addView(detail);
        AlertDialog.Builder builder=Ui.dialog(this).setTitle(item.title).setView(body).setPositiveButton(R.string.action_close,null);
        window[0]=builder.create();window[0].show();
    }

    private void empty(String title, String description) {
        Ui.space(listPane, 40);
        listPane.addView(Ui.heading(this, title, 21));
        Ui.space(listPane, 10);
        TextView text = Ui.text(this, description, 15, Ui.MUTED);
        text.setLineSpacing(Ui.dp(this, 5), 1);
        listPane.addView(text);
        Ui.space(listPane, 16);
    }

    private void retry(Store.Item item) {
        if (item == null) return;
        Store.Item current=store.item(item.id);
        if (current==null || Store.READY.equals(current.status) || Store.RUNNING.equals(current.status) || Store.QUEUED.equals(current.status)) return;
        ContentValues values=new ContentValues();values.put("status",Store.QUEUED);values.put("error","");
        store.update(item.id,values);DownloadService.start(this);renderList();
    }

    private void saveToDefault(long id) {
        Store.Item item=store.item(id);
        if (item==null || !Store.SAVE_FAILED.equals(item.status)) return;
        ContentValues values=new ContentValues();values.put("tree","");store.update(id,values);retry(store.item(id));
    }

    void verify(Store.Item item) {
        beginVerification(item, true);
    }

    private void beginVerification(Store.Item item, boolean reveal) {
        if (reveal) browserVisible = true;
        showTab("discover");
        verifyingId = item.id;
        clicked = new Click(item.link, item.title, item.source, "job:" + item.id);
        String target = item.verification.isEmpty() ? item.url : item.verification;
        allowedVerification = target;
        try {
            String host = Uri.parse(target).getHost();
            verificationHost = host == null ? "" : host;
        } catch (Exception ignored) { verificationHost = ""; }
        verificationShownAt = android.os.SystemClock.uptimeMillis();
        String message = Store.AUTH.equals(item.status)
                ? getString(R.string.downloads_status_verifying)
                : getString(R.string.downloads_status_waiting);
        browserStatus.setText(message);
        if (catalog != null) catalog.downloadStatus(message);
        Map<String, String> headers = new HashMap<>();
        if (Names.https(item.source)) headers.put("Referer", item.source);
        web.loadUrl(target, headers);
        updateVerificationCard();
    }

    void showBrowser(boolean show) {
        if (show && catalog != null) catalog.openWebsite();
        browserVisible = show;
        showTab("discover");
    }

    void showVerificationBrowser(boolean show) {
        browserVisible = show;
        if (currentTab.equals("discover")) showTab("discover");
    }

    void showNativeCatalog() {
        clearBinding();
        browserVisible = false;
        if (currentTab.equals("discover")) showTab("discover");
    }

    void loadCatalogPage(String url) {
        showNativeCatalog();
        web.loadUrl(url);
    }

    void prepareNativeDownload(String url, String title, String source) {
        if (offerRecovery(url, title, source)) return;
        Store.Item existing = store.findDownload(url);
        if (existing != null && Store.SAVE_FAILED.equals(existing.status)) {
            clearBinding();showTab("downloads");downloadDetails(existing);return;
        }
        if (!source.equals(web.getUrl())) return;
        if (existing != null && Store.READY.equals(existing.status)) {
            catalog.downloadStatus(getString(R.string.library_already_offline));
            toast(getString(R.string.library_already));
            openReader(existing);
            return;
        }
        String userAgent = web.getSettings().getUserAgentString();
        if (!url.contains("action=vkpd_file")) {
            enqueue(url, title, source, userAgent);
            return;
        }
        clearBinding();
        clicked = new Click(url, title, source, "native:" + System.currentTimeMillis());
        catalog.downloadStatus(getString(R.string.downloads_status_preparing));
        String quoted = JSONObject.quote(url);
        // The site's focus warm-up establishes its ordinary download cookie in this session.
        web.evaluateJavascript("(()=>{let u=" + quoted + ",a=Array.from(document.querySelectorAll('a'))"
                + ".find(a=>a.href===u||new URL(a.getAttribute('data-mzl-href')||a.href,"
                + "location.href).href===u);if(!a)return false;a.focus({preventScroll:true});"
                + "return true;})()", found -> {
            if ("true".equals(found)) {
                awaitNativeSession(url, title, source, userAgent, 0);
            } else {
                catalog.downloadStatus(getString(R.string.catalog_not_ready));
            }
        });
    }

    private void awaitNativeSession(String url, String title, String source,
                                    String userAgent, int count) {
        if (isDestroyed() || !source.equals(web.getUrl()) || clicked == null
                || !clicked.url.equals(url)) return;
        String cookies = CookieManager.getInstance().getCookie(url);
        if (cookies != null && cookies.contains("mzl_dlt=")) {
            CookieManager.getInstance().flush();
            enqueue(url, title, source, userAgent);
            catalog.downloadStatus(getString(R.string.downloads_status_file_ready));
            return;
        }
        // Use the same preparation request advertised by the loaded site's own script if focus
        // did not start it.
        if (count == 4) {
            String quoted = JSONObject.quote(url);
            web.evaluateJavascript("(()=>{let u=new URL(" + quoted + ");"
                    + "if(u.origin!==location.origin)return;u.search='?action=mzl_dlt';"
                    + "fetch(u.href,{credentials:'same-origin',cache:'no-store'})"
                    + ".catch(()=>{});})()", null);
        }
        if (count < 40) {
            handler.postDelayed(() -> awaitNativeSession(url, title, source, userAgent, count + 1), 400);
        } else {
            catalog.downloadStatus(getString(R.string.downloads_status_prepare_timeout));
        }
    }

    NativeCatalog testCatalog() {
        return catalog;
    }

    private void openReader(Store.Item item) {
        if (item.replaces > 0) item = store.item(item.replaces);
        if (item == null) return;
        hideLibraryKeyboard();
        startActivity(new Intent(this, ReaderActivity.class).putExtra("id", item.id));
    }

    private void bookMenu(Store.Item item) {
        String[] labels = {
                getString(R.string.library_menu_rename),
                getString(R.string.library_menu_group),
                getString(R.string.library_menu_similar),
                getString(R.string.library_menu_location),
                getString(R.string.library_menu_delete)};
        Ui.dialog(this).setTitle(item.title).setItems(labels, (dialog, which) -> {
            if (which == 0 || which == 1) {
                editBook(item, which == 0);
            } else if (which == 2) {
                showBrowser(false);
                catalog.load(HOME + "?s=" + Uri.encode(item.series));
            } else if (which == 3) {
                Ui.dialog(this)
                        .setTitle(R.string.library_file_location)
                        .setMessage(Uri.decode(item.uri))
                        .setPositiveButton(R.string.action_close, null)
                        .show();
            } else {
                deleteBook(item);
            }
        }).show();
    }

    private LinearLayout inputForm(EditText input, TextView error) {
        LinearLayout form = Ui.col(this);
        Ui.pad(form, 20, 8);
        input.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        form.addView(input, new LinearLayout.LayoutParams(-1, -2));
        error.setVisibility(View.GONE);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        form.addView(error, new LinearLayout.LayoutParams(-1, -2));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                error.setText("");error.setVisibility(View.GONE);
            }
            public void afterTextChanged(Editable text) {}
        });
        return form;
    }

    private void inputError(TextView error, String message) {
        error.setText(message);error.setVisibility(View.VISIBLE);
    }

    private void editBook(Store.Item item, boolean rename) {
        EditText input = new EditText(this);
        input.setTag("bookNameInput");
        input.setSingleLine(true);
        input.setText(rename ? item.title : item.series);
        input.setContentDescription(getString(rename ? R.string.library_rename_title : R.string.library_group_title));
        input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        TextView errorText = Ui.text(this, "", 14, Ui.DANGER);
        errorText.setTag("bookNameError");
        AlertDialog dialog = Ui.dialog(this)
                .setTitle(rename ? R.string.library_rename_title : R.string.library_group_title)
                .setView(inputForm(input, errorText)).setPositiveButton(R.string.action_save, null)
                .setNegativeButton(R.string.action_cancel, null).create();
        inputDialog = dialog;
        boolean[] saving = {false};
        dialog.setOnShowListener(ignored -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            save.setOnClickListener(view -> {
                if (saving[0]) return;
                String name = Names.editedTitle(input.getText().toString());
                if (name.isEmpty()) { inputError(errorText, getString(R.string.library_name_required)); return; }
                errorText.setVisibility(View.GONE);
                saving[0] = true;
                input.clearFocus();
                getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(), 0);
                input.setEnabled(false);save.setEnabled(false);cancel.setEnabled(false);
                save.setText(R.string.action_saving);dialog.setCancelable(false);
                fileWorker.execute(() -> {
                    try {
                        Store.Item current = store.item(item.id);
                        if (current == null) throw new java.io.IOException(getString(R.string.error_file_missing));
                        if (rename) Files.rename(this, current, name);
                        else {
                            ContentValues values = new ContentValues(); values.put("series", name);
                            store.update(item.id, values);
                        }
                        sendBroadcast(new Intent(DownloadService.EVENT).setPackage(getPackageName())
                                .putExtra("id", item.id).putExtra("metadataChanged", true));
                        handler.post(() -> {
                            if (!isDestroyed()) {
                                dialog.dismiss();
                                if ("library".equals(currentTab))
                                    libraryPane.view.announceForAccessibility(getString(R.string.library_saved));
                            }
                        });
                    } catch (Exception error) {
                        handler.post(() -> {
                            if (isDestroyed() || !dialog.isShowing()) return;
                            saving[0] = false;input.setEnabled(true);save.setEnabled(true);cancel.setEnabled(true);
                            save.setText(R.string.action_save);dialog.setCancelable(true);
                            inputError(errorText, error.getMessage() == null ? getString(R.string.error_rename_failed) : error.getMessage());
                            input.requestFocus();
                        });
                    }
                });
            });
            input.setOnEditorActionListener((view, action, event) -> {
                if (action != EditorInfo.IME_ACTION_DONE) return false;
                if (save.isEnabled()) save.performClick();
                return true;
            });
            input.requestFocus();input.selectAll();
            input.post(() -> getSystemService(InputMethodManager.class).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT));
        });
        dialog.setOnDismissListener(ignored -> { if (inputDialog == dialog) inputDialog = null; });
        dialog.show();
    }

    private void deleteBook(Store.Item item) {
        Ui.dialog(this)
                .setTitle(R.string.library_delete_title)
                .setMessage(getString(R.string.library_delete_message, item.title))
                .setPositiveButton(R.string.library_delete_file, (dialog, which) -> removeBook(item, true))
                .setNeutralButton(R.string.library_remove_only, (dialog, which) -> removeBook(item, false))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void removeBook(Store.Item item, boolean delete) {
        fileWorker.execute(() -> {
            try {
                Files.remove(this, item, delete);
                handler.post(() -> {
                    if (!isDestroyed()) {
                        renderList();
                        toast(delete ? getString(R.string.library_deleted)
                                : getString(R.string.library_removed));
                    }
                });
            } catch (Exception e) {
                handler.post(() -> toast(e.getMessage()));
            }
        });
    }

    void settings() {
        showTab("settings");
    }

    private String directoryLabel() {
        String tree = prefs.getString("tree", "");
        if (tree.isEmpty()) return getString(R.string.downloads_location_default);
        try {
            return getString(R.string.downloads_location_internal,
                    DocumentsContract.getTreeDocumentId(Uri.parse(tree)).replace("primary:", ""));
        } catch (Exception e) {
            return getString(R.string.downloads_location_selected);
        }
    }

    private LinearLayout settingsGroup;

    private LinearLayout startSettingsGroup() {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.bg(Ui.CARD, Ui.dp(this, 18)));
        Ui.clipRounded(card, 18);
        listPane.addView(card, new LinearLayout.LayoutParams(-1, -2));
        settingsGroup = card;
        return card;
    }

    private void addGroupDivider(LinearLayout group) {
        if (group.getChildCount() == 0) return;
        LinearLayout wrap = Ui.col(this);
        wrap.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        wrap.addView(Ui.divider(this));
        group.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
    }

    private TextView settingRow(String title, String detail, Runnable action) {
        return settingRow(title, detail, false, action);
    }

    private TextView settingRow(String title, String detail, boolean trailingPill, Runnable action) {
        LinearLayout target = settingsGroup != null ? settingsGroup : listPane;
        if (settingsGroup != null) addGroupDivider(settingsGroup);
        TextView summary = null;
        LinearLayout row = Ui.row(this);
        Ui.pad(row, 16, 10, 14, 10);
        row.setBackground(Ui.surface(Color.TRANSPARENT, 0));
        row.setFocusable(true);
        row.setTag("setting:" + title);
        LinearLayout text = Ui.col(this);
        TextView titleView = Ui.heading(this, title, 14.5f);
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(titleView);
        if (detail != null && !trailingPill) {
            TextView value = Ui.text(this, detail, 11.5f, Ui.MUTED);
            summary = value;
            value.setMaxLines(2);
            Ui.pad(value, 0, 2, 0, 0);
            text.addView(value);
        }
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        if (detail != null && trailingPill) {
            TextView pill = Ui.badge(this, detail, Ui.MUTED);
            summary = pill;
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
            pp.leftMargin = Ui.dp(this, 8);
            pp.rightMargin = Ui.dp(this, 6);
            row.addView(pill, pp);
        }
        TextView chevron = Ui.text(this, "›", 18, Ui.FAINT);
        row.addView(chevron);
        row.setOnClickListener(v -> action.run());
        row.setMinimumHeight(Ui.dp(this, detail == null || trailingPill ? 54 : 60));
        target.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return summary;
    }

    private void refreshCleanupSummary(){
        TextView summary=cleanupSummary;if(summary==null)return;int token=++cleanupSummaryGeneration;
        fileWorker.execute(()->{int count=PendingSave.deferred(getApplicationContext()).size();handler.post(()->{if(!isDestroyed()&&token==cleanupSummaryGeneration&&summary.isAttachedToWindow())summary.setText(count==0?getString(R.string.cleanup_empty):getString(R.string.cleanup_count,count));});});
    }

    private void switchRow(int label, String key, boolean defaultValue) {
        LinearLayout target = settingsGroup != null ? settingsGroup : listPane;
        if (settingsGroup != null) addGroupDivider(settingsGroup);
        Switch control = new Switch(this);
        control.setTag("settingSwitch:" + key);
        control.setText(label);
        control.setTextSize(14.5f);
        control.setTypeface(Ui.medium());
        control.setTextColor(Ui.TEXT);
        control.setSingleLine(false);
        control.setSwitchPadding(Ui.dp(this, 16));
        control.setGravity(Gravity.CENTER_VERTICAL);
        control.setMinimumHeight(Ui.dp(this, 54));
        Ui.pad(control, 16, 10, 14, 10);
        control.setBackground(Ui.surface(Color.TRANSPARENT, 0));
        control.setThumbTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Ui.ACCENT, 0xff8c909c}));
        control.setTrackTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}}, new int[]{0xff1f4a3c, Ui.SURFACE_HIGHEST}));
        control.setChecked(prefs.getBoolean(key, defaultValue));
        control.setOnCheckedChangeListener((button, checked) -> {
            Ui.haptic(button);
            prefs.edit().putBoolean(key, checked).apply();
            if (key.equals("webLoading")) {
                webProgress.setVisibility(checked && web.getProgress() < 100 ? View.VISIBLE : View.GONE);
            }
        });
        target.addView(control, new LinearLayout.LayoutParams(-1, -2));
    }

    private void section(String title) {
        Ui.space(listPane, 14);
        listPane.addView(Ui.sectionTitle(this, title));
        Ui.space(listPane, 6);
        startSettingsGroup();
    }

    private void choice(String title, String[] labels, String[] values, String key, String current) {
        int checked = Arrays.asList(values).indexOf(current);
        Ui.dialog(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    prefs.edit().putString(key, values[which]).apply();
                    dialog.dismiss();
                    renderList();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void toggle(String title, String key, boolean defaultValue) {
        Ui.dialog(this)
                .setTitle(title)
                .setSingleChoiceItems(new String[]{
                        getString(R.string.action_on), getString(R.string.action_off)},
                        prefs.getBoolean(key, defaultValue) ? 0 : 1, (dialog, which) -> {
                            prefs.edit().putBoolean(key, which == 0).apply();
                            dialog.dismiss();
                            renderList();
                        })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private LinearLayout statCell(String label, String value, int color, Runnable action) {
        LinearLayout cell = Ui.col(this);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(cell, 4, 10, 4, 10);
        cell.setBackground(Ui.surface(Color.TRANSPARENT, Ui.dp(this, 12)));
        cell.setClickable(true);
        cell.setFocusable(true);
        TextView number = Ui.heading(this, value, 19);
        number.setTextColor(color);
        number.setGravity(Gravity.CENTER);
        number.setSingleLine(true);
        cell.addView(number);
        TextView name = Ui.text(this, label, 11, Ui.MUTED);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        Ui.pad(name, 0, 2, 0, 0);
        cell.addView(name);
        cell.setOnClickListener(v -> {
            Ui.haptic(v);
            action.run();
        });
        return cell;
    }

    private View statDivider() {
        View view = new View(this);
        view.setBackgroundColor(Ui.STROKE);
        return view;
    }

    private void renderStatsCard() {
        int books = 0, reading = 0;
        long bytes = 0;
        for (Store.Item item : store.all()) {
            if (!Store.READY.equals(item.status) || item.replaces != 0) continue;
            books++;
            if (item.page > 0) reading++;
            bytes += Math.max(0, item.done);
        }
        LinearLayout card = Ui.row(this);
        card.setBackground(Ui.bg(Ui.CARD, Ui.dp(this, 18)));
        Ui.clipRounded(card, 18);
        Ui.pad(card, 4, 4);
        card.setTag("settingsStats");
        card.addView(statCell(getString(R.string.settings_stats_books), String.valueOf(books),
                Ui.TEXT, () -> showTab("library")), new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(statDivider(), new LinearLayout.LayoutParams(1, Ui.dp(this, 32)));
        card.addView(statCell(getString(R.string.settings_stats_reading), String.valueOf(reading),
                Ui.ACCENT, () -> showTab("library")), new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(statDivider(), new LinearLayout.LayoutParams(1, Ui.dp(this, 32)));
        card.addView(statCell(getString(R.string.settings_stats_size), Ui.size(bytes),
                Ui.TEXT, () -> showTab("downloads")), new LinearLayout.LayoutParams(0, -2, 1));
        listPane.addView(card, new LinearLayout.LayoutParams(-1, -2));
    }

    private void renderSettings() {
        settingsGroup = null;
        renderStatsCard();
        section(getString(R.string.settings_downloads_section));
        settingRow(getString(R.string.settings_download_dir), directoryLabel(), this::chooseFolder);
        cleanupSummary=settingRow(getString(R.string.cleanup_title),getString(R.string.cleanup_settings_hint),()->startActivity(new Intent(this,StorageCleanupActivity.class)));cleanupSummary.setTag("cleanupSettingsSummary");refreshCleanupSummary();
        if (!prefs.getString("tree", "").isEmpty()) {
            settingRow(getString(R.string.settings_reset_dir),
                    getString(R.string.downloads_location_default), () -> {
                        prefs.edit().remove("tree").apply();
                        renderList();
                    });
        }
        switchRow(R.string.downloads_show_sizes, "downloadSizes", false);
        switchRow(R.string.settings_show_completed, "showCompleted", true);

        section(getString(R.string.settings_library_section));
        settingRow(getString(R.string.settings_layout), libraryLayout().equals("grid")
                ? getString(R.string.library_grid) : getString(R.string.library_list),
                true, this::chooseLibraryLayout);
        if (libraryLayout().equals("grid")) {
        settingRow(getString(R.string.settings_columns),
                getString(R.string.library_columns_max, prefs.getInt("gridColumns", 2)), true,
                () -> Ui.dialog(this)
                        .setTitle(R.string.settings_columns)
                        .setSingleChoiceItems(new String[]{
                                getString(R.string.library_columns_value, 2),
                                getString(R.string.library_columns_value, 3)},
                                prefs.getInt("gridColumns", 2) - 2, (d, n) -> {
                                    prefs.edit().putInt("gridColumns", n + 2).apply();
                                    d.dismiss();
                                    renderList();
                                }).show());
        }
        switchRow(R.string.settings_group, "libraryGrouped", true);
        switchRow(R.string.settings_covers, "showCovers", true);
        switchRow(R.string.settings_compact, "compactLibrary", true);
        settingRow(getString(R.string.settings_sort),
                prefs.getString("librarySort", "recent").equals("recent")
                        ? getString(R.string.library_sort_recent)
                        : getString(R.string.library_sort_title), true,
                () -> choice(getString(R.string.library_sort), new String[]{
                        getString(R.string.library_sort_recent),
                        getString(R.string.library_sort_title)},
                        new String[]{"recent", "title"}, "librarySort",
                        prefs.getString("librarySort", "recent")));

        section(getString(R.string.settings_reading_section));
        settingRow(getString(R.string.settings_reader_mode),
                prefs.getString("readerMode", "single").equals("continuous")
                        ? getString(R.string.reader_continuous) : getString(R.string.reader_single), true,
                () -> choice(getString(R.string.settings_reader_mode), new String[]{
                        getString(R.string.reader_single),
                        getString(R.string.reader_continuous)},
                        new String[]{"single", "continuous"}, "readerMode",
                        prefs.getString("readerMode", "single")));

        section(getString(R.string.settings_web_section));
        settingRow(getString(R.string.settings_web_zoom),
                getString(R.string.settings_zoom_value, prefs.getInt("webTextZoom", 100)), true,
                () -> Ui.dialog(this)
                        .setTitle(R.string.settings_web_zoom)
                        .setSingleChoiceItems(new String[]{
                                getString(R.string.settings_zoom_value, 80),
                                getString(R.string.settings_zoom_value, 100),
                                getString(R.string.settings_zoom_value, 120),
                                getString(R.string.settings_zoom_value, 140)},
                                Arrays.asList(80, 100, 120, 140)
                                        .indexOf(prefs.getInt("webTextZoom", 100)), (d, n) -> {
                                    int value = new int[]{80, 100, 120, 140}[n];
                                    prefs.edit().putInt("webTextZoom", value).apply();
                                    web.getSettings().setTextZoom(value);
                                    d.dismiss();
                                    renderList();
                                }).show());
        switchRow(R.string.settings_web_progress, "webLoading", true);
        switchRow(R.string.settings_web_restore, "restoreWebPage", true);
        String start = prefs.getString("startTab", "last");
        String[] starts = {"last", "discover", "library", "downloads"};
        String[] startLabels = {
                getString(R.string.settings_start_last),
                getString(R.string.nav_discover),
                getString(R.string.nav_library),
                getString(R.string.nav_downloads)};
        int index = Arrays.asList(starts).indexOf(start);
        settingRow(getString(R.string.settings_start_page), startLabels[Math.max(0, index)], true,
                () -> choice(getString(R.string.settings_start_page), startLabels, starts,
                        "startTab", start));
        settingRow(getString(R.string.settings_open_home), null, () -> {
            showBrowser(false);
            catalog.load(HOME);
        });
        settingRow(getString(R.string.settings_refresh_web), null, () -> {
            showTab("discover");
            web.reload();
        });
        settingRow(getString(R.string.settings_open_url), null, this::enterUrl);

        section(getString(R.string.settings_language_section));
        settingRow(getString(R.string.settings_language), languageLabel(), true, this::chooseLanguage);

        section(getString(R.string.settings_about_section));
        settingRow(getString(R.string.settings_about),
                getString(R.string.settings_about_detail,
                        BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), true,
                () -> startActivity(new Intent(this, AboutActivity.class)));
        settingsGroup = null;
    }

    private String languageLabel() {
        String tag = LocaleHelper.current(this);
        if (tag.startsWith("zh")) return getString(R.string.language_chinese);
        if (tag.startsWith("ja")) return getString(R.string.language_japanese);
        if (tag.startsWith("ko")) return getString(R.string.language_korean);
        if (tag.startsWith("ru")) return getString(R.string.language_russian);
        if (tag.startsWith("en")) return getString(R.string.language_english);
        return getString(R.string.language_system);
    }

    private void chooseLanguage() {
        String[] tags = {LocaleHelper.SYSTEM, "en", "zh-CN", "ja", "ko", "ru"};
        String[] labels = {
                getString(R.string.language_system),
                getString(R.string.language_english),
                getString(R.string.language_chinese),
                getString(R.string.language_japanese),
                getString(R.string.language_korean),
                getString(R.string.language_russian)};
        String current = LocaleHelper.current(this);
        int checked = 0;
        for (int n = 1; n < tags.length; n++) {
            if (current.startsWith(tags[n])) checked = n;
        }
        Ui.dialog(this)
                .setTitle(R.string.settings_language)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    LocaleHelper.set(this, tags[which]);
                    recreate();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void enterUrl() {
        EditText input = new EditText(this);
        input.setTag("openUrlInput");input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint(R.string.settings_enter_url_hint);
        input.setContentDescription(getString(R.string.settings_open_url));
        input.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        TextView errorText = Ui.text(this, "", 14, Ui.DANGER);
        errorText.setTag("openUrlError");
        AlertDialog dialog = Ui.dialog(this).setTitle(R.string.settings_open_url)
                .setView(inputForm(input,errorText)).setPositiveButton(R.string.settings_open_url,null)
                .setNegativeButton(R.string.action_cancel,null).create();
        inputDialog=dialog;
        dialog.setOnShowListener(ignored -> {
            Button open=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            open.setOnClickListener(view -> {
                String url=input.getText().toString().trim();
                if(!Names.https(url)){inputError(errorText,getString(R.string.settings_enter_url_invalid));return;}
                getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
                dialog.dismiss();clearBinding();
                if(CatalogRoutes.site(url)&&!Names.downloadUrl(url)){showBrowser(false);catalog.load(url);}
                else{showBrowser(true);web.loadUrl(url);}
            });
            input.setOnEditorActionListener((view,action,event)->{
                if(action!=EditorInfo.IME_ACTION_GO)return false;
                open.performClick();return true;
            });
            input.requestFocus();input.post(()->getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT));
        });
        dialog.setOnDismissListener(ignored->{if(inputDialog==dialog)inputDialog=null;});
        dialog.show();
    }

    void chooseFolder() {chooseFolder(-1);}

    private void chooseFolder(long jobId) {
        Store.Item item=jobId<0?null:store.item(jobId);
        if (jobId>=0 && (item==null || !Store.SAVE_FAILED.equals(item.status))) return;
        pendingFolderJob=jobId;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        String initial=item==null?prefs.getString("tree",""):item.tree;
        if (!initial.isEmpty()) try {
            Uri tree=Uri.parse(initial);intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree)));
        } catch (Exception ignored) {}
        startActivityForResult(intent,10);
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        long jobId=pendingFolderJob;
        if (request==10) pendingFolderJob=-1;
        if (request!=10 || result!=RESULT_OK || data==null || data.getData()==null) return;
        Store.Item item=jobId<0?null:store.item(jobId);
        if (jobId>=0 && (item==null || !Store.SAVE_FAILED.equals(item.status))) return;
        Uri uri=data.getData();
        try {
            int grants=data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if ((grants & Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0) throw new SecurityException();
            if ((grants & Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            else getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (jobId>=0) {
                ContentValues values=new ContentValues();values.put("tree",uri.toString());store.update(jobId,values);
                showTab("downloads");retry(store.item(jobId));
            } else {
                prefs.edit().putString("tree",uri.toString()).apply();toast(getString(R.string.downloads_saved_to));
                if (!currentTab.equals("discover")) renderList();
            }
        } catch (Exception e) {toast(getString(R.string.downloads_folder_failed));}
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        fitNavigationLabels();
        if (catalog != null) catalog.configurationChanged();
        if (currentTab.equals("library")) renderList();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
        out.putString("tab", currentTab);
        out.putString("libraryQuery", libraryQuery);
        if (libraryPane != null) libraryPane.save(out);
        else if (libraryState != null) out.putAll(libraryState);
        out.putLong("waitingJob", verifyingId);
        out.putLong("pendingFolderJob", pendingFolderJob);
        out.putBoolean("browserVisible", browserVisible);
        if (recoveryDialog != null) {
            out.putString("recoveryUrl", recoveryUrl);out.putString("recoveryTitle", recoveryTitle);
            out.putString("recoverySource", recoverySource);
        }
        catalog.save(out);
        CookieManager.getInstance().flush();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
        showTab(currentTab);
    }

    private void handleIntent(Intent intent) {
        Store.Item recovery = recoveryBook();
        if (recovery != null && intent.getLongExtra("recoverBook", -1) == recovery.id) {
            currentTab = "discover";browserVisible = false;catalog.load(recovery.source);
        }
        if (intent.hasExtra("tab")) currentTab = intent.getStringExtra("tab");
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String url = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (Names.https(url)) {
                currentTab = "discover";
                if (CatalogRoutes.site(url) && !Names.downloadUrl(url)) catalog.load(url);
                else {
                    browserVisible = true;
                    web.loadUrl(url);
                }
            }
        }
    }

    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(updates, new IntentFilter(DownloadService.EVENT),
                    Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(updates, new IntentFilter(DownloadService.EVENT),getPackageName()+".INTERNAL_EVENTS",null);
        }
        registered = true;
        if (resumedOnce && !currentTab.equals("discover")) renderList();
        resumedOnce = true;
        web.onResume();
    }

    @Override protected void onPause() {
        CookieManager.getInstance().flush();
        if (registered) {
            unregisterReceiver(updates);
            registered = false;
        }
        web.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        clearBackCallback.run();
        handler.removeCallbacksAndMessages(null);
        if (inputDialog != null) inputDialog.dismiss();
        if (recoveryDialog != null) recoveryDialog.dismiss();
        fileWorker.shutdown();
        if (libraryPane != null) libraryPane.close();
        if (catalog != null) catalog.close();
        web.destroy();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (currentTab.equals("discover") && browserVisible) showBrowser(false);
        else if (currentTab.equals("discover") && catalog.back()) return;
        else if (!currentTab.equals("discover")) showTab("discover");
        else super.onBackPressed();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    WebView testWeb() {
        return web;
    }

    String testEvents() {
        return browserEvents;
    }
}
