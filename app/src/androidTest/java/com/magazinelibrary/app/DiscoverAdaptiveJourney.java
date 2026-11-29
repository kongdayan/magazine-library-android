package com.magazinelibrary.app;

import android.app.AlertDialog;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Selected-route fixtures and real IME windows; no library or cookie changes. */
final class DiscoverAdaptiveJourney {
    private final Instrumentation test;
    private final MainActivity host;
    private final JSONObject report;
    private final File output;
    private final UiAutomation automation;
    private final Map<String,AtomicInteger> requests=new ConcurrentHashMap<>();
    private WebViewClient originalClient;
    private byte[] cover;
    DiscoverAdaptiveJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){
        this.test=test;this.host=host;this.report=report;
        output=new File(host.getExternalFilesDir(null),"discover-adaptive-"+args.getString("phase","normal"));output.mkdirs();
        automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        android.accessibilityservice.AccessibilityServiceInfo info=automation.getServiceInfo();
        info.flags&=~android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(info);
    }
    private void main(Runnable action){test.runOnMainSync(action);}
    private Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private View tag(View root,String tag){if(tag.equals(root.getTag()))return root;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),tag);if(found!=null)return found;}return null;}
    private View tag(String value){return tag(host.getWindow().getDecorView(),value);}
    private void check(boolean passed,String message){if(!passed)throw new AssertionError(message);}
    private void click(View view){main(()->{Rect bounds=new Rect();check(view!=null&&view.isShown()&&view.getGlobalVisibleRect(bounds),"Control is not visible");check(view.performClick(),"Control did not click");});}
    private void click(String value){click(tag(value));}
    private void capture(String name)throws Exception{Thread.sleep(450);test.waitForIdleSync();Bitmap bitmap=automation.takeScreenshot();check(bitmap!=null,"Screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    private void await(String url)throws Exception{
        for(int n=0;n<150;n++){boolean[] ready={false};main(()->{JSONObject page=host.testCatalog().snapshot();ready[0]=page!=null&&url.equals(page.optString("url"))&&!(boolean)field(host.testCatalog(),"loading");});if(ready[0]){test.waitForIdleSync();Thread.sleep(150);return;}Thread.sleep(75);}throw new AssertionError("Selected response unavailable: "+url);
    }
    private void load(String url)throws Exception{main(()->host.testCatalog().load(url));await(url);}
    private String html(String url){
        int page=CatalogRoutes.number(url);StringBuilder html=new StringBuilder("<html><head><meta name='viewport' content='width=device-width, initial-scale=1'><title>Owned adaptive catalog</title></head><body><nav id='g1-primary-nav'><a href='/computers/'>Computers</a><a href='/art/'>Art</a></nav><main id='primary'>");
        for(int n=0;n<8;n++)html.append("<article><div class='entry-featured-media'><img src='/adaptive-cover.png'></div><h3 class='entry-title'><a href='/all/adaptive-issue-").append(n).append("/'>Studio Journal – Issue ").append(n+1).append(" 2026</a></h3><time datetime='2026-10-23T10:00:00Z'></time><span class='entry-categories'><a href='/computers/'>Computers</a></span></article>");
        html.append("<nav class='g1-pagination'><span class='g1-pagination-item-current'>").append(page).append("</span>");
        if(page>1)html.append("<a class='prev' href='").append(CatalogRoutes.page(url,page-1)).append("'>Previous</a>");
        html.append("<a class='next' href='").append(CatalogRoutes.page(url,page+1)).append("'>Next</a></nav></main><aside class='widget_archive'><a href='/2026/10/'>October 2026</a></aside></body></html>");return html.toString();
    }
    private void fixture()throws Exception{
        Bitmap bitmap=Bitmap.createBitmap(300,420,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.drawColor(0xff193f38);Paint paint=new Paint(3);paint.setColor(0xffece7d8);paint.setTextSize(38);canvas.drawText("STUDIO",24,65,paint);canvas.drawText("JOURNAL",24,112,paint);paint.setColor(0xffc7a66d);canvas.drawCircle(170,250,90,paint);paint.setColor(0xff537b69);canvas.drawRect(24,190,150,360,paint);paint.setColor(0xffece7d8);paint.setTextSize(20);canvas.drawText("OCTOBER 2026",24,398,paint);try(ByteArrayOutputStream out=new ByteArrayOutputStream()){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);cover=out.toByteArray();}bitmap.recycle();
        main(()->{WebView web=host.testWeb();originalClient=web.getWebViewClient();web.stopLoading();web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){String url=request.getUrl().toString();if(CatalogRoutes.site(url)){requests.computeIfAbsent(url,key->new AtomicInteger()).incrementAndGet();if(url.contains("adaptive-cover.png"))return new WebResourceResponse("image/png",null,new ByteArrayInputStream(cover));return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html(url).getBytes(StandardCharsets.UTF_8)));}return originalClient.shouldInterceptRequest(view,request);}
            @Override public void onPageStarted(WebView view,String url,Bitmap icon){originalClient.onPageStarted(view,url,icon);}
            @Override public void onPageFinished(WebView view,String url){originalClient.onPageFinished(view,url);}
            @Override public void onPageCommitVisible(WebView view,String url){originalClient.onPageCommitVisible(view,url);}
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return originalClient.shouldOverrideUrlLoading(view,request);}
        });host.showBrowser(false);});load(MainActivity.HOME);
    }
    private void target(View view){Rect bounds=new Rect();check(view.isShown()&&view.getGlobalVisibleRect(bounds)&&bounds.width()>=Ui.dp(host,48)&&bounds.height()>=Ui.dp(host,48),"Control target is smaller than 48dp");}
    private void readable(TextView view){check(view.getLayout()!=null,"Text is not laid out");for(int n=0;n<view.getLayout().getLineCount();n++)check(view.getLayout().getEllipsisCount(n)==0,"Essential control text is truncated");}
    private void controlLayout()throws Exception{
        main(()->{for(String name:new String[]{"catalogSubmit","catalogPrevious","catalogPage","catalogNext"}){View v=tag(name);target(v);readable((TextView)v);check(v.getContentDescription()!=null,"Control lacks an accessible name");}
            boolean compact=(boolean)field(host.testCatalog(),"compactControls");if(compact){target(tag("catalogFilters"));check(((Button)tag("catalogSubmit")).getCompoundDrawables()[0]!=null,"Compact search icon missing");}
            View results=(View)field(host.testCatalog(),"scroll");check(results.getHeight()>=Ui.dp(host,96),"Fixed controls leave no usable result viewport");
            if(host.getResources().getConfiguration().fontScale>=1.8f)check((int)field(host.testCatalog(),"columns")==1,"Large text still uses narrow cards");
        });report.put("controlsReadableAndReachable",true);capture("discover");
    }
    private boolean treeHasWeb(AccessibilityNodeInfo node){if(node==null)return false;if("android.webkit.WebView".contentEquals(node.getClassName()))return true;for(int n=0;n<node.getChildCount();n++)if(treeHasWeb(node.getChild(n)))return true;return false;}
    private boolean waitWebTree(boolean expected)throws Exception{for(int n=0;n<40;n++){if(treeHasWeb(automation.getRootInActiveWindow())==expected)return true;Thread.sleep(75);}return false;}
    private void accessibility()throws Exception{
        check(waitWebTree(false),"Background WebView leaked into native accessibility tree");report.put("nativeAccessibilityHidesBackend",true);
        click("catalogBrowser");check(waitWebTree(true),"Visible browser absent from accessibility tree");report.put("visibleBrowserRestoresAccessibility",true);
        click("returnNative");check(waitWebTree(false),"Returning to native left backend exposed");report.put("nativeReturnHidesBackendAgain",true);
    }
    private void openFilter(String name)throws Exception{
        if(tag("catalogFilters").isShown()){
            click("catalogFilters");Thread.sleep(180);AlertDialog d=host.testCatalog().dialog();click(tag(d.getWindow().getDecorView(),name));
        }else click(name);
        test.waitForIdleSync();Thread.sleep(150);
    }
    private void select(String label)throws Exception{
        AlertDialog d=host.testCatalog().dialog();ListView list=d.getListView();int position=-1;
        for(int n=0;n<list.getAdapter().getCount();n++)if(label.equals(list.getAdapter().getItem(n).toString()))position=n;
        check(position>=0,"Requested option not present");int selected=position;
        main(()->list.setSelection(selected));test.waitForIdleSync();Thread.sleep(120);
        main(()->{View row=list.getChildAt(selected-list.getFirstVisiblePosition());Rect visible=new Rect();check(row!=null&&row.getGlobalVisibleRect(visible)&&visible.height()>Ui.dp(host,24),"Matching option is hidden");list.performItemClick(row,selected,list.getAdapter().getItemId(selected));});
    }
    private boolean keyboardVisible(){
        for(android.view.accessibility.AccessibilityWindowInfo window:automation.getWindows()){
            if(window.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD){Rect bounds=new Rect();window.getBoundsInScreen(bounds);if(!bounds.isEmpty())return true;}
        }return false;
    }
    private int keyboardTop(){
        int top=Integer.MAX_VALUE;
        for(android.view.accessibility.AccessibilityWindowInfo window:automation.getWindows())
            if(window.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD){Rect bounds=new Rect();window.getBoundsInScreen(bounds);if(!bounds.isEmpty())top=Math.min(top,bounds.top);}
        return top;
    }
    private void fingerTap(View view)throws Exception{
        Rect bounds=new Rect();main(()->{check(view.getLocalVisibleRect(bounds),"Input field is not visible");int[] location=new int[2];view.getLocationOnScreen(location);bounds.offset(location[0],location[1]);});
        android.view.MotionEvent.PointerProperties pointer=new android.view.MotionEvent.PointerProperties();pointer.id=0;pointer.toolType=android.view.MotionEvent.TOOL_TYPE_FINGER;
        android.view.MotionEvent.PointerCoords point=new android.view.MotionEvent.PointerCoords();point.x=bounds.exactCenterX();point.y=bounds.exactCenterY();point.pressure=1;point.size=1;
        long down=android.os.SystemClock.uptimeMillis();
        for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
            android.view.MotionEvent event=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,1,new android.view.MotionEvent.PointerProperties[]{pointer},new android.view.MotionEvent.PointerCoords[]{point},0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
            try{check(automation.injectInputEvent(event,true),"Finger touch was not injected");}finally{event.recycle();}
            Thread.sleep(50);
        }
    }
    private void filtering()throws Exception{
        main(()->((EditText)tag("catalogSearch")).setText("Studio"));click("catalogSubmit");await(CatalogRoutes.query("Studio",MainActivity.HOME,""));
        openFilter("catalogCategory");AlertDialog dialog=host.testCatalog().dialog();EditText input=(EditText)tag(dialog.getWindow().getDecorView(),"catalogCategorySearch");
        for(int n=0;n<80&&!dialog.getWindow().getDecorView().hasWindowFocus();n++)Thread.sleep(60);
        fingerTap(input);
        main(()->{check(input.hasFocus(),"Finger tap did not focus the filter editor");input.setText("__no_category_91");input.post(()->host.getSystemService(InputMethodManager.class).showSoftInput(input,0));});
        for(int n=0;n<100&&!keyboardVisible();n++)Thread.sleep(60);
        capture("category-input");
        JSONArray windows=new JSONArray();for(android.view.accessibility.AccessibilityWindowInfo window:automation.getWindows()){Rect bounds=new Rect();window.getBoundsInScreen(bounds);windows.put(new JSONObject().put("type",window.getType()).put("bounds",bounds.toShortString()));}report.put("inputWindows",windows);
        check(keyboardVisible(),"Real software keyboard did not appear in the filter dialog");
        report.put("filterKeyboardActuallyShown",true);
        Thread.sleep(450);check(tag(dialog.getWindow().getDecorView(),"catalogFilterEmpty").getVisibility()==View.VISIBLE,"No-match filter has no explanation");
        main(()->input.setText("Computers"));Thread.sleep(400);check(dialog.getListView().getAdapter().getCount()==1,"Category query includes unrelated pinned rows");
        Rect matching=new Rect();View option=dialog.getListView().getChildAt(0);
        if(option!=null){option.getLocalVisibleRect(matching);int[] location=new int[2];option.getLocationOnScreen(location);matching.offset(location[0],location[1]);}
        report.put("matchingOptionVisibleDp",matching.height()/host.getResources().getDisplayMetrics().density);
        report.put("keyboardTopPx",keyboardTop());report.put("matchingOptionBottomPx",matching.bottom);
        capture("category-keyboard");
        check(option!=null&&matching.height()>=Ui.dp(host,48),"Keyboard leaves less than a 48dp matching-category target");
        check(matching.bottom<=keyboardTop(),"Input-method overlay covers the matching category");
        report.put("matchingOptionVisibleWithKeyboard",true);
        main(()->input.onEditorAction(EditorInfo.IME_ACTION_DONE));for(int n=0;n<80&&keyboardVisible();n++)Thread.sleep(60);
        check(!keyboardVisible(),"Keyboard Done did not restore filter space");
        Thread.sleep(400);Rect bounds=new Rect();check(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getGlobalVisibleRect(bounds),"Close action hidden after keyboard Done");
        report.put("filterKeyboardDoneRestoresList",true);
        select("Computers");String category=CatalogRoutes.query("Studio","https://magazinelib.com/computers/","");await(category);report.put("categorySearchAndEmptyRecovery",true);
        openFilter("catalogMonth");select("October 2026");String combined=CatalogRoutes.query("Studio","https://magazinelib.com/computers/","2026/10");await(combined);report.put("combinedFiltersKeepSearch",true);
        boolean compact=(boolean)field(host.testCatalog(),"compactControls");
        if(compact){check("2".contentEquals(((Button)tag("catalogFilters")).getText()),"Filter count missing");click("catalogFilters");capture("filters-selected");click(tag(host.testCatalog().dialog().getWindow().getDecorView(),"catalogResetFilters"));await(CatalogRoutes.query("Studio",MainActivity.HOME,""));check("Studio".contentEquals(((EditText)tag("catalogSearch")).getText()),"Reset cleared search text");report.put("compactResetKeepsSearch",true);}
        String current=host.testCatalog().snapshot().optString("url");click("catalogNext");String next=CatalogRoutes.page(current,2);await(next);int count=requests.get(next).get();Thread.sleep(700);check(count==1&&requests.get(next).get()==1&&!requests.containsKey(CatalogRoutes.page(next,3)),"Pagination ran without a user action");
        click("catalogPrevious");await(current);report.put("pagingOnlyFollowsUserActions",true);controlLayout();
    }
    void run()throws Exception{
        SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();
        try{fixture();controlLayout();accessibility();filtering();report.put("fontScale",host.getResources().getConfiguration().fontScale);report.put("widthDp",host.getResources().getConfiguration().screenWidthDp);report.put("heightDp",host.getResources().getConfiguration().screenHeightDp);report.put("locale",host.getResources().getConfiguration().getLocales().toLanguageTags());report.put("screenshots",output.getAbsolutePath());}
        finally{main(()->{AlertDialog dialog=host.testCatalog().dialog();if(dialog!=null)dialog.dismiss();host.testCatalog().close();host.testWeb().stopLoading();if(originalClient!=null)host.testWeb().setWebViewClient(originalClient);host.showTab("settings");});SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort"}){Object value=before.get(key);if(value==null)edit.remove(key);else if(value instanceof String text)edit.putString(key,text);}edit.commit();report.put("ownedFixtureOnlyNoLibraryChanges",true);}
    }
}
