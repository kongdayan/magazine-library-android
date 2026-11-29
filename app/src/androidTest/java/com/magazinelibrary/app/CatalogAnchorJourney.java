package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Real window/font transitions around one user-selected fixture response. */
final class CatalogAnchorJourney {
    private final Instrumentation test;private MainActivity host;private final JSONObject report;private final Bundle args;private final File output;
    private final String route="https://magazinelib.com/?s=ux-anchor";
    private final Map<MainActivity,WebViewClient> clients=new WeakHashMap<>();
    CatalogAnchorJourney(Instrumentation t,MainActivity h,Bundle a,JSONObject r){test=t;host=h;args=a;report=r;output=new File(h.getExternalFilesDir(null),"catalog-anchor-"+a.getString("phase","candidate"));output.mkdirs();}
    MainActivity activity(){return host;}
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private Object field(Object object,String name){try{Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);}catch(Exception error){throw new RuntimeException(error);}}
    private ScrollView scroll(){return (ScrollView)field(host.testCatalog(),"scroll");}
    private LinearLayout body(){return (LinearLayout)field(host.testCatalog(),"body");}
    private View card(int index){return body().findViewWithTag("catalogItem:https://magazinelib.com/all/ux-anchor-"+index+"/");}
    private void await(BooleanSupplier condition,String why)throws Exception {for(int n=0;n<250;n++){if(condition.getAsBoolean())return;Thread.sleep(40);}throw new AssertionError(why);}
    private String shell(String command)throws Exception {try(ParcelFileDescriptor fd=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] bytes=new byte[4096];int count;while((count=in.read(bytes))!=-1)out.write(bytes,0,count);return out.toString("UTF-8").trim();}}
    private String html(String url){if(url.contains("/all/"))return "<html><main id='primary'><article><h1 class='entry-title'>Field Notes – Issue 19 2026</h1><div class='entry-content'><p>A personal reading collection.</p><a href='https://example.com/ux-anchor.pdf'>Field Notes - Issue 19 2026.pdf</a></div></article></main></html>";StringBuilder html=new StringBuilder("<html><main id='primary'>");for(int n=0;n<48;n++)html.append("<article><h3 class='entry-title'><a href='/all/ux-anchor-").append(n).append("/'>Field Notes – Issue ").append(n+1).append(" 2026</a></h3></article>");return html.append("<nav class='g1-pagination'><span class='g1-pagination-item-current'>").append(CatalogRoutes.number(url)).append("</span><a class='next' href='").append(CatalogRoutes.page(url,CatalogRoutes.number(url)+1)).append("'>Next</a></nav></main></html>").toString();}
    private void install(MainActivity current){WebView web=current.testWeb();WebViewClient original=web.getWebViewClient();clients.put(current,original);web.setWebViewClient(new WebViewClient(){
        @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){String url=request.getUrl().toString();if(CatalogRoutes.site(url))return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html(url).getBytes(java.nio.charset.StandardCharsets.UTF_8)));return original.shouldInterceptRequest(view,request);}
        @Override public void onPageStarted(WebView view,String url,Bitmap icon){original.onPageStarted(view,url,icon);}
        @Override public void onPageFinished(WebView view,String url){original.onPageFinished(view,url);}
        @Override public void onPageCommitVisible(WebView view,String url){original.onPageCommitVisible(view,url);}
    });}
    private void settle()throws Exception {String last="";long since=0;for(int n=0;n<300;n++){String[] now={""};main(()->{if(host.isDestroyed()||host.testCatalog().snapshot()==null||!(route.equals(host.testCatalog().snapshot().optString("url")))||card(18)==null||card(18).getHeight()==0)return;now[0]=host.getResources().getConfiguration().screenWidthDp+":"+host.getResources().getConfiguration().fontScale+":"+scroll().getWidth()+":"+scroll().getHeight()+":"+card(18).getHeight()+":"+scroll().getScrollY()+":"+field(host.testCatalog(),"columns");});if(!now[0].isEmpty()&&now[0].equals(last)){if(SystemClock.uptimeMillis()-since>350)return;}else{last=now[0];since=SystemClock.uptimeMillis();}Thread.sleep(40);}throw new AssertionError("Catalog geometry did not settle");}
    private Rect rect(View view){Rect rect=new Rect(0,0,view.getWidth(),view.getHeight());body().offsetDescendantRectToMyCoords(view,rect);return rect;}
    private JSONObject observe(int index)throws Exception {JSONObject result=new JSONObject();main(()->{try{View view=card(index);Rect rect=rect(view),visible=new Rect();result.put("columns",field(host.testCatalog(),"columns")).put("widthDp",host.getResources().getConfiguration().screenWidthDp).put("fontScale",host.getResources().getConfiguration().fontScale).put("scrollY",scroll().getScrollY()).put("cardTop",rect.top).put("cardHeight",rect.height()).put("anchorPointPx",rect.top+rect.height()*.25-scroll().getScrollY()).put("visible",view.getGlobalVisibleRect(visible)&&visible.height()>=Ui.dp(host,24));}catch(JSONException error){throw new RuntimeException(error);}});return result;}
    private void seed(int index)throws Exception {main(()->{Rect rect=rect(card(index));scroll().scrollTo(0,Math.round(rect.top+rect.height()*.25f));});Thread.sleep(150);}
    private void capture(String name)throws Exception {Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"No anchor screenshot");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    private void geometry(int width,int height,String scale)throws Exception {shell("wm size "+width+"x"+height);shell("settings put system font_scale "+scale);await(()->{boolean[] ready={false};main(()->ready[0]=!host.isDestroyed()&&Math.abs(host.getResources().getConfiguration().fontScale-Float.parseFloat(scale))<.01f&&Math.abs(host.getWindow().getDecorView().getWidth()-width)<5);return ready[0];},"Window/font configuration not applied");settle();}
    private void preserved(String name)throws Exception {JSONObject current=observe(18);report.put(name,current);check(current.getBoolean("visible")&&Math.abs(current.getDouble("anchorPointPx"))<=Ui.dp(host,3),"Logical magazine anchor lost: "+name+" "+current);capture(name);}
    void run()throws Exception {
        SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();String size=shell("wm size"),scale=shell("settings get system font_scale");
        Application app=(Application)host.getApplicationContext();Application.ActivityLifecycleCallbacks listener=new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){}public void onActivityStarted(Activity a){}public void onActivityResumed(Activity a){}public void onActivityPaused(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}public void onActivityDestroyed(Activity a){}
            public void onActivityPostCreated(Activity a,Bundle b){if(a instanceof MainActivity current&&current!=host){host=current;install(current);current.testWeb().stopLoading();current.testCatalog().load(route);}}
        };
        main(()->{app.registerActivityLifecycleCallbacks(listener);host.testWeb().stopLoading();install(host);host.showBrowser(false);host.showTab("discover");host.testCatalog().load(route);});
        try {
            geometry(1080,2400,"1.0");seed(18);report.put("before",observe(18));capture("before-two-columns");
            geometry(2100,1260,"1.0");JSONObject after=observe(18);report.put("afterFourColumns",after);
            if(args.getString("phase","").startsWith("baseline")){check(!after.getBoolean("visible")||Math.abs(after.getDouble("anchorPointPx"))>Ui.dp(host,20),"Baseline cross-column gap was not reproduced");report.put("baselineDefectReproduced",true);capture("after-four-columns-lost");return;}
            preserved("twoToFourColumns");geometry(1080,2400,"1.0");preserved("fourToTwoRoundTrip");
            geometry(840,1680,"2.0");preserved("narrowLargeTextOneColumn");geometry(1080,2400,"1.0");preserved("fontAndWidthRoundTrip");
            geometry(1080,2400,"2.0");preserved("fontOnlyReflow");geometry(1080,2400,"1.0");preserved("fontOnlyRoundTrip");
            main(()->card(18).performClick());await(()->{boolean[] ready={false};main(()->ready[0]=host.testCatalog().snapshot()!=null&&host.testCatalog().snapshot().optBoolean("detail"));return ready[0];},"Selected magazine detail unavailable");
            main(()->host.testCatalog().back());settle();JSONObject back=observe(18);report.put("detailBack",back);check(back.getBoolean("visible"),"Opening detail/back lost the selected issue");capture("back-to-selected-issue");report.put("selectedIssueVisibleAfterDetailBack",true);
        } catch(Exception|AssertionError failure){report.put("failureStack",android.util.Log.getStackTraceString(failure));main(()->{try{report.put("failureRoute",host.testCatalog().snapshot()==null?"none":host.testCatalog().snapshot().optString("url"));report.put("failureItems",host.testCatalog().snapshot()==null?0:host.testCatalog().snapshot().optJSONArray("items").length());}catch(Exception nested){}});capture("failure-window");throw failure;}
        finally {
            java.util.regex.Matcher override=java.util.regex.Pattern.compile("Override size: (\\d+x\\d+)").matcher(size);shell("wm size "+(override.find()?override.group(1):"reset"));shell(scale.equals("null")?"settings delete system font_scale":"settings put system font_scale "+scale);Thread.sleep(700);
            main(()->{app.unregisterActivityLifecycleCallbacks(listener);for(Map.Entry<MainActivity,WebViewClient> entry:clients.entrySet())if(!entry.getKey().isDestroyed()){entry.getKey().testCatalog().close();entry.getKey().testWeb().stopLoading();entry.getKey().testWeb().setWebViewClient(entry.getValue());}});
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort"}){Object value=before.get(key);if(value==null)edit.remove(key);else if(value instanceof String text)edit.putString(key,text);}edit.commit();check(size.equals(shell("wm size"))&&scale.equals(shell("settings get system font_scale")),"Anchor test did not restore window/font settings");report.put("windowAndFontSettingsRestored",true);report.put("noLibraryRecordsCreated",true);
        }
    }
}
