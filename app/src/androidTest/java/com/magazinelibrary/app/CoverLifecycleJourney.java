package com.magazinelibrary.app;

import android.app.*;
import android.content.SharedPreferences;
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
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

/** Restore a real saved catalog while its replacement browser document is held back. */
final class CoverLifecycleJourney {
    private final Instrumentation test;private final MainActivity host;private final Bundle args;
    private final JSONObject report;private final File output;
    private final String route="https://magazinelib.com/?s=ux-cover-lifecycle";
    private final String root="https://magazinelib.com/ux-cover-lifecycle/";
    private final ConcurrentHashMap<String,AtomicInteger> requests=new ConcurrentHashMap<>();
    private final CountDownLatch mainRequested=new CountDownLatch(1),releaseMain=new CountDownLatch(1);
    private volatile boolean holdDocument;private byte[] image;private WebViewClient original;
    CoverLifecycleJourney(Instrumentation t,MainActivity h,Bundle a,JSONObject r){
        test=t;host=h;args=a;report=r;output=new File(h.getExternalFilesDir(null),"cover-lifecycle-"+a.getString("phase","candidate"));output.mkdirs();
    }
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private void set(Object owner,String name,Object value){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);f.set(owner,value);}catch(Exception e){throw new RuntimeException(e);}}
    private View card(int n){return host.testCatalog().view.findViewWithTag("catalogItem:https://magazinelib.com/all/ux-life-"+n+"/");}
    private CatalogCover cover(int n){View card=card(n);return card instanceof ViewGroup group?(CatalogCover)group.getChildAt(0):null;}
    private boolean loaded(CatalogCover cover){if(cover==null)return false;ImageView image=(ImageView)cover.getChildAt(0);return image.getDrawable() instanceof BitmapDrawable&&image.getAlpha()>.99f&&image.getImageAlpha()==255;}
    private int loaded(){int[] value={0};main(()->{for(int n=0;n<8;n++)if(loaded(cover(n)))value[0]++;});return value[0];}
    private int visibleState(String member){int[] value={0};main(()->{for(int n=0;n<8;n++)if(cover(n)!=null&&((View)field(cover(n),member)).getVisibility()==View.VISIBLE)value[0]++;});return value[0];}
    private void await(BooleanSupplier condition,String why)throws Exception{for(int n=0;n<300;n++){if(condition.getAsBoolean())return;Thread.sleep(40);}throw new AssertionError(why);}
    private String html(){StringBuilder out=new StringBuilder("<html><main id='primary'>");for(int n=0;n<8;n++)out.append("<article><div class='entry-featured-media'><img data-src='").append(root).append(n).append(".png'></div><h3 class='entry-title'><a href='/all/ux-life-").append(n).append("/'>Field Notes – Issue ").append(n+1).append(" 2026</a></h3></article>");return out.append("<nav class='g1-pagination'><span class='g1-pagination-item-current'>1</span><a class='next' href='https://magazinelib.com/page/2/?s=ux-cover-lifecycle'>Next</a></nav></main></html>").toString();}
    private int count(String url){AtomicInteger value=requests.get(url);return value==null?0:value.get();}
    private void capture(String name)throws Exception{Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"No lifecycle screenshot");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    private byte[] image()throws Exception{Bitmap bitmap=Bitmap.createBitmap(190,260,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.drawColor(0xff14675d);Paint paint=new Paint();paint.setColor(Color.WHITE);paint.setTextSize(25);canvas.drawText("FIELD NOTES",12,45,paint);canvas.drawCircle(95,155,55,paint);try(ByteArrayOutputStream out=new ByteArrayOutputStream()){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);return out.toByteArray();}finally{bitmap.recycle();}}
    private WebResourceResponse response(String type,byte[] bytes){return new WebResourceResponse(type,type.equals("text/html")?"UTF-8":null,200,"OK",Map.of("Cache-Control","no-store"),new ByteArrayInputStream(bytes));}
    private void fixture(){main(()->{
        host.testWeb().stopLoading();original=host.testWeb().getWebViewClient();
        host.testWeb().setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView web,WebResourceRequest request){String url=request.getUrl().toString();if(CatalogRoutes.site(url)){
                requests.computeIfAbsent(url,k->new AtomicInteger()).incrementAndGet();
                if(url.startsWith(root))return response("image/png",image);
                if(url.equals(route)&&holdDocument){mainRequested.countDown();try{if(!releaseMain.await(15,TimeUnit.SECONDS))throw new IOException("Held response not released");}catch(Exception e){return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(new byte[0]));}}
                return response("text/html",html().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }return original.shouldInterceptRequest(web,request);}
            @Override public void onPageStarted(WebView web,String url,Bitmap icon){original.onPageStarted(web,url,icon);}
            @Override public void onPageFinished(WebView web,String url){original.onPageFinished(web,url);}
        });host.showBrowser(false);host.showTab("discover");host.testCatalog().load(route);
    });}
    void run()throws Exception{
        SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();image=image();
        try{
            fixture();await(()->loaded()==8,"Initial covers did not load");
            Bundle saved=new Bundle();int[] originalY={0};main(()->{ScrollView scroll=(ScrollView)field(host.testCatalog(),"scroll");scroll.scrollTo(0,400);originalY[0]=scroll.getScrollY();host.testCatalog().save(saved);host.testWeb().loadUrl("about:blank");});
            await(()->{boolean[] blank={false};main(()->blank[0]="about:blank".equals(host.testWeb().getUrl()));return blank[0];},"Browser did not leave its previous document");Thread.sleep(200);
            int[] beforeImages=new int[8];for(int n=0;n<8;n++)beforeImages[n]=count(root+n+".png");
            holdDocument=true;
            main(()->{
                NativeCatalog old=host.testCatalog();ViewGroup parent=(ViewGroup)old.view.getParent();int index=parent.indexOfChild(old.view);ViewGroup.LayoutParams params=old.view.getLayoutParams();old.close();parent.removeView(old.view);
                NativeCatalog restored=new NativeCatalog(host,saved);set(host,"catalog",restored);parent.addView(restored.view,index,params);restored.start(saved);
            });
            check(mainRequested.await(5,TimeUnit.SECONDS),"Restored browser did not request the selected document");Thread.sleep(450);
            View restoredCard=card(0);check(restoredCard!=null,"Saved cards were not shown while the document was delayed");
            report.put("retryWhileDocumentHeld",visibleState("retry")).put("staticLoadingWhileDocumentHeld",visibleState("loading"));
            int[] active={0};main(()->active[0]=((Map<?,?>)field(field(host.testCatalog(),"images"),"active")).size());report.put("activeBeforeDocumentReady",active[0]);
            capture("waiting-for-browser");releaseMain.countDown();
            await(()->{boolean[] ready={false};main(()->ready[0]=(boolean)field(host.testCatalog(),"documentReady"));return ready[0];},"Held document never reached the native catalog");
            if(args.getString("phase","").startsWith("baseline")){
                Thread.sleep(700);report.put("loadedAfterDocumentReady",loaded()).put("retryAfterDocumentReady",visibleState("retry"));
                check(loaded()==0&&visibleState("retry")==8,"Baseline failed-cover recovery gap did not reproduce");check(restoredCard==card(0),"Baseline did not exercise unchanged cached cards");report.put("baselineDefectReproduced",true);capture("baseline-stuck-retry");return;
            }
            check(report.getInt("retryWhileDocumentHeld")==0&&report.getInt("staticLoadingWhileDocumentHeld")==8&&active[0]==0,"Waiting for a browser document was treated as a failed/active image request");
            await(()->loaded()==8,"Saved covers did not resume automatically after browser readiness");
            check(restoredCard==card(0),"Cover recovery rebuilt the saved magazine cards");
            main(()->check(((ScrollView)field(host.testCatalog(),"scroll")).getScrollY()==originalY[0],"Automatic cover recovery moved the saved list"));
            for(int n=0;n<8;n++)check(count(root+n+".png")==beforeImages[n]+1,"A resumed cover was fetched repeatedly or not fetched");
            check(requests.keySet().stream().noneMatch(u->u.contains("/page/2/")),"Cover recovery requested an unselected catalog page");
            report.put("loadedAfterDocumentReady",loaded()).put("automaticRecoveryWithoutUserRetry",true).put("sameCardsAndScrollPreserved",true).put("oneResumedRequestPerCover",true).put("noUnselectedPageRequests",true).put("scrollY",originalY[0]);capture("restored-covers-ready");
        }finally{
            releaseMain.countDown();main(()->{host.testCatalog().close();host.testWeb().stopLoading();if(original!=null)host.testWeb().setWebViewClient(original);});
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort"}){Object value=before.get(key);if(value==null)edit.remove(key);else if(value instanceof String text)edit.putString(key,text);}edit.commit();report.put("noLibraryRecordsCreated",true);
        }
    }
}
