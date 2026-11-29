package com.magazinelibrary.app;

import android.app.AlertDialog;
import android.widget.ProgressBar;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Native presentation of the current browser response, fetched only on user navigation. */
final class NativeCatalog {
    final LinearLayout view;
    private final MainActivity host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final CatalogImages images;
    private final CatalogRequests requests;
    private boolean responseOnly;
    private boolean documentReady;
    private final LinearLayout body, controls, pager, topChrome;
    private final LinearLayout feedback;
    private final ScrollView scroll;
    private final PullRefreshLayout pull;
    private ChromeAnimator topChromeAnimator, pagerChrome;
    private ImmersiveScroll immersive;
    private final EditText search;
    private final TextView status;
    private final Button retryButton;
    private final Button categoryButton, monthButton, orderButton, submitButton, filtersButton;
    private final LinearLayout filters;
    private final View filterGap;
    private boolean compactControls;
    private int columns;
    private int configuredHeight;private float configuredFont;
    private final ArrayList<Option> categories = new ArrayList<>(), months = new ArrayList<>();
    private final LinkedHashMap<String, JSONObject> cache = new LinkedHashMap<>();

    private AlertDialog activeDialog;
    private String editorKind = "", editorRoute = "";
    private EditText editorInput;
    private TextView editorError;
    private Bundle pendingEditor, pendingSearch;
    private JSONObject data;
    private String script, requested = "", listUrl = MainActivity.HOME,
            category = MainActivity.HOME, categoryTitle = "", month = "", term = "",
            sort = "latest", notice = "";
    private int generation;
    private boolean loading, closed, challengeActive;
    private int readingToken=-1;
    private String renderedFingerprint="";
    private boolean blockContent;
    private String failedUrl="";
    private final java.util.LinkedHashSet<String> superseded=new java.util.LinkedHashSet<>();
    private final LinkedHashMap<String,Integer> positions=new LinkedHashMap<>();
    private final LinkedHashMap<String,PositionAnchor> anchors=new LinkedHashMap<>();
    private String renderedRoute="", preferredAnchorRoute="", restoringPositionRoute="", resetPositionRoute="";
    private int preferredAnchorY=-1, positionSequence;
    private ViewTreeObserver.OnPreDrawListener positionListener;
    private Download pendingDownload;

    private static final class PositionAnchor {
        final String tag;final float itemFraction, viewportFraction;final int y;
        final int width,windowHeight,contentHash;final float fontScale;
        PositionAnchor(String tag,float itemFraction,float viewportFraction,int y,int width,int windowHeight,float fontScale,int contentHash){
            this.tag=tag;this.itemFraction=itemFraction;this.viewportFraction=viewportFraction;this.y=y;
            this.width=width;this.windowHeight=windowHeight;this.fontScale=fontScale;this.contentHash=contentHash;
        }
        Bundle bundle(){Bundle state=new Bundle();state.putString("tag",tag);state.putFloat("item",itemFraction);state.putFloat("viewport",viewportFraction);state.putInt("y",y);state.putInt("width",width);state.putInt("height",windowHeight);state.putFloat("font",fontScale);state.putInt("content",contentHash);return state;}
        static PositionAnchor read(Bundle state){
            if(state==null)return null;String tag=state.getString("tag","");float item=state.getFloat("item"),viewport=state.getFloat("viewport");
            if(!validAnchorTag(tag)||!Float.isFinite(item)||!Float.isFinite(viewport)||item<0||item>1||viewport<0||viewport>1)return null;
            return new PositionAnchor(tag,item,viewport,Math.max(0,state.getInt("y")),state.getInt("width",-1),state.getInt("height",-1),state.getFloat("font",-1),state.getInt("content"));
        }
    }

    private static boolean validAnchorTag(String tag){return tag.isEmpty()||tag.startsWith("catalogItem:")||tag.startsWith("catalogPdf:")||tag.equals("catalogSummary")||tag.equals("catalogDescription")||tag.equals("catalogPdfsTitle")||tag.equals("catalogRelatedSearch");}

    private static class Option {
        String title, url;

