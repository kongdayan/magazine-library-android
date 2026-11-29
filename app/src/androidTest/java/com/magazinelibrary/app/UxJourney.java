package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;

/** Owned, deterministic end-to-end UX fixtures. Never clears user books or browser cookies. */
final class UxJourney {
    private final Instrumentation test;private final MainActivity host;private final JSONObject report;
    private final String phase;private final ArrayList<Long> owned=new ArrayList<>();private final ArrayList<File> files=new ArrayList<>();
    private final SharedPreferences prefs;private final Map<String,?> originalPrefs;private final WebViewClient originalClient;
    private final ArrayList<Long> frameTimes=new ArrayList<>();private final HandlerThread metrics=new HandlerThread("ux-frames");
    private final File output;private byte[] cover;private volatile boolean collectingFrames;
    private final java.util.concurrent.ConcurrentHashMap<String,java.util.concurrent.atomic.AtomicInteger> requests=new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger mainFrames=new java.util.concurrent.atomic.AtomicInteger();
    UxJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report)throws Exception {
        this.test=test;this.host=host;this.report=report;phase=args.getString("uxPhase","baseline");
        prefs=host.getSharedPreferences("settings",0);originalPrefs=prefs.getAll();WebViewClient[] client={null};main(()->client[0]=host.testWeb().getWebViewClient());originalClient=client[0];
        output=new File(host.getExternalFilesDir(null),"ux-"+phase);output.mkdirs();
        Bitmap bitmap=Bitmap.createBitmap(330,460,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.drawColor(0xff143d37);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(0xffe9e3cf);paint.setTextSize(43);paint.setTypeface(Typeface.DEFAULT_BOLD);canvas.drawText("FIELD",26,83,paint);canvas.drawText("NOTES",26,133,paint);paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(16);canvas.drawText("SCIENCE / DESIGN / EVERYDAY",26,168,paint);paint.setColor(0xffbba979);canvas.drawCircle(210,290,92,paint);paint.setColor(0xff52796b);canvas.drawRect(18,235,190,410,paint);paint.setColor(Color.WHITE);paint.setTextSize(18);canvas.drawText("OCTOBER 2026",26,437,paint);
        try(ByteArrayOutputStream stream=new ByteArrayOutputStream()){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);cover=stream.toByteArray();}bitmap.recycle();
    }
    private void main(Runnable action){test.runOnMainSync(action);}
    private Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private View tagged(View root,String tag){if(tag.equals(root.getTag()))return root;if(root instanceof ViewGroup)for(int n=0;n<((ViewGroup)root).getChildCount();n++){View v=tagged(((ViewGroup)root).getChildAt(n),tag);if(v!=null)return v;}return null;}
    private void click(String tag){main(()->{View v=tagged(host.getWindow().getDecorView(),tag);if(v==null||!v.performClick())throw new AssertionError("Missing action: "+tag);});}
    private JSONObject await(boolean detail,int page)throws Exception {for(int n=0;n<100;n++){JSONObject[] current={null};main(()->{JSONObject data=host.testCatalog().snapshot();if(data!=null&&data.optBoolean("detail")==detail&&data.optInt("page",1)==page&&data.optString("url").contains("magazinelib.com")&&(detail?data.optString("url").contains("ux-issue-"):data.optJSONArray("items")!=null&&data.optJSONArray("items").optJSONObject(0)!=null&&data.optJSONArray("items").optJSONObject(0).optString("url").contains("ux-issue-")))current[0]=data;});if(current[0]!=null){Thread.sleep(280);return current[0];}Thread.sleep(80);}throw new AssertionError("Fixture page not ready");}
    private String js(String script)throws Exception {
        java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);String[] result={null};
        main(()->host.testWeb().evaluateJavascript(script,value->{result[0]=value;latch.countDown();}));
        if(!latch.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("JavaScript timed out");return result[0];
    }
    private void awaitRoute(String url)throws Exception {
        for(int n=0;n<160;n++){boolean[] done={false};main(()->{JSONObject data=host.testCatalog().snapshot();done[0]=data!=null&&url.equals(data.optString("url"))&&!(boolean)field(host.testCatalog(),"loading");});if(done[0])return;Thread.sleep(80);}throw new AssertionError("Response not ready: "+url);
    }
    private String html(String url){
        boolean detail=url.contains("/all/ux-issue-");int page=url.contains("/page/2/")?2:1;StringBuilder s=new StringBuilder("<html><head><meta name='viewport' content='width=device-width, initial-scale=1'><script>window.__uxPageScripts=(window.__uxPageScripts||0)+1;</script><script src='/ux-response-script.js'></script></head><body><nav id='g1-primary-nav'><a href='https://magazinelib.com/art/'>Art</a></nav><main id='primary'>");
        if(detail)s.append("<article><header><span class='entry-categories'><a href='/art/'>Art</a></span><h1 class='entry-title'>Field Notes – October 2026</h1></header><div class='entry-content'><div class='vkwpb_img_wrap'><img src='/ux-cover.png'></div><p>A personal collection of ideas, design and everyday exploration.</p><a href='https://magazinelib.com/ux-sample.pdf'>Field Notes - October 2026.pdf</a></div></article>");
        else {for(int n=0;n<16;n++)s.append("<article><div class='entry-featured-media'><img src='/ux-cover.png'></div><header><span class='entry-categories'><a href='/art/'>Art</a><a href='/uk/'>UK</a></span><h3 class='entry-title'><a href='https://magazinelib.com/all/ux-issue-").append(page*16+n).append("/'>Field Notes – Issue ").append(String.format(Locale.ROOT,"%02d",page*16+n)).append(" 2026</a></h3></header><time datetime='2026-10-25T10:00:00Z'></time></article>");s.append("<nav class='g1-pagination'><span class='g1-pagination-item-current'>").append(page).append("</span>");if(page==1)s.append("<a class='next' href='/page/2/'>Next</a>");else s.append("<a class='prev' href='https://magazinelib.com/'>Previous</a>");s.append("</nav>");}
        return s.append("</main><aside class='widget_archive'><a href='https://magazinelib.com/2026/10/'>October 2026</a></aside></body></html>").toString();
    }
    private void installFixture(){main(()->{
        host.testWeb().stopLoading();host.testWeb().setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){String url=request.getUrl().toString();if(CatalogRoutes.site(url)){
                int count=requests.computeIfAbsent(url,key->new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();if(request.isForMainFrame())mainFrames.incrementAndGet();
                if(url.contains("ux-response-script.js"))return new WebResourceResponse("text/javascript","UTF-8",new ByteArrayInputStream("window.__uxExternalScript=true;".getBytes()));
                if(url.contains("s=ux-offline")&&count==1)return new WebResourceResponse("text/html","UTF-8",500,"Server unavailable",Collections.emptyMap(),new ByteArrayInputStream("<h1>Temporarily unavailable</h1>".getBytes()));
                if(url.contains("s=ux-slow"))try{Thread.sleep(950);}catch(InterruptedException ignored){}
                if(url.contains("ux-cover.png"))return new WebResourceResponse("image/png",null,new ByteArrayInputStream(cover));try{Thread.sleep(220);}catch(InterruptedException ignored){}return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html(url).getBytes(java.nio.charset.StandardCharsets.UTF_8)));}return originalClient.shouldInterceptRequest(view,request);}
            @Override public void onPageStarted(WebView view,String url,Bitmap icon){originalClient.onPageStarted(view,url,icon);}
            @Override public void onPageCommitVisible(WebView view,String url){originalClient.onPageCommitVisible(view,url);}
            @Override public void onPageFinished(WebView view,String url){originalClient.onPageFinished(view,url);}
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return originalClient.shouldOverrideUrlLoading(view,request);}
        });host.showBrowser(false);host.testCatalog().load(MainActivity.HOME);
    });}
    private void capture(Activity activity,String name)throws Exception {Thread.sleep(180);main(()->{View root=activity.getWindow().getDecorView();Bitmap bitmap=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);root.draw(new Canvas(bitmap));try(FileOutputStream stream=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}catch(IOException e){throw new RuntimeException(e);}bitmap.recycle();});}
    private void libraryPreview(){try{Field query=MainActivity.class.getDeclaredField("libraryQuery");query.setAccessible(true);main(()->{try{query.set(host,"UX preview");}catch(Exception e){throw new RuntimeException(e);}});}catch(Exception e){throw new RuntimeException(e);}}
    private String rowHash(Store store,long id)throws Exception {try(android.database.Cursor cursor=store.getReadableDatabase().query("items",null,"id=?",new String[]{""+id},null,null,null)){if(!cursor.moveToFirst())return "missing";StringBuilder value=new StringBuilder();for(int n=0;n<cursor.getColumnCount();n++)value.append(cursor.getColumnName(n)).append("=").append(cursor.isNull(n)?"<null>":cursor.getString(n)).append("\n");byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(value.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));return android.util.Base64.encodeToString(hash,android.util.Base64.NO_WRAP);}}
    private Store.Item book(int issue)throws Exception {
        Store store=Store.get(host);Store.Item item=store.add("","","Field Notes – Issue "+issue+" 2026 · UX preview","","");owned.add(item.id);
        File file=new File(host.getCacheDir(),"ux-owned-"+item.id+".pdf");files.add(file);PdfDocument document=new PdfDocument();try{for(int n=1;n<=4;n++){PdfDocument.Page page=document.startPage(new PdfDocument.PageInfo.Builder(600,840,n).create());Canvas c=page.getCanvas();Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);c.drawColor(0xfff7f5ee);p.setColor(Ui.GREEN);p.setTextSize(45);c.drawText("FIELD NOTES",45,110,p);p.setTextSize(24);c.drawText("Issue "+issue+" / October 2026",45,155,p);p.setTextSize(18);for(int line=0;line<18;line++)c.drawText("A personal space for reading and discovery.",45,230+line*25,p);c.drawText("Page "+n,45,790,p);document.finishPage(page);}try(FileOutputStream out=new FileOutputStream(file)){document.writeTo(out);}}finally{document.close();}
        try(FileOutputStream image=new FileOutputStream(Files.cover(host,item.id))){image.write(cover);}
        ContentValues values=new ContentValues();values.put("uri",Uri.fromFile(file).toString());values.put("status",Store.READY);values.put("pages",4);values.put("done",file.length());values.put("total",file.length());values.put("page",issue==1?1:0);store.update(item.id,values);return store.item(item.id);
    }
    void run()throws Exception {
        Store store=Store.get(host);Set<Long> original=new HashSet<>();Map<Long,String> hashes=new HashMap<>();for(Store.Item item:store.all()){original.add(item.id);hashes.put(item.id,rowHash(store,item.id));}report.put("originalRecordCount",hashes.size());report.put("originalRecordDigest",android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(new TreeMap<>(hashes).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP));metrics.start();
        Window.OnFrameMetricsAvailableListener listener=(window,frame,dropped)->{if(collectingFrames)synchronized(frameTimes){frameTimes.add(frame.getMetric(FrameMetrics.TOTAL_DURATION));}};
        main(()->host.getWindow().addOnFrameMetricsAvailableListener(listener,new Handler(metrics.getLooper())));
        try{
            libraryPreview();installFixture();JSONObject first=await(false,1);Thread.sleep(900);capture(host,"discover");
            ScrollView catalogScroll=(ScrollView)field(host.testCatalog(),"scroll");main(()->catalogScroll.scrollTo(0,Ui.dp(host,350)));Thread.sleep(120);int before=catalogScroll.getScrollY();String firstUrl=first.getJSONArray("items").getJSONObject(0).getString("url");click("catalogItem:"+firstUrl);await(true,1);capture(host,"detail");main(()->host.testCatalog().load(firstUrl));awaitRoute(firstUrl);boolean[] detailSettled={false};main(()->detailSettled[0]=host.getString(R.string.catalog_detail).contentEquals(((TextView)tagged(host.testCatalog().view,"catalogStatus")).getText()));report.put("cachedDetailRefreshClearsLoading",detailSettled[0]);test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);test.waitForIdleSync();await(false,1);Thread.sleep(250);report.put("resultsScrollBeforeDetail",before);report.put("resultsScrollAfterBack",catalogScroll.getScrollY());report.put("backPreservesScroll",catalogScroll.getScrollY()==before);
            View[] firstCard={null};main(()->firstCard[0]=tagged(host.testCatalog().view,"catalogItem:"+firstUrl));for(int n=0;n<4;n++){main(()->host.testCatalog().pageFinished(host.testWeb().getUrl()));Thread.sleep(120);}boolean[] same={false};main(()->same[0]=firstCard[0]==tagged(host.testCatalog().view,"catalogItem:"+firstUrl));report.put("duplicateResponseKeepsCardIdentity",same[0]);
            int initialFrames=mainFrames.get();String documentUrl=js("location.href");String scripts=js("window.__uxPageScripts");
            click("catalogNext");awaitRoute("https://magazinelib.com/page/2/");capture(host,"page-two");report.put("nextPage",host.testCatalog().snapshot().optInt("page")==2);
            report.put("pagingUsesResponseWithoutMainFrameNavigation",mainFrames.get()==initialFrames&&documentUrl.equals(js("location.href")));
            report.put("responseScriptsNotExecuted",scripts.matches("[1-9][0-9]*")&&scripts.equals(js("window.__uxPageScripts")));
            int count=requests.get("https://magazinelib.com/page/2/").get();Thread.sleep(1100);report.put("oneRequestNoAutomaticPagination",count==1&&requests.get("https://magazinelib.com/page/2/").get()==1&&requests.keySet().stream().noneMatch(u->u.contains("/page/3/")));
            click("catalogPrevious");awaitRoute(MainActivity.HOME);
            main(()->host.testCatalog().load("https://magazinelib.com/?s=ux-slow"));Thread.sleep(50);main(()->host.testCatalog().load("https://magazinelib.com/?s=ux-latest"));awaitRoute("https://magazinelib.com/?s=ux-latest");Thread.sleep(1000);report.put("supersededResponseDoesNotReplaceLatest",host.testCatalog().snapshot().optString("url").endsWith("ux-latest"));
            View[] cached={null};main(()->cached[0]=tagged(host.testCatalog().view,"catalogItem:"+firstUrl));
            main(()->host.testCatalog().load("https://magazinelib.com/?s=ux-offline"));
            for(int n=0;n<100;n++){boolean[] done={false};main(()->done[0]=tagged(host.testCatalog().view,"catalogRetry").getVisibility()==View.VISIBLE);if(done[0])break;Thread.sleep(80);}
            boolean[] preserved={false};main(()->preserved[0]=cached[0]!=null&&cached[0]==tagged(host.testCatalog().view,"catalogItem:"+firstUrl)&&tagged(host.testCatalog().view,"catalogRetry").getVisibility()==View.VISIBLE&&host.testCatalog().view.getVisibility()==View.VISIBLE);
            report.put("serverFailureKeepsCardsAndDoesNotRequireAuthentication",preserved[0]);capture(host,"network-recovery");click("catalogRetry");awaitRoute("https://magazinelib.com/?s=ux-offline");report.put("retryRecoversResponse",true);
            click("catalogBrowser");for(int n=0;n<100;n++){if("https://magazinelib.com/?s=ux-offline".equals(new JSONTokener(js("location.href")).nextValue()))break;Thread.sleep(80);}awaitRoute("https://magazinelib.com/?s=ux-offline");report.put("websiteOpensSelectedNativeRoute","https://magazinelib.com/?s=ux-offline".equals(new JSONTokener(js("location.href")).nextValue()));test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);test.waitForIdleSync();Thread.sleep(180);main(()->{try{report.put("systemBackFromBrowserReturnsNative",host.testCatalog().view.isShown()&&!(boolean)field(host,"browserVisible"));}catch(Exception e){throw new RuntimeException(e);}});
            main(()->host.testCatalog().load(MainActivity.HOME));awaitRoute(MainActivity.HOME);
            click("catalogPage");boolean[] kept={false};main(()->{AlertDialog dialog=host.testCatalog().dialog();EditText input=(EditText)tagged(dialog.getWindow().getDecorView(),"catalogJumpInput");input.setText("0");dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();kept[0]=dialog.isShowing()&&input.createAccessibilityNodeInfo().getError()!=null;if(dialog.isShowing())dialog.dismiss();});report.put("invalidPageKeepsDialogAndShowsError",kept[0]);
            ArrayList<Store.Item> books=new ArrayList<>();for(int n=1;n<=8;n++)books.add(book(n));
            main(()->host.showTab("library"));capture(host,"library");
            for(int n=0;n<18;n++){Store.Item task=store.add("https://example.com/ux-owned-"+phase+"-"+n+".pdf",MainActivity.HOME,"Design Journal – Issue "+(n+1)+" 2026","","");owned.add(task.id);store.status(task.id,n==17?Store.RUNNING:n==16?Store.FAILED:Store.PAUSED,n==16?"Network unavailable":"");}
            main(()->host.showTab("downloads"));Thread.sleep(160);capture(host,"downloads");long running=owned.get(owned.size()-1);View[] row={null};main(()->row[0]=tagged(host.getWindow().getDecorView(),"download:"+running));int rebuilt=0;collectingFrames=true;
            for(int n=1;n<=20;n++){ContentValues values=new ContentValues();values.put("done",n*1000L);values.put("total",50000L);store.update(running,values);main(()->host.sendBroadcast(new Intent(DownloadService.EVENT).setPackage(host.getPackageName()).putExtra("id",running)));Thread.sleep(65);View[] current={null};main(()->current[0]=tagged(host.getWindow().getDecorView(),"download:"+running));if(current[0]!=row[0])rebuilt++;row[0]=current[0];}
            Thread.sleep(160);collectingFrames=false;report.put("rowRebuildsAcross20ProgressUpdates",rebuilt);report.put("progressUpdatesKeepRowIdentity",rebuilt==0);capture(host,"downloads-progress");
            main(()->host.showTab("settings"));View[] settingsRoot={host.getWindow().getDecorView().findViewWithTag("clearDownloadHistory")};Object settingsScroll=field(host,"scroll");main(()->host.sendBroadcast(new Intent(DownloadService.EVENT).setPackage(host.getPackageName()).putExtra("id",running)));Thread.sleep(150);report.put("progressDoesNotRebuildSettings",settingsScroll==field(host,"scroll"));capture(host,"settings");test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);test.waitForIdleSync();Thread.sleep(180);main(()->{try{report.put("systemBackFromSettingsReturnsDiscover","discover".equals(field(host,"currentTab"))&&host.testCatalog().view.isShown());}catch(Exception e){throw new RuntimeException(e);}});
            main(()->host.showTab("library"));ReaderActivity reader=(ReaderActivity)test.startActivitySync(new Intent(host,ReaderActivity.class).putExtra("id",books.get(0).id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));for(int n=0;n<80;n++){int[] pages={0};main(()->pages[0]=(int)field(reader,"pages"));if(pages[0]>0)break;Thread.sleep(80);}main(()->{reader.setMode(false);reader.goToPage(0);});Thread.sleep(200);boolean[] boundaries={false,false};main(()->{ViewGroup root=(ViewGroup)((ViewGroup)reader.findViewById(android.R.id.content)).getChildAt(0);ViewGroup controls=(ViewGroup)root.getChildAt(root.getChildCount()-1);boundaries[0]=!controls.getChildAt(0).isEnabled();reader.goToPage(3);});Thread.sleep(200);main(()->{ViewGroup root=(ViewGroup)((ViewGroup)reader.findViewById(android.R.id.content)).getChildAt(0);ViewGroup controls=(ViewGroup)root.getChildAt(root.getChildCount()-1);boundaries[1]=!controls.getChildAt(controls.getChildCount()-1).isEnabled();});report.put("readerBoundaryActionsDisabled",boundaries[0]&&boundaries[1]);capture(reader,"reader-single");main(()->reader.setMode(true));Thread.sleep(400);main(()->reader.goToPage(2));capture(reader,"reader-continuous");report.put("readerContinuousPageNavigation",store.item(books.get(0).id).page==2);main(reader::finish);for(int n=0;n<60&&!reader.isDestroyed();n++)Thread.sleep(50);
            report.put("frameMetricScope","visible running-row progress only; screenshots excluded");if(phase.contains("candidate"))for(String key:new String[]{"backPreservesScroll","cachedDetailRefreshClearsLoading","duplicateResponseKeepsCardIdentity","progressUpdatesKeepRowIdentity","progressDoesNotRebuildSettings","invalidPageKeepsDialogAndShowsError","readerBoundaryActionsDisabled","readerContinuousPageNavigation","pagingUsesResponseWithoutMainFrameNavigation","responseScriptsNotExecuted","oneRequestNoAutomaticPagination","supersededResponseDoesNotReplaceLatest","serverFailureKeepsCardsAndDoesNotRequireAuthentication","retryRecoversResponse","websiteOpensSelectedNativeRoute","systemBackFromBrowserReturnsNative","systemBackFromSettingsReturnsDiscover"})if(!report.optBoolean(key))throw new AssertionError("UX gate failed: "+key);report.put("phase",phase);report.put("screenshots",output.getAbsolutePath());report.put("fixtureBooks",books.size());
            synchronized(frameTimes){ArrayList<Long> sorted=new ArrayList<>(frameTimes);Collections.sort(sorted);report.put("renderedFrames",sorted.size());if(!sorted.isEmpty()){report.put("frameP50Ms",sorted.get(sorted.size()/2)/1000000.0);report.put("frameP95Ms",sorted.get(Math.min(sorted.size()-1,(int)(sorted.size()*.95)))/1000000.0);}}
        }finally{
            main(()->{host.getWindow().removeOnFrameMetricsAvailableListener(listener);host.testCatalog().close();host.testWeb().stopLoading();host.testWeb().setWebViewClient(originalClient);});metrics.quitSafely();
            for(long id:owned){store.remove(id);host.getSharedPreferences("settings",0).edit().remove("readerViewport."+id).apply();Files.cover(host,id).delete();Files.part(host,id).delete();}for(File file:files)file.delete();
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort","readerMode"}){Object value=originalPrefs.get(key);if(value==null)edit.remove(key);else if(value instanceof String)edit.putString(key,(String)value);}edit.commit();
            for(long id:original)if(!hashes.get(id).equals(rowHash(store,id)))throw new AssertionError("User record changed");report.put("userRecordsPreserved",true);report.put("ownedRecordsRemoved",owned.stream().noneMatch(id->store.item(id)!=null));
        }
    }
}
