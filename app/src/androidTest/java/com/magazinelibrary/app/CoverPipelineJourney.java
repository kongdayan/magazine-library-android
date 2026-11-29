package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Native cover feedback driven by controlled slow/failing browser responses. */
final class CoverPipelineJourney {
    private final Instrumentation test;private final MainActivity host;private final JSONObject report;private final File output;
    private final ConcurrentHashMap<String,AtomicInteger> requests = new ConcurrentHashMap<>();
    private final String route="https://magazinelib.com/?s=ux-cover-pipeline", root="https://magazinelib.com/ux-owned-covers/";
    private WebViewClient original;private byte[] green,blue;private int maximumActive;
    CoverPipelineJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){this.test=test;this.host=host;this.report=report;output=new File(host.getExternalFilesDir(null),"cover-pipeline-"+args.getString("phase","candidate"));output.mkdirs();}
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private Object field(Object instance,String name){try{Field field=instance.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(instance);}catch(Exception error){throw new RuntimeException(error);}}
    private View tag(View view,String name){if(name.equals(view.getTag()))return view;if(view instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),name);if(found!=null)return found;}return null;}
    private CatalogCover cover(int index){View card=tag(host.testCatalog().view,"catalogItem:https://magazinelib.com/all/ux-cover-"+index+"/");return card instanceof ViewGroup group?(CatalogCover)group.getChildAt(0):null;}
    private boolean ready(CatalogCover cover){if(cover==null)return false;ImageView image=(ImageView)cover.getChildAt(0);return image.getDrawable() instanceof BitmapDrawable&&image.getAlpha()>.99f&&image.getImageAlpha()==255;}
    private int loaded(){int[] count={0};main(()->{for(int n=0;n<12;n++)if(ready(cover(n)))count[0]++;});return count[0];}
    private boolean retryVisible(CatalogCover cover){boolean[] shown={false};main(()->shown[0]=((View)field(cover,"retry")).isShown());return shown[0];}
    private void await(BooleanSupplier condition,String message)throws Exception {for(int n=0;n<400;n++){main(()->{int count=((Map<?,?>)field(field(host.testCatalog(),"images"),"active")).size();maximumActive=Math.max(maximumActive,count);check(count<=4,"Cover pipeline exceeded four active jobs");});if(condition.getAsBoolean())return;Thread.sleep(40);}throw new AssertionError(message);}
    private String js(String code)throws Exception {CountDownLatch latch=new CountDownLatch(1);String[] value={null};main(()->host.testWeb().evaluateJavascript(code,result->{value[0]=result;latch.countDown();}));check(latch.await(5,TimeUnit.SECONDS),"Browser cover probe timed out");return value[0];}
    private byte[] image(int color)throws Exception {Bitmap bitmap=Bitmap.createBitmap(190,260,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.drawColor(color);Paint paint=new Paint();paint.setColor(Color.WHITE);paint.setTextSize(24);canvas.drawText("FIELD NOTES",12,40,paint);try(ByteArrayOutputStream bytes=new ByteArrayOutputStream()){bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes);return bytes.toByteArray();}finally{bitmap.recycle();}}
    private void capture(String name)throws Exception {Thread.sleep(180);Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"Missing screenshot");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    private String html(){StringBuilder page=new StringBuilder("<html><main id='primary'>");for(int n=0;n<12;n++){String image=n==8||n==9?"shared.png":n+".png";page.append("<article><div class='entry-featured-media'><img src='").append(root).append(image).append("'></div><h3 class='entry-title'><a href='https://magazinelib.com/all/ux-cover-").append(n).append("/'>Field Notes – Issue ").append(n+1).append(" 2026</a></h3></article>");}return page.append("</main></html>").toString();}
    private int count(String url){AtomicInteger count=requests.get(url);return count==null?0:count.get();}
    private void fixture() {main(()->{
        original=host.testWeb().getWebViewClient();host.testWeb().stopLoading();
        host.testWeb().setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView web,WebResourceRequest request){String url=request.getUrl().toString();if(url.equals(MainActivity.HOME)||url.equals(route)||url.startsWith(root)){
                int count=requests.computeIfAbsent(url,key->new AtomicInteger()).incrementAndGet();
                if(url.equals(MainActivity.HOME))return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream("<html><main id='primary'><article><h3 class='entry-title'><a href='/all/ux-bootstrap/'>Cover test bootstrap</a></h3></article></main></html>".getBytes()));
                if(url.equals(route))return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                try{Thread.sleep(url.contains("stale")?1800:url.endsWith("/0.png")&&count==1?900:450);}catch(InterruptedException ignored){}
                if(url.endsWith("/0.png")&&count==1)return new WebResourceResponse("image/png",null,503,"Unavailable",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
                if(url.endsWith("html.png"))return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream("<script>window.__uxCoverScript=true</script>".getBytes()));
                return new WebResourceResponse("image/png",null,200,"OK",Map.of("Cache-Control","no-store"),new ByteArrayInputStream(url.contains("blue")?blue:green));
            }return original.shouldInterceptRequest(web,request);}
            @Override public void onPageStarted(WebView web,String url,Bitmap icon){original.onPageStarted(web,url,icon);}
            @Override public void onPageFinished(WebView web,String url){original.onPageFinished(web,url);}
        });host.showBrowser(false);host.showTab("discover");host.testCatalog().load(MainActivity.HOME);
    });}
    void run()throws Exception {
        SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();
        green=image(0xff14675d);blue=image(0xff2255aa);
        try {
            fixture();await(()->{boolean[] ready={false};main(()->ready[0]=(boolean)field(host.testCatalog(),"documentReady")&&host.testCatalog().snapshot()!=null&&MainActivity.HOME.equals(host.testCatalog().snapshot().optString("url")));return ready[0];},"Cover test session bootstrap unavailable");main(()->host.testCatalog().load(route));await(()->{boolean[] present={false};main(()->present[0]=cover(0)!=null);return present[0];},"Controlled cover cards unavailable");
            CatalogCover first=cover(0);boolean[] loading={false};main(()->loading[0]=((View)field(first,"progress")).isShown()||((View)field(first,"loading")).isShown());check(loading[0],"Cover loading has no visible feedback");if(!android.animation.ValueAnimator.areAnimatorsEnabled()){main(()->check(!((View)field(first,"progress")).isShown()&&((View)field(first,"loading")).isShown(),"Reduced-motion cover still animates or hides feedback"));report.put("reducedMotionHasStaticLoadingFeedback",true);}capture("loading-covers");
            await(()->retryVisible(first),"Failed image did not offer local retry");capture("one-cover-retry");
            View initialCard=tag(host.testCatalog().view,"catalogItem:https://magazinelib.com/all/ux-cover-0/");main(()->{Button retry=(Button)field(first,"retry");retry.requestRectangleOnScreen(new Rect(0,0,retry.getWidth(),retry.getHeight()),true);Rect bounds=new Rect();check(retry.getGlobalVisibleRect(bounds)&&bounds.height()>=Ui.dp(host,48)&&bounds.width()>=Ui.dp(host,48),"Cover retry target is clipped/small");check(retry.getContentDescription().toString().contains("Field Notes"),"Retry does not identify its magazine");check(retry.performClick(),"Cover retry unavailable");});
            await(()->loaded()==12,"Retried cover or queued covers did not load");check(count(root+"0.png")==2&&count(root+"shared.png")==1,"Image retry/deduplication request count is wrong");check(initialCard==tag(host.testCatalog().view,"catalogItem:https://magazinelib.com/all/ux-cover-0/"),"Cover retry rebuilt its card");capture("covers-ready");
            report.put("loadingAndIndividualRetryVisible",true);report.put("oneCoverRetryKeepsCardsAndUsesOneRequest",true);report.put("sameUrlSharedByTwoCoversRequestedOnce",true);
            int requested=requests.values().stream().mapToInt(AtomicInteger::get).sum();main(()->host.testCatalog().configurationChanged());Thread.sleep(350);check(loaded()==12&&requested==requests.values().stream().mapToInt(AtomicInteger::get).sum(),"Cached layout refresh fetched covers again");report.put("cachedReflowKeepsCoversWithoutNetwork",true);
            CatalogImages images=(CatalogImages)field(host.testCatalog(),"images");CatalogCover reused=cover(0);
            main(()->images.load(root+"stale.png",reused));await(()->count(root+"stale.png")==1,"Old cover request did not begin");main(()->images.load(root+"blue.png",reused));await(()->{boolean[] ready={false};main(()->ready[0]=ready(reused));return ready[0];},"Rebound cover did not load");Thread.sleep(2000);
            main(()->{Bitmap bitmap=((BitmapDrawable)((ImageView)reused.getChildAt(0)).getDrawable()).getBitmap();int pixel=bitmap.getPixel(90,130);check(Color.blue(pixel)>Color.green(pixel)+30,"Stale image replaced the rebound cover");});report.put("staleImageCannotReplaceReboundCover",true);
            main(()->images.load(root+"html.png",reused));await(()->retryVisible(reused),"HTML image response did not fail locally");check("false".equals(js("window.__uxCoverScript===true")),"HTML cover response executed scripts");boolean[] browser={true};main(()->browser[0]=(boolean)field(host,"browserVisible")||(boolean)field(host.testCatalog(),"challengeActive"));check(!browser[0],"Image failure incorrectly opened authentication");report.put("htmlCoverDoesNotExecuteOrRequireAuthentication",true);
            main(()->{images.documentStarted();images.documentReady();images.documentReady();});Thread.sleep(300);
            check(retryVisible(reused)&&count(root+"html.png")==1,"Document readiness silently retried a real image failure");report.put("realImageFailureStillRequiresExplicitRetry",true);
            main(()->images.load(root+"stale-reset.png",reused));Thread.sleep(150);check(count(root+"stale-reset.png")==1,"Reset cancellation did not exercise an active request");js("window.__uxOldCoverBatch=window.__mlCoverBatch");main(images::reset);
            check("true".equals(js("Object.values(window.__uxOldCoverBatch?.jobs||{}).every(j=>j.controller.signal.aborted)")),"Reset did not cancel old browser image requests");
            main(()->images.load(root+"blue-after-reset.png",reused));await(()->{boolean[] ready={false};main(()->ready[0]=ready(reused));return ready[0];},"Cover pipeline did not recover after reset");report.put("resetAbortsPreviousBrowserJobsAndRecovers",true);
            main(()->images.load(root+"stale-pause.png",reused));await(()->count(root+"stale-pause.png")==1,"Paused request never became active");js("window.__uxPausedBatch=window.__mlCoverBatch");main(images::documentStarted);
            main(()->{check(((Map<?,?>)field(images,"active")).isEmpty(),"Waiting browser still consumes active image slots");check(((View)field(reused,"retry")).getVisibility()!=View.VISIBLE&&((View)field(reused,"progress")).getVisibility()!=View.VISIBLE&&((View)field(reused,"loading")).getVisibility()==View.VISIBLE,"Navigation cancellation became an image failure/animation");});
            check("true".equals(js("Object.values(window.__uxPausedBatch?.jobs||{}).every(j=>j.controller.signal.aborted)")),"Navigation did not abort its old image batch");
            main(images::documentReady);await(()->{boolean[] ready={false};main(()->ready[0]=ready(reused));return ready[0];},"In-flight cover did not resume after document readiness");check(count(root+"stale-pause.png")==2,"In-flight cover did not resume exactly once");report.put("documentPauseAbortsAndResumesWithoutFailure",true);capture("resumed-in-flight-cover");
            report.put("maximumActiveJobs",maximumActive);check(maximumActive==4,"Concurrency workload never exercised the four-job limit");report.put("cacheBytes",((android.util.LruCache<?,?>)field(images,"cache")).size());report.put("fontScale",host.getResources().getConfiguration().fontScale);report.put("animationsEnabled",android.animation.ValueAnimator.areAnimatorsEnabled());
        } catch(Exception|AssertionError error){
            report.put("loadedOnFailure",loaded());JSONArray coverStates=new JSONArray();main(()->{try{for(int index=0;index<12;index++){CatalogCover cover=cover(index);ImageView image=cover==null?null:(ImageView)cover.getChildAt(0);coverStates.put(new JSONObject().put("index",index).put("exists",cover!=null).put("tag",cover==null?"":String.valueOf(cover.getTag())).put("viewAlpha",image==null?-1:image.getAlpha()).put("imageAlpha",image==null?-1:image.getImageAlpha()).put("drawable",image==null||image.getDrawable()==null?"":image.getDrawable().getClass().getSimpleName()).put("retry",cover!=null&&((View)field(cover,"retry")).isShown()));}}catch(JSONException nested){throw new RuntimeException(nested);}});report.put("coverStates",coverStates);JSONObject counts=new JSONObject();for(Map.Entry<String,AtomicInteger> entry:requests.entrySet())counts.put(entry.getKey(),entry.getValue().get());report.put("requestCounts",counts);
            main(()->{try{CatalogImages images=(CatalogImages)field(host.testCatalog(),"images");report.put("activeOnFailure",new JSONObject((Map<?,?>)field(images,"active")));report.put("pendingOnFailure",new JSONArray(((Map<?,?>)field(images,"pending")).keySet()));}catch(JSONException nested){throw new RuntimeException(nested);}});
            report.put("browserJobsOnFailure",new JSONArray((String)new JSONTokener(js("JSON.stringify(Object.entries(window.__mlCoverBatch?.jobs||{}).map(([url,job])=>({url,state:job.state})))")).nextValue()));capture("failure-window");throw error;}
        finally {
            main(()->{host.testCatalog().close();host.testWeb().stopLoading();if(original!=null)host.testWeb().setWebViewClient(original);});
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort"}){Object value=before.get(key);if(value==null)edit.remove(key);else if(value instanceof String text)edit.putString(key,text);}edit.commit();report.put("noLibraryRecordsCreated",true);
        }
    }
}