        Option(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    private static class Download {
        String url, title, source;

        Download(String url, String title, String source) {
            this.url = url;
            this.title = title;
            this.source = source;
        }
    }

    NativeCatalog(MainActivity activity, Bundle saved) {
        host = activity;
        prefs = host.getSharedPreferences("settings", 0);
        images = new CatalogImages(host.testWeb(), handler);
        view = Ui.col(host);
        view.setBackgroundColor(Ui.BG);
        Ui.pad(view, 12, 4);

        topChrome = Ui.col(host);
        view.addView(topChrome);

        LinearLayout title = Ui.row(host);
        Ui.pad(title, 4, 2, 0, 2);
        title.addView(Ui.heading(host, str(R.string.catalog_title), 20),
                new LinearLayout.LayoutParams(0, -2, 1));
        Button website = Ui.chip(host, str(R.string.catalog_web), () -> {
            Ui.haptic(view);
            host.showBrowser(true);
        });
        website.setTag("catalogBrowser");
        website.setTextColor(Ui.ACCENT_TEXT);
        website.setBackground(Ui.insetSurface(host, Ui.CARD_ALT, 999, 0, 6));
        website.setPadding(Ui.dp(host, 13), 0, Ui.dp(host, 13), 0);
        title.addView(website);
        topChrome.addView(title);
        Ui.space(topChrome, 4);

        controls = Ui.col(host);
        LinearLayout query = Ui.row(host);
        search = new EditText(host);
        search.setHint(R.string.catalog_search_hint);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.MUTED);
        search.setBackground(Ui.insetSurface(host, Ui.CARD_ALT, 999, 0, 3));
        Ui.pad(search, 16, 0);
        search.setMinHeight(Ui.dp(host, 48));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setTag("catalogSearch");
        search.setContentDescription(str(R.string.catalog_search_hint));
        query.addView(search, new LinearLayout.LayoutParams(0, Ui.dp(host, 48), 1));
        submitButton = Ui.primaryButton(host, str(R.string.catalog_search), this::submit);
        submitButton.setTag("catalogSubmit");
        submitButton.setContentDescription(str(R.string.catalog_search));
        submitButton.setTooltipText(str(R.string.catalog_search));
        LinearLayout.LayoutParams submitLayout =
                new LinearLayout.LayoutParams(-2, Ui.dp(host, 48));
        submitLayout.setMargins(Ui.dp(host, 6), 0, 0, 0);
        query.addView(submitButton, submitLayout);
        filtersButton = Ui.button(host, "", this::filterSettings);
        filtersButton.setTag("catalogFilters");
        filtersButton.setContentDescription(str(R.string.catalog_filter_settings));
        filtersButton.setTooltipText(str(R.string.catalog_filter_settings));
        filtersButton.setMinWidth(Ui.dp(host, 48));filtersButton.setMinimumWidth(Ui.dp(host, 48));
        filtersButton.setTextSize(12);Ui.pad(filtersButton,8,0);
        LinearLayout.LayoutParams compactFilterLayout=new LinearLayout.LayoutParams(-2,Ui.dp(host,48));
        compactFilterLayout.setMargins(Ui.dp(host,6),0,0,0);
        query.addView(filtersButton,compactFilterLayout);
        controls.addView(query);
        search.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                submit();
                return true;
            }
            return false;
        });
        filterGap = new View(host);
        controls.addView(filterGap,new LinearLayout.LayoutParams(1,Ui.dp(host,2)));

        filters = Ui.row(host);
        categoryButton = chip(str(R.string.catalog_category, str(R.string.catalog_all)),
                () -> options(str(R.string.catalog_choose_category), categories, true));
        categoryButton.setTag("catalogCategory");
        monthButton = chip(str(R.string.catalog_month, str(R.string.catalog_month_any)),
                () -> options(str(R.string.catalog_choose_month), months, false));
        monthButton.setTag("catalogMonth");
        orderButton = chip(str(R.string.catalog_sort_latest), this::order);
        orderButton.setTag("catalogSort");
        filters.addView(categoryButton, new LinearLayout.LayoutParams(0, Ui.dp(host, 48), 1));
        LinearLayout.LayoutParams middle =
                new LinearLayout.LayoutParams(0, Ui.dp(host, 48), 1);
        middle.setMargins(Ui.dp(host, 6), 0, Ui.dp(host, 6), 0);
        filters.addView(monthButton, middle);
        filters.addView(orderButton, new LinearLayout.LayoutParams(Ui.dp(host, 84), Ui.dp(host, 48)));
        controls.addView(filters);
        topChrome.addView(controls);

        status = Ui.text(host, str(R.string.catalog_loading), 11.5f, Ui.MUTED);
        status.setTag("catalogStatus");
        Ui.pad(status, 4, 2, 4, 4);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setMaxLines(2);
        feedback=Ui.row(host);
        feedback.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        retryButton=Ui.textButton(host,str(R.string.action_retry),()->load(requested));
        retryButton.setTag("catalogRetry");retryButton.setVisibility(View.GONE);
        feedback.addView(retryButton);topChrome.addView(feedback);
        scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(host){
            @Override public boolean onInterceptTouchEvent(android.view.MotionEvent event){return blockContent||super.onInterceptTouchEvent(event);}
            @Override public boolean onTouchEvent(android.view.MotionEvent event){return blockContent||super.onTouchEvent(event);}
        };
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        scroll.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB)->{
            if((r-l!=oldR-oldL||b-t!=oldB-oldT)&&restoringPositionRoute.isEmpty()
                    &&!renderedRoute.isEmpty()&&renderedRoute.equals(preferredAnchorRoute)
                    &&scroll.getScrollY()==preferredAnchorY)restorePosition(renderedRoute);
        });
        scroll.setOnTouchListener((v, event) -> {
            if (immersive != null) immersive.touch(event.getActionMasked());
            return false;
        });
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (immersive != null) immersive.onScrollY(y);
        });
        pull = new PullRefreshLayout(host);
        pull.addContent(scroll);
        pull.setTarget(scroll);
        pull.setListener(() -> {
            revealChrome();
            load(data != null && data.optBoolean("detail") ? requested : listUrl);
        });
        view.addView(pull, new LinearLayout.LayoutParams(-1, 0, 1));
        pager = Ui.row(host);
        Ui.pad(pager, 2, 4);
        view.addView(pager);
        topChromeAnimator = new ChromeAnimator(view, topChrome, true);
        pagerChrome = new ChromeAnimator(view, pager, false);
        immersive = new ImmersiveScroll(new ImmersiveScroll.Host() {
            @Override public boolean canHideChrome() {
                return scroll.getHeight() > 0
                        && body.getHeight() > scroll.getHeight() + Ui.dp(host, 160)
                        && scroll.getScrollY() > Ui.dp(host, 220)
                        && !search.hasFocus();
            }
            @Override public boolean chromeHidden() {
                return topChromeAnimator.isHidden() || pagerChrome.isHidden();
            }
            @Override public boolean chromeBusy() {
                return topChromeAnimator.isAnimating() || pagerChrome.isAnimating();
            }
            @Override public void setChromeHidden(boolean hidden) {
                NativeCatalog.this.setChromeHidden(hidden);
            }
        });

        try (InputStream in = host.getAssets().open("catalog.js")) {
            script = readAll(in);
        } catch (IOException e) {
            script = "(()=>({}))";
        }
        String requestScript;
        try (InputStream in = host.getAssets().open("catalog-request.js")) {
            requestScript = readAll(in);
        } catch (IOException e) { requestScript = "(()=>false)"; }
        requests = new CatalogRequests(host.testWeb(), handler, requestScript, script);
        listUrl = prefs.getString("catalogList", MainActivity.HOME);
        category = prefs.getString("catalogCategory", MainActivity.HOME);
        categoryTitle = prefs.getString("catalogCategoryTitle", "");
        month = prefs.getString("catalogMonth", "");
        term = prefs.getString("catalogTerm", "");
        sort = prefs.getString("catalogSort", "latest");
        if (saved != null) {
            listUrl = saved.getString("catalogList", MainActivity.HOME);
            category = saved.getString("catalogCategory", MainActivity.HOME);
            categoryTitle = saved.getString("catalogCategoryTitle", "");
            month = saved.getString("catalogMonth", "");
            term = saved.getString("catalogTerm", "");
            sort = saved.getString("catalogSort", "latest");
            pendingEditor = saved.getBundle("catalogEditor");
            pendingSearch = saved.getBundle("catalogSearchEditor");
            Bundle offsets = saved.getBundle("catalogPositions");
            if (offsets != null) for (String route : offsets.keySet()) {
                if (positions.size() < 16 && CatalogRoutes.site(route))
                    positions.put(route, Math.max(0, offsets.getInt(route)));
            }
            Bundle savedAnchors=saved.getBundle("catalogAnchors");
            if(savedAnchors!=null)for(String route:positions.keySet()){
                PositionAnchor anchor=PositionAnchor.read(savedAnchors.getBundle(route));
                if(anchor!=null)anchors.put(route,anchor);
            }
        }
        search.setText(pendingSearch == null ? term : pendingSearch.getString("text", term));
        configureLayout();
        updateChips();
    }

    private void buttonIcon(Button button, int resource) {
        android.graphics.drawable.Drawable icon=host.getDrawable(resource);
        icon.setBounds(0,0,Ui.dp(host,24),Ui.dp(host,24));
        button.setCompoundDrawables(icon,null,null,null);
        button.setCompoundDrawablePadding(Ui.dp(host,4));
        button.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(button==submitButton?Ui.ON_ACCENT:Ui.ACCENT));
    }

    private void configureLayout() {
        android.content.res.Configuration config=host.getResources().getConfiguration();
        configuredHeight=config.screenHeightDp;configuredFont=config.fontScale;
        compactControls=config.fontScale>=1.4f||config.screenWidthDp<360||config.screenHeightDp<450;
        columns=Math.max(1,Math.min(4,(config.screenWidthDp-32)/Math.round(150*Math.max(1,config.fontScale-.15f))));
        filters.setVisibility(compactControls?View.GONE:View.VISIBLE);
        filterGap.setVisibility(compactControls?View.GONE:View.VISIBLE);
        filtersButton.setVisibility(compactControls?View.VISIBLE:View.GONE);
        LinearLayout.LayoutParams submitLayout=(LinearLayout.LayoutParams)submitButton.getLayoutParams();
        submitLayout.width=compactControls?Ui.dp(host,48):-2;
        submitButton.setMinWidth(Ui.dp(host,compactControls?48:64));
        submitButton.setMinimumWidth(Ui.dp(host,compactControls?48:64));
        submitButton.setPadding(Ui.dp(host,12),0,Ui.dp(host,12),0);
        submitButton.setText(compactControls?"":str(R.string.catalog_search));
        if(compactControls)buttonIcon(submitButton,R.drawable.ic_search);
        else submitButton.setCompoundDrawables(null,null,null,null);
        submitButton.setLayoutParams(submitLayout);
        buttonIcon(filtersButton,R.drawable.ic_filters);
    }

    void configurationChanged() {
        rememberPosition();
        boolean previousCompact=compactControls;int previousColumns=columns;
        configureLayout();
        if(previousCompact!=compactControls||previousColumns!=columns){
            renderedFingerprint="";render();
        } else if(!renderedRoute.isEmpty())restorePosition(renderedRoute);
    }

    private String str(int id, Object... args) {
        return host.getString(id, args);
    }

    private static String readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int size;
        while ((size = in.read(buffer)) != -1) out.write(buffer, 0, size);
        return out.toString("UTF-8");
    }

    void start(Bundle saved) {
        String url = saved == null
                ? (prefs.getBoolean("restoreWebPage", true)
                ? prefs.getString("catalogUrl", MainActivity.HOME) : MainActivity.HOME)
                : saved.getString("catalogUrl", MainActivity.HOME);
        if (!CatalogRoutes.site(url) || Names.downloadUrl(url)) url = MainActivity.HOME;
        requested = url;
        if (saved != null) {
            try {
                String snapshot = saved.getString("catalogData", "");
                if (!snapshot.isEmpty()) {
                    data = new JSONObject(snapshot);
                    updateOptions(data);
                    cache.put(data.optString("url"), data);
                    render();
                }
            } catch (Exception ignored) {
            }
            if (host.testWeb().getUrl()!=null && (url.equals(host.testWeb().getUrl())
                    || saved.getBoolean("browserVisible",false) || saved.getLong("waitingJob",-1)>=0)) {
                pageStarted(host.testWeb().getUrl());
                pageFinished(host.testWeb().getUrl());
            } else request(url, false);
        } else {
            load(url);
        }
        view.post(this::restoreEditors);
    }

    private Button chip(CharSequence title, Runnable action) {
        Button b = Ui.chip(host, title, action);
        b.setTextSize(12);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Ui.dp(host, 6), 0, Ui.dp(host, 6), 0);
        return b;
    }

    private void submit() {
        term = search.getText().toString().trim();
        host.getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        pendingDownload = null;
        load(CatalogRoutes.query(term, category, month));
    }

    private void hideKeyboard() {
        InputMethodManager keyboard = host.getSystemService(InputMethodManager.class);
        if (activeDialog != null && activeDialog.getWindow() != null) {
            keyboard.hideSoftInputFromWindow(
                    activeDialog.getWindow().getDecorView().getWindowToken(), 0);
        }
        keyboard.hideSoftInputFromWindow(view.getWindowToken(), 0);
        search.clearFocus();
    }

    void load(String url) {
        if (!CatalogRoutes.site(url) || Names.downloadUrl(url)) return;
        pendingDownload = null;
        request(url);
    }

    private void request(String url) {
        request(url, true);
    }

    private void request(String url, boolean savePosition) {
        requests.cancel();
        responseOnly = false;
        if (savePosition) rememberPosition();generation++;
        if(!requested.isEmpty()&&!requested.equals(url))superseded.add(requested);
        superseded.remove(url);while(superseded.size()>12)superseded.remove(superseded.iterator().next());
        failedUrl="";feedback.setVisibility(View.VISIBLE);
        if(!URI.create(url).getPath().startsWith("/all/"))restoreFilters(url);
        retryButton.setVisibility(View.GONE);
        notice = "";
        requested = url;
        loading = true;
        status.setText(R.string.catalog_loading);
        JSONObject cached = cache.get(url);
        if (cached != null) {
            data = cached;
            if(!cached.optBoolean("detail"))restoreFilters(url);
            render();
        } else if(data==null) {
            body.removeAllViews();
            ProgressBar progress = new ProgressBar(host);
            body.addView(progress, new LinearLayout.LayoutParams(Ui.dp(host, 30), Ui.dp(host, 30)));
        }
        updateInteraction();
        // Lists need only one response. Details keep the real document for the site's
        // download preparation handlers; the first request also establishes the session.
        if (data != null && documentReady && !challengeActive && pendingDownload == null
                && !URI.create(url).getPath().startsWith("/all/")
                && CatalogRoutes.site(host.testWeb().getUrl())
                && !Names.downloadUrl(host.testWeb().getUrl())) {
            responseOnly = true;
            host.showNativeCatalog();
            int token = generation;
            requests.fetch(url, new CatalogRequests.Result() {
                public void ready(JSONObject page) {
                    if (closed || token != generation) return;
                    try { accept(page, url); }
                    catch (JSONException e) { error(str(R.string.catalog_load_failed)); }
                }
                public void navigate() {
                    if (closed || token != generation) return;
                    responseOnly = false;
                    documentReady = false;
                    images.documentStarted();
                    host.loadCatalogPage(url);
                }
                public void failed() {
                    if (!closed && token == generation) error(str(R.string.browser_network_error_short));
                }
            });
        } else {
            documentReady = false;
            images.documentStarted();
            host.loadCatalogPage(url);
        }
    }

    void revealChrome() {
        if (topChromeAnimator != null) topChromeAnimator.setHidden(false);
        if (pagerChrome != null && (data == null || !data.optBoolean("detail")))
            pagerChrome.setHidden(false);
        host.setNavHidden(false);
    }

    void setChromeHidden(boolean hidden) {
        if (topChromeAnimator != null) topChromeAnimator.setHidden(hidden);
        if (pagerChrome != null && (data == null || !data.optBoolean("detail")))
            pagerChrome.setHidden(hidden);
        host.setNavHidden(hidden);
    }

    void openWebsite() {
        requests.cancel();
        responseOnly = false;
        generation++;
        if (CatalogRoutes.site(requested)
                && (!Objects.equals(requested, host.testWeb().getUrl()) || requested.equals(failedUrl))) {
            documentReady = false;
            images.documentStarted();
            loading = true;
            failedUrl = "";
            status.setText(R.string.catalog_loading);
            host.testWeb().loadUrl(requested);
        }
    }

    private Rect anchorRect(View child){Rect rect=new Rect(0,0,child.getWidth(),child.getHeight());body.offsetDescendantRectToMyCoords(child,rect);return rect;}
    private View firstAnchor(View child,int top,int bottom){
        Object tag=child.getTag();
        if(tag instanceof String text&&!text.isEmpty()&&validAnchorTag(text)){
            Rect rect=anchorRect(child);int visible=Math.min(bottom,rect.bottom)-Math.max(top,rect.top);
            int minimum=Math.max(1,Math.min(Ui.dp(host,48),Math.min(rect.height()/5,(bottom-top)/3)));
            return rect.height()>0&&visible>=minimum?child:null;
        }
        if(child instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=firstAnchor(group.getChildAt(n),top,bottom);if(found!=null)return found;}
        return null;
    }
    private PositionAnchor pointAnchor(String tag,float item,float viewport,int y){
        return new PositionAnchor(tag,item,viewport,y,scroll.getWidth(),configuredHeight,configuredFont,renderedFingerprint.hashCode());
    }
    private PositionAnchor anchorAt(PositionAnchor anchor,int y){return pointAnchor(anchor.tag,anchor.itemFraction,anchor.viewportFraction,y);}
    private boolean sameAnchorLayout(PositionAnchor anchor){
        return anchor.width==scroll.getWidth()&&anchor.windowHeight==configuredHeight
                &&Math.abs(anchor.fontScale-configuredFont)<.001f&&anchor.contentHash==renderedFingerprint.hashCode();
    }
    private PositionAnchor currentAnchor(View selected){
        int y=scroll.getScrollY(),height=scroll.getHeight();
        if(y==0&&selected==null)return pointAnchor("",0,0,0);
        if(selected!=null){Rect rect=anchorRect(selected);if(rect.bottom<=y||rect.top>=y+height)selected=null;}
        boolean clicked=selected!=null;
        View target=clicked?selected:firstAnchor(body,y,y+height);
        if(target==null||height<=0)return pointAnchor("",0,0,y);
        Rect rect=anchorRect(target);float top=Math.max(y,rect.top),bottom=Math.min(y+height,rect.bottom);
        float point=clicked?(top+bottom)/2f:top;
        return pointAnchor((String)target.getTag(),Math.max(0,Math.min(1,(point-rect.top)/rect.height())),Math.max(0,Math.min(1,(point-y)/height)),y);
    }
    private void storePosition(String route,PositionAnchor anchor){
        positions.remove(route);anchors.remove(route);positions.put(route,anchor.y);anchors.put(route,anchor);
        while(positions.size()>16){String oldest=positions.keySet().iterator().next();positions.remove(oldest);anchors.remove(oldest);}
        preferredAnchorRoute=route;preferredAnchorY=anchor.y;
    }
    private void rememberPosition(){
        if(renderedRoute.isEmpty()||body.getHeight()<=0||scroll.getHeight()<=0||renderedRoute.equals(restoringPositionRoute))return;
        PositionAnchor preferred=anchors.get(renderedRoute);
        storePosition(renderedRoute,preferred!=null&&renderedRoute.equals(preferredAnchorRoute)&&scroll.getScrollY()==preferredAnchorY?preferred:currentAnchor(null));
    }
    private void rememberSelected(View selected){
        if(!renderedRoute.isEmpty()&&restoringPositionRoute.isEmpty())storePosition(renderedRoute,currentAnchor(selected));
    }
    private void resetPosition(String route){positions.remove(route);anchors.remove(route);preferredAnchorRoute="";resetPositionRoute=route;}
    private void cancelPositionRestore(){
        positionSequence++;if(positionListener!=null&&body.getViewTreeObserver().isAlive())body.getViewTreeObserver().removeOnPreDrawListener(positionListener);
        positionListener=null;restoringPositionRoute="";
    }
    private void restorePosition(String route){
        cancelPositionRestore();restoringPositionRoute=route;int token=positionSequence;
        positionListener=new ViewTreeObserver.OnPreDrawListener(){
            @Override public boolean onPreDraw(){
                if(closed||token!=positionSequence||!route.equals(renderedRoute)){if(body.getViewTreeObserver().isAlive())body.getViewTreeObserver().removeOnPreDrawListener(this);return true;}
                if(!view.isShown()||body.getHeight()<=0||scroll.getHeight()<=0)return true;
                body.getViewTreeObserver().removeOnPreDrawListener(this);positionListener=null;
                PositionAnchor anchor=anchors.get(route);int y=positions.getOrDefault(route,0);View target=null;
                if(anchor!=null&&!anchor.tag.isEmpty())target=body.findViewWithTag(anchor.tag);
                // Identical content/window keeps exact pixels despite temporary editor/IME
                // remeasurement. Reflow or changed results use the magazine identity instead.
                if(target!=null&&target.getHeight()>0&&!sameAnchorLayout(anchor)){Rect rect=anchorRect(target);y=Math.round(rect.top+anchor.itemFraction*rect.height()-anchor.viewportFraction*scroll.getHeight());}
                int before=scroll.getScrollY();scroll.scrollTo(0,Math.max(0,y));restoringPositionRoute="";
                storePosition(route,target==null?currentAnchor(null):anchorAt(anchor,scroll.getScrollY()));
                if(before!=scroll.getScrollY()){scroll.invalidate();return false;}return true;
            }
        };
        body.getViewTreeObserver().addOnPreDrawListener(positionListener);body.invalidate();
    }
    private void updateInteraction(){
        blockContent=loading&&data!=null&&!requested.equals(data.optString("url"));
        body.setAlpha(blockContent?.55f:1f);
        body.setImportantForAccessibility(blockContent?View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    void pageStarted(String url) {
        if(superseded.contains(url)&&!url.equals(requested))return;
        if (responseOnly && !Objects.equals(url, requested)) return;
        requests.cancel();responseOnly=false;documentReady=false;
        failedUrl="";
        images.documentStarted();
        generation++;
        if (!CatalogRoutes.site(url) || Names.downloadUrl(url)) return;
        requested = url;
        loading = true;
        status.setText(R.string.catalog_loading);
        updateInteraction();
        int token = generation;
        handler.postDelayed(() -> read(token, 0), 500);
    }

    void pageFinished(String url) {
        if (superseded.contains(url) && !Objects.equals(url, requested)) return;
        if (!responseOnly && CatalogRoutes.site(url) && !Names.downloadUrl(url)
                && !url.equals(failedUrl) && url.equals(host.testWeb().getUrl())) {
            // A completed same-site redirect may have a different canonical URL.
            requested = url;
            read(generation, 0);
        }
    }

    private void read(int token, int attempt) {
        if (closed || token != generation || readingToken==token) return;
        String source = host.testWeb().getUrl();
        if (!CatalogRoutes.site(source) || Names.downloadUrl(source)
                || !Objects.equals(source, requested)) return;
        readingToken=token;
        host.testWeb().evaluateJavascript("JSON.stringify((" + script + ")(document,location.href))", raw -> {
            if(token==generation)readingToken=-1;
            if (closed || token != generation || !Objects.equals(source, host.testWeb().getUrl())) return;
            try {
                Object value = new JSONTokener(raw).nextValue();
                JSONObject page = new JSONObject((String) value);
                if(!source.equals(page.optString("url"))){if(attempt<70)handler.postDelayed(()->read(token,attempt+1),300);return;}
                if (page.optBoolean("challenge")) {
                    challenge();
                    return;
                }
                JSONArray items = page.optJSONArray("items");
                boolean detail = page.optBoolean("detail");
                boolean recognized = detail || (items != null && items.length() > 0) || page.optBoolean("empty");
                if (!recognized) {
                    if (attempt < 70) {
                        handler.postDelayed(() -> read(token, attempt + 1), 500);
                        return;
                    }
                    error(str(R.string.catalog_unsupported));
                    return;
                }
                accept(page, source);
            } catch (Exception e) {
                if (attempt < 20) handler.postDelayed(() -> read(token, attempt + 1), 500);
                else error(str(R.string.catalog_load_failed));
            }
        });
    }

    private void accept(JSONObject page, String source) throws JSONException {
        String url = page.optString("url", source);
        if (!CatalogRoutes.site(url) || Names.downloadUrl(url)) throw new JSONException("Invalid response URL");
        if (data == null || !url.equals(data.optString("url"))) images.reset();
        status.setContentDescription(null);
        if (!responseOnly) documentReady = true;
        if (documentReady) images.documentReady();
        loading = false;
        feedback.setVisibility(View.VISIBLE);retryButton.setVisibility(View.GONE);
        data = page;
        updateOptions(page);
        requested = page.optString("url", source);
        prefs.edit().putString("catalogUrl", requested).apply();
        if (!page.optBoolean("detail")) {
            listUrl = requested;
            restoreFilters(requested);
        }
        cache.put(requested, page);
        while (cache.size() > 8) cache.remove(cache.keySet().iterator().next());
        render();
        updateInteraction();
        restoreEditors();
        if (pull != null) pull.finishRefresh();
        if (challengeActive) {
            challengeActive = false;
            host.showVerificationBrowser(false);
        }
        Download download = pendingDownload;
        if (download != null && Objects.equals(download.source, requested)) {
            pendingDownload = null;
            boolean exists = false;
            JSONArray links = page.optJSONArray("pdfs");
            if (links != null) {
                for (int n = 0; n < links.length(); n++) {
                    if (download.url.equals(links.getJSONObject(n).optString("url"))) exists = true;
                }
            }
            if (exists) host.prepareNativeDownload(download.url, download.title, download.source);
            else error(str(R.string.catalog_pdf_changed));
        }
    }

    void challenge() {
        if (pull != null) pull.finishRefresh();
        challengeActive = true;
        loading = false;
        notice = str(R.string.catalog_challenge);
        status.setText(notice);
        host.showVerificationBrowser(true);
    }

    boolean challengeActive() {
        return challengeActive;
    }

    /** The manual challenge cleared: request the interrupted route again in the same session. */
    void verified() {
        if (!challengeActive) return;
        challengeActive = false;
        notice = "";
        loading = true;
        status.setText(R.string.catalog_loading);
        host.showNativeCatalog();
        if (!requested.isEmpty()) load(requested);
    }

    void pageError(String url,String message){if(Objects.equals(url,requested)&&!responseOnly)error(message);}

    void error(String message) {
        if (pull != null) pull.finishRefresh();
        requests.cancel();
        generation++;failedUrl=requested;loading=false;notice=message;updateInteraction();
        if(data!=null){feedback.setVisibility(View.VISIBLE);status.setText(R.string.catalog_cached_error);status.setContentDescription(message);retryButton.setVisibility(View.VISIBLE);return;}
        feedback.setVisibility(View.GONE);pager.setVisibility(View.GONE);renderedFingerprint="";cancelPositionRestore();renderedRoute="";body.removeAllViews();Ui.space(body,24);
        LinearLayout card=Ui.col(host);Ui.pad(card,18,20);card.setBackground(Ui.surface(Ui.CARD,Ui.dp(host,18)));Ui.clipRounded(card,18);
        card.addView(Ui.heading(host,str(R.string.catalog_error_title),20));Ui.space(card,10);
        TextView description=Ui.text(host,str(R.string.catalog_error_detail),14,Ui.MUTED);description.setLineSpacing(Ui.dp(host,3),1);card.addView(description);Ui.space(card,20);
        LinearLayout actions=Ui.row(host);Button retry=Ui.primaryButton(host,str(R.string.action_retry),()->load(requested.isEmpty()?listUrl:requested));retry.setTag("catalogRetryEmpty");actions.addView(retry,new LinearLayout.LayoutParams(0,Ui.dp(host,48),1));
        actions.addView(Ui.textButton(host,str(R.string.action_open_web),()->host.showBrowser(true)),new LinearLayout.LayoutParams(0,Ui.dp(host,48),1));card.addView(actions);Ui.space(card,8);
        card.addView(Ui.textButton(host,str(R.string.nav_library),()->host.showTab("library")));body.addView(card);
    }

    void downloadStatus(String message) {
        notice = message;
        status.setText(message);
    }

    void sync() {
        pageFinished(host.testWeb().getUrl());
    }

    private void updateOptions(JSONObject page) throws JSONException {
        merge(categories, page.optJSONArray("options"));
        merge(months, page.optJSONArray("months"));
    }

    private void restoreFilters(String url) {
        try {
            URI uri = URI.create(url);
            Map<String, String> params = new HashMap<>();
            if (uri.getRawQuery() != null) {
                for (String pair : uri.getRawQuery().split("&")) {
                    String[] parts = pair.split("=", 2);
                    params.put(parts[0], parts.length == 2
                            ? URLDecoder.decode(parts[1], "UTF-8") : "");
                }
            }
            String previousTerm = term;
            term = params.getOrDefault("s", "");
            if (!search.hasFocus() && search.getText().toString().equals(previousTerm)) search.setText(term);
            month = "";
            if (params.getOrDefault("year", "").matches("\\d{4}")
                    && params.getOrDefault("monthnum", "").matches("\\d{1,2}")) {
                month = params.get("year") + "/"
                        + String.format(Locale.ROOT, "%02d", Integer.parseInt(params.get("monthnum")));
            }
            String path = uri.getPath().replaceFirst("/page/\\d+/?$", "/");
            if (path.matches("/\\d{4}/\\d{2}/")) month = path.substring(1, path.length() - 1);
            category = MainActivity.HOME;
            categoryTitle = "";
            String slug = params.getOrDefault("category_name", "");
            for (Option option : categories) {
                String optionPath = URI.create(option.url).getPath();
                if (!slug.isEmpty()
                        ? optionPath.replaceAll("/+$", "").endsWith("/" + slug)
                        : optionPath.equals(path)) {
                    category = option.url;
                    categoryTitle = option.title;
                    break;
                }
            }
            updateChips();
            prefs.edit()
                    .putString("catalogList", listUrl)
                    .putString("catalogCategory", category)
                    .putString("catalogCategoryTitle", categoryTitle)
                    .putString("catalogMonth", month)
                    .putString("catalogTerm", term)
                    .putString("catalogSort", sort)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private void merge(ArrayList<Option> target, JSONArray incoming) throws JSONException {
        if (incoming == null) return;
        for (int n = 0; n < incoming.length(); n++) {
            JSONObject option = incoming.getJSONObject(n);
            String url = option.optString("url"), title = option.optString("title");
            if (CatalogRoutes.site(url) && !title.trim().isEmpty()
                    && target.stream().noneMatch(x -> x.url.equals(url))) {
                target.add(new Option(title.substring(0, Math.min(80, title.length())), url));
            }
        }
    }

    private void updateChips() {
        String name = category.equals(MainActivity.HOME) || categoryTitle.isEmpty()
                ? str(R.string.catalog_all) : categoryTitle;
        categoryButton.setText(str(R.string.catalog_chip_value,
                str(R.string.catalog_category, name)));
        monthButton.setText(str(R.string.catalog_chip_value, month.isEmpty()
                ? str(R.string.catalog_month, str(R.string.catalog_month_any)) : month));
        orderButton.setText(str(R.string.catalog_chip_value, sortLabel()));
        Ui.chipState(categoryButton, !category.equals(MainActivity.HOME));
        Ui.chipState(monthButton, !month.isEmpty());
        Ui.chipState(orderButton, !sort.equals("latest"));
        int active=(!category.equals(MainActivity.HOME)?1:0)+(!month.isEmpty()?1:0)+(!sort.equals("latest")?1:0);
        filtersButton.setText(active==0?"":String.valueOf(active));
        if(android.os.Build.VERSION.SDK_INT>=30)
            filtersButton.setStateDescription(str(R.string.catalog_active_filters,active));
        else filtersButton.setContentDescription(str(R.string.catalog_filter_settings)+", "+str(R.string.catalog_active_filters,active));
    }

    private void filterSettings() {
        LinearLayout panel=Ui.col(host);Ui.pad(panel,16,8);
        ScrollView content=new ScrollView(host);content.addView(panel);
        AlertDialog dialog=Ui.dialog(host).setTitle(R.string.catalog_filter_settings)
                .setView(content).setNegativeButton(R.string.action_close,null).create();
        String[] labels={categoryButton.getText().toString(),monthButton.getText().toString(),
                str(R.string.catalog_sort_this_page)+": "+sortLabel()};
        String[] tags={"catalogCategory","catalogMonth","catalogSort"};
        Runnable[] actions={()->options(str(R.string.catalog_choose_category),categories,true),
                ()->options(str(R.string.catalog_choose_month),months,false),this::order};
        for(int n=0;n<labels.length;n++){
            int index=n;
            Button choice=Ui.button(host,labels[n],()->{dialog.dismiss();actions[index].run();});
            choice.setTag(tags[n]);choice.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            choice.setMaxLines(4);Ui.pad(choice,12,8);
            panel.addView(choice,new LinearLayout.LayoutParams(-1,-2));Ui.space(panel,6);
        }
        Button reset=Ui.textButton(host,str(R.string.catalog_reset_filters),()->{
            dialog.dismiss();
            boolean routeChanged=!category.equals(MainActivity.HOME)||!month.isEmpty();
            category=MainActivity.HOME;categoryTitle="";month="";sort="latest";
            prefs.edit().putString("catalogSort",sort).apply();updateChips();
            if(routeChanged){term=search.getText().toString().trim();load(CatalogRoutes.query(term,category,month));}
            else{if(data!=null)resetPosition(data.optString("url"));renderedFingerprint="";render();}
        });
        reset.setTag("catalogResetFilters");reset.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        panel.addView(reset,new LinearLayout.LayoutParams(-1,-2));
        showDialog(dialog,"filters",null);
    }

    private String sortLabel() {
        if (sort.equals("title")) return str(R.string.catalog_sort_title);
        if (sort.equals("oldest")) return str(R.string.catalog_sort_oldest);
        return str(R.string.catalog_sort_latest);
    }

    private void options(String title, ArrayList<Option> values, boolean isCategory) {
        if (values.isEmpty() && isCategory) {
            Toast.makeText(host, R.string.catalog_wait_page, Toast.LENGTH_SHORT).show();
            return;
        }
        hideKeyboard();
        LinearLayout heading = Ui.col(host);
        Ui.pad(heading, 16, 8);
        TextView label=Ui.heading(host,title,20);label.setAccessibilityHeading(true);
        heading.addView(label);
        EditText filter = new EditText(host);
        filter.setTag(isCategory ? "catalogCategorySearch" : "catalogMonthSearch");
        filter.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_FILTER);
        filter.setSingleLine(true);
        filter.setHint(str(isCategory ? R.string.catalog_filter_categories : R.string.catalog_filter_months));
        filter.setContentDescription(filter.getHint());
        filter.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        LinearLayout inputRow=Ui.row(host);
        inputRow.addView(filter,new LinearLayout.LayoutParams(0,-2,1));
        Button compactClose=Ui.textButton(host,str(R.string.action_close),()->{if(activeDialog!=null)activeDialog.dismiss();});
        compactClose.setTag("catalogFilterClose");compactClose.setMaxLines(1);compactClose.setVisibility(View.GONE);
        inputRow.addView(compactClose,new LinearLayout.LayoutParams(-2,-2));heading.addView(inputRow);
        TextView empty=Ui.text(host,str(R.string.catalog_filter_empty),14,Ui.MUTED);
        empty.setVisibility(View.GONE);empty.setTag("catalogFilterEmpty");heading.addView(empty);
        ArrayList<Option> visible = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        int[] floatingInputGutter={0};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(host, android.R.layout.simple_list_item_1, labels){
            @Override public View getView(int position,View convertView,ViewGroup parent){
                View row=super.getView(position,convertView,parent);
                row.setPaddingRelative(Ui.dp(host,16)+floatingInputGutter[0],row.getPaddingTop(),Ui.dp(host,16),row.getPaddingBottom());
                return row;
            }
        };
        Runnable refresh = () -> {
            visible.clear();labels.clear();
            String query=filter.getText().toString().trim().toLowerCase(Locale.ROOT);
            Option all=new Option(str(isCategory?R.string.catalog_category_all:R.string.catalog_month_any),isCategory?MainActivity.HOME:"");
            if(query.isEmpty()||all.title.toLowerCase(Locale.ROOT).contains(query))visible.add(all);
            if(!isCategory){Option manual=new Option(str(R.string.catalog_manual_month),"manual-month");if(query.isEmpty()||manual.title.toLowerCase(Locale.ROOT).contains(query))visible.add(manual);}
            for(Option value:values)if(value.title.toLowerCase(Locale.ROOT).contains(query))visible.add(value);
            for(Option value:visible)labels.add(value.title);
            adapter.notifyDataSetChanged();
        };
        refresh.run();
        AlertDialog dialog=Ui.dialog(host).setCustomTitle(heading).setAdapter(adapter,null)
                .setNegativeButton(R.string.action_close,null).create();
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){refresh.run();}
            public void afterTextChanged(Editable text){}
        });
        showDialog(dialog,isCategory?"category":"months",filter);
        // AlertDialog only inspects its custom content for editors; this editor is in
        // the list heading, so explicitly allow the window to become an IME target.
        dialog.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        dialog.getWindow().getDecorView().setAccessibilityPaneTitle(title);
        android.graphics.drawable.Drawable originalBackground=dialog.getWindow().getDecorView().getBackground();
        boolean[] shortApplied={false};
        View buttonContainer=(View)dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getParent();
        while(buttonContainer.getParent() instanceof ViewGroup parent&&parent.getChildCount()==1)buttonContainer=parent;
        View footer=buttonContainer;
        int inputStart=filter.getPaddingStart(),inputEnd=filter.getPaddingEnd();
        Runnable layout=()->{
            if(!dialog.isShowing())return;
            android.graphics.Rect available=new android.graphics.Rect();
            heading.getWindowVisibleDisplayFrame(available);
            int fullHeight=android.os.Build.VERSION.SDK_INT>=30?host.getWindowManager().getCurrentWindowMetrics().getBounds().height():host.getWindow().getDecorView().getHeight();
            boolean ime=keyboardVisible(filter);
            int[] location=new int[2];dialog.getWindow().getDecorView().getLocationOnScreen(location);
            int center=location[1]+dialog.getWindow().getDecorView().getHeight()/2;
            int taskCenter=android.os.Build.VERSION.SDK_INT>=30?host.getWindowManager().getCurrentWindowMetrics().getBounds().centerY():fullHeight/2;
            // A handwriting transition can leave the old docked visible frame behind.
            // The centered dialog's actual position then follows the full task instead.
            boolean centeredOnTask=Math.abs(center-taskCenter)+Ui.dp(host,24)<Math.abs(center-available.centerY());
            boolean floating=ime&&(available.height()>=fullHeight-Ui.dp(host,96)||centeredOnTask);
            int gutter=floating?Ui.dp(host,64):0;
            if(floatingInputGutter[0]!=gutter){
                floatingInputGutter[0]=gutter;
                // The floating IME has no resizing inset. Keep its leading toolbar
                // outside the text while preserving the editor's handwriting bounds.
                label.setPaddingRelative(gutter,0,0,0);empty.setPaddingRelative(gutter,0,0,0);
                filter.setPaddingRelative(inputStart+gutter,filter.getPaddingTop(),inputEnd,filter.getPaddingBottom());
                ListView results=dialog.getListView();
                for(int n=0;n<results.getChildCount();n++){View row=results.getChildAt(n);row.setPaddingRelative(Ui.dp(host,16)+gutter,row.getPaddingTop(),Ui.dp(host,16),row.getPaddingBottom());}
            }
            int usableHeight=ime&&!floating?available.height():fullHeight;
            boolean shortWindow=usableHeight>0&&usableHeight<Ui.dp(host,300);
            boolean compactActions=shortWindow&&ime;
            int compactVisibility=compactActions?View.VISIBLE:View.GONE;
            if(compactClose.getVisibility()!=compactVisibility){compactClose.setVisibility(compactVisibility);footer.setVisibility(compactActions?View.GONE:View.VISIBLE);}
            if(shortApplied[0]!=shortWindow){
                shortApplied[0]=shortWindow;
                Ui.pad(heading,16,shortWindow?4:8);
                dialog.getWindow().setBackgroundDrawable(shortWindow?Ui.bg(Ui.CARD,Ui.dp(host,12)):originalBackground);
            }
            // Composition candidates can float below the editor as well as beside it.
            int bottom=Ui.dp(host,shortWindow?4:8)+gutter;
            if(heading.getPaddingBottom()!=bottom)heading.setPadding(heading.getPaddingLeft(),heading.getPaddingTop(),heading.getPaddingRight(),bottom);
            int visibility=shortWindow?View.GONE:View.VISIBLE;
            if(label.getVisibility()!=visibility)label.setVisibility(visibility);
            int height=shortWindow?Math.max(Ui.dp(host,120),available.height()):-2;
            android.view.WindowManager.LayoutParams attributes=dialog.getWindow().getAttributes();
            if(attributes.height!=height)dialog.getWindow().setLayout(attributes.width,height);
        };
        heading.getViewTreeObserver().addOnGlobalLayoutListener(layout::run);
        heading.setOnApplyWindowInsetsListener((v,insets)->{heading.post(layout);return v.onApplyWindowInsets(insets);});
        ListView list=dialog.getListView();list.setTag("catalogFilterResults");list.setEmptyView(empty);
        list.setFocusableInTouchMode(true);list.requestFocus();
        filter.setOnEditorActionListener((input,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            host.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(filter.getWindowToken(),0);
            filter.clearFocus();list.requestFocus();return true;
        });
        list.setOnItemClickListener((parent, row, position, id) -> {
            Option selected=visible.get(position);
            if(selected.url.equals("manual-month")){dialog.dismiss();chooseMonth();return;}
            if(isCategory){category=selected.url;categoryTitle=selected.title;}
            else month=selected.url.isEmpty()?"":URI.create(selected.url).getPath().replaceAll("^/|/$", "");
            updateChips();hideKeyboard();dialog.dismiss();term=search.getText().toString().trim();
            load(CatalogRoutes.query(term,category,month));
        });
    }

    private void order() {
        String[] labels = {
                str(R.string.catalog_sort_latest),
                str(R.string.catalog_sort_oldest),
                str(R.string.catalog_sort_title)};
        int checked=sort.equals("title")?2:sort.equals("oldest")?1:0;
        AlertDialog picker = Ui.dialog(host)
                .setTitle(R.string.catalog_sort_this_page)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    String next = new String[]{"latest", "oldest", "title"}[which];
                    if (sort.equals(next)) return;
                    sort = next;
                    if(data!=null)resetPosition(data.optString("url"));
                    updateChips();
                    prefs.edit().putString("catalogSort", sort).apply();
                    render();
                }).create();
        showDialog(picker,"order",null);
    }

    private void chooseMonth() {
        EditText input = new EditText(host);
        input.setInputType(android.text.InputType.TYPE_CLASS_DATETIME
                | android.text.InputType.TYPE_DATETIME_VARIATION_DATE);
        input.setSingleLine(true);
        input.setTag("catalogManualMonthInput");
        input.setHint(R.string.catalog_month_hint);
        input.setContentDescription(str(R.string.catalog_month_hint));
        input.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setText(month);
        Ui.pad(input,16,8);
        TextView error=editorError(R.string.catalog_month_invalid);
        AlertDialog dialog=editorDialog(R.string.catalog_month_title,R.string.catalog_apply,input,error);
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=input.getText().toString().trim();
            if(!value.matches("(?:19|20)\\d{2}/(?:0[1-9]|1[0-2])")){showEditorError(dialog,input,error);return;}
            hideKeyboard();month=value;term=search.getText().toString().trim();updateChips();dialog.dismiss();load(CatalogRoutes.query(term,category,month));
        }));
        input.setOnEditorActionListener((v,action,event)->{if(action!=EditorInfo.IME_ACTION_DONE)return false;dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();return true;});
        showDialog(dialog,"month",input,error);
    }

    private void render() {
        if (data == null) return;
        if (pull != null) pull.finishRefresh();
        String fingerprint=data.toString()+"|"+sort;
        if(fingerprint.equals(renderedFingerprint)){
            if(data.optBoolean("detail"))status.setText(loading?str(R.string.catalog_loading):notice.isEmpty()?str(R.string.catalog_detail):notice);
            else status.setText(loading?str(R.string.catalog_loading):notice.isEmpty()?str(R.string.catalog_page_status,data.optInt("page",1),data.optJSONArray("items")==null?0:data.optJSONArray("items").length()):notice);
            return;
        }
        String route=data.optString("url");
        if(route.equals(renderedRoute)&&!route.equals(resetPositionRoute))rememberPosition();
        if(route.equals(resetPositionRoute)){positions.remove(route);anchors.remove(route);resetPositionRoute="";}
        renderedFingerprint=fingerprint;
        cancelPositionRestore();renderedRoute=route;
        revealChrome();
        body.removeAllViews();
        boolean detail = data.optBoolean("detail");
        controls.setVisibility(detail ? View.GONE : View.VISIBLE);
        pager.setVisibility(detail ? View.GONE : View.VISIBLE);
        if (pagerChrome != null) {
            if (detail) pagerChrome.cancel();
            else pagerChrome.reset();
        }
        try {
            if (detail) renderDetail();
            else renderList();
        } catch (JSONException e) {
            error(str(R.string.catalog_load_failed));
        }
        restorePosition(route);
    }

    private void renderList() throws JSONException {
        JSONArray items = data.optJSONArray("items");
        ArrayList<JSONObject> entries = new ArrayList<>();
        if (items != null) {
            for (int n = 0; n < items.length(); n++) {
                JSONObject item = items.getJSONObject(n);
                if (CatalogRoutes.site(item.optString("url"))
                        && !item.optString("title").isEmpty()) {
                    entries.add(item);
                }
            }
        }
        if (sort.equals("title")) {
            entries.sort(Comparator.comparing(o -> o.optString("title"), String.CASE_INSENSITIVE_ORDER));
        } else if (sort.equals("oldest")) {
            entries.sort(Comparator.comparing(o -> o.optString("date")));
        }
        int page = data.optInt("page", CatalogRoutes.number(requested));
        String pageText = str(R.string.catalog_page_status, page, entries.size());
        status.setText(loading ? str(R.string.catalog_loading)
                : (notice.isEmpty() ? pageText : notice));
        if (entries.isEmpty()) {
            Ui.space(body, 20);
            body.addView(Ui.heading(host, str(R.string.catalog_empty_title), 18));
            Ui.space(body, 8);
            body.addView(Ui.text(host, str(R.string.catalog_empty_desc), 13, Ui.MUTED));
        }
        for (int n = 0; n < entries.size(); n += columns) {
            LinearLayout row = Ui.row(host);
            row.setGravity(Gravity.TOP);
            for (int col = 0; col < columns; col++) {
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
                cell.setMargins(0, 0, col < columns-1 ? Ui.dp(host, 8) : 0, 0);
                if (n + col < entries.size()) row.addView(card(entries.get(n + col)), cell);
                else row.addView(new View(host), cell);
            }
            body.addView(row);
            Ui.space(body, 8);
        }
        LinearLayout nav = Ui.row(host);
        String current = data.optString("url"), prev = data.optString("previous"),
                next = data.optString("next");
        if (prev.isEmpty() && page > 1) prev = CatalogRoutes.page(current, page - 1);
        String previousUrl = prev;
        Button previous = Ui.textButton(host, "", () -> load(previousUrl));
        previous.setTag("catalogPrevious");
        previous.setContentDescription(str(R.string.catalog_previous));
        previous.setTooltipText(str(R.string.catalog_previous));
        android.graphics.drawable.Drawable back = host.getDrawable(R.drawable.ic_previous);
        back.setBounds(0, 0, Ui.dp(host, 20), Ui.dp(host, 20));
        back.setTint(Ui.ACCENT);
        previous.setCompoundDrawables(back, null, null, null);
        previous.setBackground(Ui.insetSurface(host, Ui.CARD_ALT, 999, 3, 4));
        previous.setEnabled(CatalogRoutes.site(prev));
        Ui.actionEnabled(previous, previous.isEnabled());
        LinearLayout.LayoutParams previousLayout = new LinearLayout.LayoutParams(Ui.dp(host, 48), Ui.dp(host, 48));
        previousLayout.setMargins(0, 0, Ui.dp(host, 8), 0);
        nav.addView(previous, previousLayout);

        Button number = Ui.button(host, str(R.string.catalog_page_bar, page), this::jump);
        number.setTag("catalogPage");
        number.setTextColor(Ui.TEXT);
        number.setTextSize(12f);
        number.setSingleLine(true);
        number.setEllipsize(TextUtils.TruncateAt.END);
        number.setBackground(Ui.insetSurface(host, Ui.CARD, 999, 0, 5));
        number.setContentDescription(str(R.string.catalog_page_number, page) + ", "
                + str(R.string.catalog_page_jump));
        nav.addView(number, new LinearLayout.LayoutParams(0, Ui.dp(host, 48), 1));

        Button following = Ui.textButton(host, "", () -> load(next));
        following.setTag("catalogNext");
        following.setContentDescription(str(R.string.catalog_next));
        following.setTooltipText(str(R.string.catalog_next));
        android.graphics.drawable.Drawable forward = host.getDrawable(R.drawable.ic_next);
        forward.setBounds(0, 0, Ui.dp(host, 20), Ui.dp(host, 20));
        forward.setTint(Ui.ACCENT);
        following.setCompoundDrawables(forward, null, null, null);
        following.setBackground(Ui.insetSurface(host, Ui.CARD_ALT, 999, 3, 4));
        following.setEnabled(CatalogRoutes.site(next));
        Ui.actionEnabled(following, following.isEnabled());
        LinearLayout.LayoutParams followingLayout = new LinearLayout.LayoutParams(Ui.dp(host, 48), Ui.dp(host, 48));
        followingLayout.setMargins(Ui.dp(host, 8), 0, 0, 0);
        nav.addView(following, followingLayout);
        pager.removeAllViews();
        pager.addView(nav, new LinearLayout.LayoutParams(-1, Ui.dp(host, 48)));
        Ui.space(body, 8);
    }

    /** Magazine covers are portrait; derive a calm 4:5.4 box from the current column width. */
    private int coverHeight() {
        int widthDp = host.getResources().getConfiguration().screenWidthDp;
        int usable = Math.max(120, widthDp - 24 - 8 * (columns - 1));
        int cardWidth = Math.max(90, usable / Math.max(1, columns));
        return Ui.dp(host, Math.max(128, Math.min(320, Math.round(cardWidth * 1.32f))));
    }

    private LinearLayout card(JSONObject item) {
        String url = item.optString("url"), title = item.optString("title");
        LinearLayout card = Ui.col(host);
        card.setTag("catalogItem:" + url);
        card.setContentDescription(title);
        card.setBackground(Ui.surface(Ui.CARD, Ui.dp(host, 14)));
        Ui.clipRounded(card, 14);
        card.setFocusable(true);
        CatalogCover cover = new CatalogCover(host, title);
        images.load(item.optString("image"), cover);
        card.addView(cover, new LinearLayout.LayoutParams(-1, coverHeight()));

        LinearLayout info = Ui.col(host);
        Ui.pad(info, 10, 8, 10, 10);
        String series = Names.series(title);
        TextView name = Ui.heading(host, series, 13f);
        name.setLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(name);
        String issue = title.startsWith(series)
                ? title.substring(series.length()).replaceFirst("^[\\s–—:-]+", "").trim() : "";
        if (!issue.isEmpty()) {
            TextView issueText = Ui.text(host, issue, 11f, Ui.ACCENT);
            issueText.setTypeface(Ui.medium());
            issueText.setSingleLine(true);
            issueText.setEllipsize(TextUtils.TruncateAt.END);
            Ui.pad(issueText, 0, 2, 0, 0);
            info.addView(issueText);
        }
        String cats = categoryText(item.optJSONArray("categories"));
        if (!cats.isEmpty()) {
            TextView tags = Ui.text(host, cats, 10f, Ui.MUTED);
            tags.setSingleLine(true);
            tags.setEllipsize(TextUtils.TruncateAt.END);
            Ui.pad(tags, 0, 2, 0, 0);
            info.addView(tags);
        }
        card.addView(info);
        card.setOnClickListener(v -> {rememberSelected(v);load(url);});
        return card;
    }

    private String categoryText(JSONArray values) {
        ArrayList<String> tags = new ArrayList<>();
        if (values != null) {
            for (int n = 0; n < Math.min(3, values.length()); n++) tags.add(values.optString(n));
        }
        return String.join(" · ", tags);
    }

    private void renderDetail() throws JSONException {
        String title = data.optString("heading"), source = data.optString("url");
        status.setText(notice.isEmpty() ? str(R.string.catalog_detail) : notice);
        Button back = Ui.chip(host, str(R.string.catalog_back_results), () -> load(listUrl));
        back.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        back.setTextColor(Ui.TEXT);
        back.setTag("catalogBack");
        back.setBackground(Ui.insetSurface(host, Ui.CARD_ALT, 999, 0, 5));
        Ui.pad(back, 14, 0, 16, 0);
        body.addView(back, new LinearLayout.LayoutParams(-2, Ui.dp(host, 48)));
        Ui.space(body, 6);

        // Material 3 Elevated Hero Summary Card
        LinearLayout summary = Ui.row(host);
        summary.setTag("catalogSummary");
        summary.setGravity(Gravity.TOP);
        summary.setBackground(Ui.surface(Ui.CARD, Ui.dp(host, 18)));
        Ui.clipRounded(summary, 18);
        Ui.pad(summary, 12, 12);
        CatalogCover cover = new CatalogCover(host, title, 12);
        images.load(data.optString("image"), cover);
        summary.addView(cover, new LinearLayout.LayoutParams(Ui.dp(host, 118), Ui.dp(host, 160)));
        LinearLayout info = Ui.col(host);
        Ui.pad(info, 14, 2, 2, 2);
        TextView name = Ui.heading(host, title, 18);
        name.setTag("catalogDetailTitle");
        name.setMaxLines(4);
        name.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(name);
        Ui.space(info, 10);
        String categories = categoryText(data.optJSONArray("categories"));
        if (!categories.isEmpty()) {
            TextView tag = Ui.badge(host, categories, Ui.ACCENT);
            LinearLayout tagsRow = Ui.row(host);
            tagsRow.addView(tag);
            info.addView(tagsRow);
            Ui.space(info, 8);
        }
        String date = data.optString("date");
        if (date.length() >= 10) {
            info.addView(Ui.text(host, str(R.string.catalog_published, date.substring(0, 10)),
                    11.5f, Ui.MUTED));
        }
        summary.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(summary);
        Ui.space(body, 14);

        // Primary PDF Downloads section right after Hero for immediate reach
        TextView pdfsTitle = Ui.sectionTitle(host, str(R.string.catalog_pdfs));
        pdfsTitle.setTag("catalogPdfsTitle");
        body.addView(pdfsTitle);
        Ui.space(body, 8);
        JSONArray pdfs = data.optJSONArray("pdfs");
        int count = 0;
        if (pdfs != null) {
            for (int n = 0; n < pdfs.length(); n++) {
                JSONObject link = pdfs.getJSONObject(n);
                String url = link.optString("url");
                if (!Names.downloadUrl(url)) continue;
                String filename = Names.clickedTitle(link.optString("title"), url, title);
                boolean first = count == 0;
                Button download = Ui.button(host,
                        str(R.string.catalog_download, filename),
                        () -> {
                            Ui.haptic(view);
                            download(url, filename, source);
                        });
                download.setTag("catalogPdf:" + url);
                download.setTextColor(first ? Ui.ON_ACCENT : Ui.ACCENT_TEXT);
                download.setTextSize(13.5f);
                download.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                download.setMaxLines(2);
                download.setEllipsize(TextUtils.TruncateAt.END);
                download.setPadding(Ui.dp(host, 16), Ui.dp(host, 8), Ui.dp(host, 16), Ui.dp(host, 8));
                if (first) {
                    android.graphics.drawable.RippleDrawable ripple = new android.graphics.drawable.RippleDrawable(
                            android.content.res.ColorStateList.valueOf(0x28000000),
                            Ui.bg(Ui.ACCENT, Ui.dp(host, 16)), Ui.bg(Ui.WHITE, Ui.dp(host, 16)));
                    download.setBackground(ripple);
                } else {
                    download.setBackground(Ui.surface(Ui.ACCENT_SOFT, Ui.dp(host, 16)));
                }
                android.graphics.drawable.Drawable pdfIcon = host.getDrawable(R.drawable.ic_nav_downloads).mutate();
                pdfIcon.setBounds(0, 0, Ui.dp(host, 20), Ui.dp(host, 20));
                pdfIcon.setTint(first ? Ui.ON_ACCENT : Ui.ACCENT);
                download.setCompoundDrawables(pdfIcon, null, null, null);
                download.setCompoundDrawablePadding(Ui.dp(host, 10));
                body.addView(download, new LinearLayout.LayoutParams(-1, Ui.dp(host, 56)));
                Ui.space(body, 8);
                count++;
            }
        }
        if (count == 0) {
            body.addView(Ui.text(host, str(R.string.catalog_no_pdfs), 13, Ui.MUTED));
            Ui.space(body, 6);
            body.addView(Ui.button(host, str(R.string.action_open_web), () -> host.showBrowser(true)));
            Ui.space(body, 8);
        }

        String desc = data.optString("description");
        if (!desc.isEmpty() && !Names.title(desc).equals(Names.title(title))) {
            Ui.space(body, 6);
            LinearLayout descriptionCard = Ui.card(host);
            TextView description = Ui.text(host, desc, 13.5f, 0xffd5d2cb);
            description.setTag("catalogDescription");
            description.setMaxLines(6);
            description.setLineSpacing(Ui.dp(host, 2), 1.22f);
            description.setEllipsize(TextUtils.TruncateAt.END);
            description.setOnClickListener(v -> {
                boolean expanded = description.getMaxLines() == Integer.MAX_VALUE;
                description.setMaxLines(expanded ? 6 : Integer.MAX_VALUE);
                description.setEllipsize(expanded ? TextUtils.TruncateAt.END : null);
            });
            descriptionCard.addView(description);
            body.addView(descriptionCard);
            Ui.space(body, 12);
        }

        Button similar = Ui.button(host, str(R.string.catalog_related_search), () -> {
            term = Names.series(title);
            category = MainActivity.HOME;
            categoryTitle = "";
            month = "";
            search.setText(term);
            updateChips();
            load(CatalogRoutes.query(term, category, month));
        });
        similar.setTag("catalogRelatedSearch");
        similar.setGravity(Gravity.CENTER);
        similar.setTextColor(Ui.TEXT);
        body.addView(similar, new LinearLayout.LayoutParams(-2, Ui.dp(host, 48)));
        Ui.space(body, 14);

        // Horizontal cover carousel for related magazines
        JSONArray related = data.optJSONArray("items");
        if (related != null && related.length() > 0) {
            body.addView(Ui.sectionTitle(host, str(R.string.catalog_related)));
            Ui.space(body, 8);
            android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(host);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout strip = Ui.row(host);
            strip.setGravity(Gravity.TOP);
            int cardWidth = Ui.dp(host, 132);
            int coverHeight = Ui.dp(host, 174);
            int added = 0;
            for (int n = 0; n < Math.min(8, related.length()); n++) {
                JSONObject item = related.getJSONObject(n);
                String relUrl = item.optString("url");
                if (!CatalogRoutes.site(relUrl)) continue;
                String relTitle = item.optString("title");
                LinearLayout relCard = Ui.col(host);
                relCard.setBackground(Ui.surface(Ui.CARD, Ui.dp(host, 14)));
                Ui.clipRounded(relCard, 14);
                relCard.setClickable(true);
                relCard.setFocusable(true);
                relCard.setContentDescription(relTitle);
                CatalogCover relCover = new CatalogCover(host, relTitle);
                images.load(item.optString("image"), relCover);
                relCard.addView(relCover, new LinearLayout.LayoutParams(-1, coverHeight));
                TextView relName = Ui.heading(host, relTitle, 12f);
                relName.setLines(2);
                relName.setEllipsize(TextUtils.TruncateAt.END);
                Ui.pad(relName, 8, 7, 8, 9);
                relCard.addView(relName);
                relCard.setOnClickListener(v -> load(relUrl));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardWidth, -2);
                if (added > 0) lp.leftMargin = Ui.dp(host, 8);
                strip.addView(relCard, lp);
                added++;
            }
            if (added > 0) {
                hsv.addView(strip);
                body.addView(hsv);
                Ui.space(body, 14);
            }
        }
    }

    void download(String url, String title, String source) {
        notice = str(R.string.catalog_preparing);
        status.setText(notice);
        if (documentReady && source.equals(host.testWeb().getUrl())) {
            host.prepareNativeDownload(url, title, source);
        } else {
            pendingDownload = new Download(url, title, source);
            request(source);
        }
    }

    private void jump() {
        if (data == null) return;
        String route=pendingEditor!=null&&"page".equals(pendingEditor.getString("kind"))
                ? pendingEditor.getString("route",data.optString("url")):data.optString("url");
        EditText input = new EditText(host);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setTag("catalogJumpInput");
        input.setHint(R.string.catalog_page_hint);
        input.setContentDescription(str(R.string.catalog_page_hint));
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setText(String.valueOf(data.optInt("page", 1)));
        input.selectAll();Ui.pad(input,16,8);
        TextView error=editorError(R.string.catalog_page_invalid);
        AlertDialog dialog=editorDialog(R.string.catalog_page_jump,R.string.catalog_go,input,error);
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{String target=CatalogRoutes.page(route,Integer.parseInt(input.getText().toString()));hideKeyboard();dialog.dismiss();load(target);}
            catch(Exception invalid){showEditorError(dialog,input,error);}
        }));
        input.setOnEditorActionListener((v,action,event)->{if(action!=EditorInfo.IME_ACTION_GO)return false;dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();return true;});
        showDialog(dialog,"page",input,error);editorRoute=route;
    }

    private TextView editorError(int message) {
        TextView error=Ui.text(host,str(message),14,Ui.DANGER);error.setTag("catalogEditorError");
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);error.setVisibility(View.GONE);return error;
    }

    private AlertDialog editorDialog(int title,int action,EditText input,TextView error) {
        TextView heading=Ui.heading(host,str(title),16);Ui.pad(heading,20,12);heading.setAccessibilityHeading(true);
        input.setMinHeight(Ui.dp(host,48));input.setId(View.generateViewId());heading.setLabelFor(input.getId());
        LinearLayout form=Ui.col(host);Ui.pad(form,20,8);form.addView(input);form.addView(error);
        ScrollView content=new ScrollView(host);content.addView(form);
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){error.setVisibility(View.GONE);}
            public void afterTextChanged(Editable text){}
        });
        input.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(view,info);boolean invalid=error.getVisibility()==View.VISIBLE;
                info.setContentInvalid(invalid);if(invalid)info.setError(error.getText());
            }
        });
        AlertDialog dialog=Ui.dialog(host).setCustomTitle(heading).setView(content)
                .setPositiveButton(action,null).setNegativeButton(R.string.action_cancel,null).create();
        android.graphics.drawable.Drawable[] originalBackground={null};boolean[] compact={false};
        heading.getViewTreeObserver().addOnGlobalLayoutListener(()->{
            if(!dialog.isShowing())return;android.graphics.Rect available=new android.graphics.Rect();heading.getWindowVisibleDisplayFrame(available);
            if(originalBackground[0]==null)originalBackground[0]=dialog.getWindow().getDecorView().getBackground();
            boolean shortWindow=available.height()<Ui.dp(host,240);
            heading.setVisibility(shortWindow?View.GONE:View.VISIBLE);
            if(compact[0]!=shortWindow){
                compact[0]=shortWindow;Ui.pad(form,20,shortWindow?0:8);Ui.pad(input,16,shortWindow?0:8);
                dialog.getWindow().setBackgroundDrawable(shortWindow?Ui.bg(Ui.CARD,Ui.dp(host,12)):originalBackground[0]);
            }
        });
        return dialog;
    }

    private void showEditorError(AlertDialog dialog,EditText input,TextView error) {
        error.setVisibility(View.VISIBLE);
        android.graphics.Rect available=new android.graphics.Rect();dialog.getWindow().getDecorView().getWindowVisibleDisplayFrame(available);
        if(host.getResources().getConfiguration().fontScale>=1.4f||available.height()<Ui.dp(host,240))
            host.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
    }

    private boolean keyboardVisible(View input) {
        android.view.WindowInsets insets=input.getRootWindowInsets();
        if (android.os.Build.VERSION.SDK_INT>=30) return insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());
        android.graphics.Rect frame=new android.graphics.Rect();input.getWindowVisibleDisplayFrame(frame);
        return input.getRootView().getHeight()-frame.height()>Ui.dp(host,160);
    }

    private Bundle inputState(EditText input) {
        Bundle state=new Bundle();state.putString("text",input.getText().toString());
        state.putInt("start",input.getSelectionStart());state.putInt("end",input.getSelectionEnd());
        state.putBoolean("error",input==editorInput&&editorError!=null&&editorError.getVisibility()==View.VISIBLE);state.putBoolean("focus",input.hasFocus());
        state.putBoolean("keyboard",input.hasFocus()&&keyboardVisible(input));return state;
    }

    private void restoreInput(EditText input, Bundle state, String kind) {
        input.setText(state.getString("text",""));
        int length=input.length(),start=Math.max(0,Math.min(length,state.getInt("start",length))),end=Math.max(0,Math.min(length,state.getInt("end",length)));
        input.setSelection(Math.min(start,end),Math.max(start,end));
        if(state.getBoolean("error")&&editorError!=null)editorError.setVisibility(View.VISIBLE);
        input.post(()->{
            if(closed||!input.isShown())return;
            if(state.getBoolean("focus"))input.requestFocus();
            if(state.getBoolean("keyboard"))requestKeyboard(input);
        });
    }

    private void requestKeyboard(EditText input) {
        input.requestFocus();
        Runnable show=()->{
            if(!closed&&input.isShown()&&input.hasFocus()&&input.hasWindowFocus())
                host.getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);
        };
        if(input.hasWindowFocus())input.post(show);
        else input.getViewTreeObserver().addOnWindowFocusChangeListener(new android.view.ViewTreeObserver.OnWindowFocusChangeListener(){
            @Override public void onWindowFocusChanged(boolean focused){
                if(!focused)return;
                if(input.getViewTreeObserver().isAlive())input.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
                input.post(show);
            }
        });
    }

    private void showDialog(AlertDialog dialog,String kind,EditText input) {
        showDialog(dialog,kind,input,null);
    }

    private Runnable editorBack(AlertDialog dialog,EditText input) {
        if(input==null)return ()->{};
        Runnable hide=()->host.getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(input.getWindowToken(),0);
        if(android.os.Build.VERSION.SDK_INT>=33){
            android.window.OnBackInvokedDispatcher dispatcher=dialog.getOnBackInvokedDispatcher();
            android.window.OnBackInvokedCallback callback=()->{
                if(keyboardVisible(input))hide.run();else dialog.cancel();
            };
            // Keep the dialog's Back owner stable across keyboard/handwriting transitions.
            // Some IMEs change their surface without another window-insets dispatch.
            dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY,callback);
            return ()->dispatcher.unregisterOnBackInvokedCallback(callback);
        }
        boolean[] keyHandled={false};
        dialog.setOnKeyListener((ignored,key,event)->{
            if(key!=android.view.KeyEvent.KEYCODE_BACK)return false;
            if(event.getAction()==android.view.KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                keyHandled[0]=keyboardVisible(input);if(keyHandled[0])hide.run();
            }
            boolean handled=keyHandled[0];
            if(event.getAction()==android.view.KeyEvent.ACTION_UP)keyHandled[0]=false;
            return handled;
        });
        return ()->dialog.setOnKeyListener(null);
    }

    private void showDialog(AlertDialog dialog,String kind,EditText input,TextView error) {
        activeDialog=dialog;editorKind=kind;editorInput=input;editorError=error;editorRoute="";
        Bundle state=pendingEditor!=null&&kind.equals(pendingEditor.getString("kind"))?pendingEditor:null;
        if(state!=null)pendingEditor=null;
        Runnable[] clearBack={()->{}};
        dialog.setOnDismissListener(ignored->{clearBack[0].run();if(activeDialog==dialog){activeDialog=null;editorKind="";editorInput=null;editorError=null;editorRoute="";}});
        if(input!=null){
            boolean keyboard=state!=null?state.getBoolean("keyboard"):kind.equals("page")||kind.equals("month");
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    |(keyboard?android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE:android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN));
            if(keyboard)input.requestFocus();
        }
        dialog.show();
        clearBack[0]=editorBack(dialog,input);
        if(error!=null)dialog.getWindow().getDecorView().setAccessibilityPaneTitle(str(kind.equals("page")?R.string.catalog_page_jump:R.string.catalog_month_title));
        if(error!=null&&host.getResources().getConfiguration().fontScale>=1.4f){
            Button primary=dialog.getButton(AlertDialog.BUTTON_POSITIVE);String label=primary.getText().toString();
            primary.setText("");primary.setContentDescription(label);primary.setTooltipText(label);
            android.graphics.drawable.Drawable icon=host.getDrawable(R.drawable.ic_next);icon.setBounds(0,0,Ui.dp(host,24),Ui.dp(host,24));
            primary.setCompoundDrawables(icon,null,null,null);primary.setMinWidth(Ui.dp(host,48));primary.setMinimumWidth(Ui.dp(host,48));
        }
        if(input!=null){
            if(state!=null)restoreInput(input,state,kind);
            else if(kind.equals("page")||kind.equals("month"))requestKeyboard(input);
        }
        ListView list=dialog.getListView();
        if(state!=null&&list!=null)list.post(()->{if(dialog.isShowing())list.setSelectionFromTop(state.getInt("listPosition"),state.getInt("listTop"));});
    }

    private void restoreEditors() {
        if(closed||!view.isShown())return;
        if(pendingEditor!=null&&data!=null){
            switch(pendingEditor.getString("kind","")){
                case "page" -> jump();
                case "month" -> chooseMonth();
                case "category" -> options(str(R.string.catalog_choose_category),categories,true);
                case "months" -> options(str(R.string.catalog_choose_month),months,false);
                case "order" -> order();
                case "filters" -> filterSettings();
                default -> pendingEditor=null;
            }
        }
        if(pendingSearch!=null){
            Bundle state=pendingSearch;pendingSearch=null;
            if(activeDialog==null)restoreInput(search,state,"search");
            else{int length=search.length();search.setSelection(Math.max(0,Math.min(length,state.getInt("start",length))),Math.max(0,Math.min(length,state.getInt("end",length))));}
        }
    }

    boolean back() {
        if (data != null && data.optBoolean("detail")) {
            load(listUrl);
            return true;
        }
        return false;
    }

    void save(Bundle out) {
        rememberPosition();
        Bundle offsets=new Bundle();for(Map.Entry<String,Integer> entry:positions.entrySet())offsets.putInt(entry.getKey(),entry.getValue());
        out.putBundle("catalogPositions",offsets);out.putBundle("catalogSearchEditor",inputState(search));
        Bundle savedAnchors=new Bundle();for(Map.Entry<String,PositionAnchor> entry:anchors.entrySet())savedAnchors.putBundle(entry.getKey(),entry.getValue().bundle());out.putBundle("catalogAnchors",savedAnchors);
        if(activeDialog!=null&&activeDialog.isShowing()){
            Bundle state=editorInput==null?new Bundle():inputState(editorInput);
            state.putString("kind",editorKind);state.putString("route",editorRoute);
            ListView list=activeDialog.getListView();if(list!=null){state.putInt("listPosition",list.getFirstVisiblePosition());View first=list.getChildAt(0);state.putInt("listTop",first==null?0:first.getTop());}
            out.putBundle("catalogEditor",state);
        }
        if (data != null) out.putString("catalogData", data.toString());
        out.putString("catalogUrl", requested);
        out.putString("catalogList", listUrl);
        out.putString("catalogCategory", category);
        out.putString("catalogCategoryTitle", categoryTitle);
        out.putString("catalogMonth", month);
        out.putString("catalogTerm", term);
        out.putString("catalogSort", sort);
    }

    JSONObject snapshot() {
        return data;
    }

    AlertDialog dialog() {
        return activeDialog != null && activeDialog.isShowing() ? activeDialog : null;
    }

    void close() {
        if (activeDialog != null) activeDialog.dismiss();
        closed = true;
        cancelPositionRestore();
        requests.cancel();
        generation++;
        handler.removeCallbacksAndMessages(null);
        images.close();
    }
}
