package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Native detail primary actions, real clicks and stale task identity, with owned fixture outputs. */
final class DownloadDetailsJourney {
    private final Instrumentation test;private final MainActivity host;private final JSONObject report;private final File output;
    private final ArrayList<Long> owned=new ArrayList<>();private final Store store;private final UiAutomation automation;
    private ReaderActivity reader;private WebViewClient originalClient;
    DownloadDetailsJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){this.test=test;this.host=host;this.report=report;store=Store.get(host);automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);output=new File(host.getExternalFilesDir(null),"download-details-"+args.getString("phase","normal"));output.mkdirs();}
    private void main(Runnable r){test.runOnMainSync(r);}private void check(boolean pass,String message){if(!pass)throw new AssertionError(message);}
    private Object field(Object o,String name){try{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}
    private String rows()throws Exception{MessageDigest digest=MessageDigest.getInstance("SHA-256");try(Cursor c=store.getReadableDatabase().query("items",null,null,null,null,null,"id")){while(c.moveToNext())for(int n=0;n<c.getColumnCount();n++)digest.update((c.getColumnName(n)+":"+(c.isNull(n)?"<null>":c.getString(n))+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));}return android.util.Base64.encodeToString(digest.digest(),2);}
    private AccessibilityNodeInfo node(String text)throws Exception{
        for(int n=0;n<60;n++){AccessibilityNodeInfo root=automation.getRootInActiveWindow();if(root!=null)for(AccessibilityNodeInfo v:root.findAccessibilityNodeInfosByText(text))if(v.getText()!=null&&text.equalsIgnoreCase(v.getText().toString())&&host.getPackageName().contentEquals(v.getPackageName()))return v;Thread.sleep(70);}throw new AssertionError("Native detail target absent: "+text);
    }
    private void touch(String text)throws Exception{
        AccessibilityNodeInfo v=node(text);while(!v.isClickable()&&v.getParent()!=null)v=v.getParent();
        AccessibilityNodeInfo parent=v;while(parent!=null){if(parent.isScrollable())parent.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());parent=parent.getParent();}
        v.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());Thread.sleep(180);v=node(text);while(!v.isClickable()&&v.getParent()!=null)v=v.getParent();Rect bounds=new Rect();v.getBoundsInScreen(bounds);check(v.isVisibleToUser()&&bounds.height()>=Ui.dp(host,48)&&bounds.width()>=Ui.dp(host,48),"Detail action under 48dp or hidden: "+text);
        Bitmap image=automation.takeScreenshot();try{check(bounds.left>=0&&bounds.top>=0&&bounds.right<=image.getWidth()&&bounds.bottom<=image.getHeight(),"Detail action outside screen");}finally{image.recycle();}
        long down=SystemClock.uptimeMillis();for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,bounds.exactCenterX(),bounds.exactCenterY(),0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);try{check(automation.injectInputEvent(event,true),"Native detail touch rejected");}finally{event.recycle();}Thread.sleep(70);}test.waitForIdleSync();
    }
    private void capture(String name)throws Exception{Thread.sleep(200);Bitmap bitmap=automation.takeScreenshot();check(bitmap!=null,"Detail screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    private Store.Item create(String url,String name,String state){Store.Item item=store.add(url,MainActivity.HOME,"UX Details – "+name,"","");owned.add(item.id);store.status(item.id,state,"");return store.item(item.id);}
    private void details(Store.Item item)throws Exception{main(()->host.showTab("downloads"));Thread.sleep(160);touch(item.title);}
    private Store.Item ready(long id)throws Exception{for(int n=0;n<160;n++){Store.Item row=store.item(id);if(row!=null&&Store.READY.equals(row.status))return row;if(row!=null&&Store.FAILED.equals(row.status))throw new AssertionError(row.error);Thread.sleep(60);}throw new AssertionError("Primary recovery did not finish");}
    private void browser(Store.Item item,int action)throws Exception{details(item);touch(host.getString(action));for(int n=0;n<100;n++){boolean[] ready={false};main(()->ready[0]=Boolean.TRUE.equals(field(host,"browserVisible"))&&((Long)field(host,"verifyingId"))==item.id);if(ready[0])return;Thread.sleep(50);}throw new AssertionError("Detail action lost the verification task");}
    void run()throws Exception{
        String before=rows();check(!DownloadService.isAlive,"An active real transfer must stay isolated");for(Store.Item item:store.all())check(!Store.RUNNING.equals(item.status)&&!Store.QUEUED.equals(item.status),"Existing active task must stay isolated");
        ClipboardManager clipboard=host.getSystemService(ClipboardManager.class);ClipData originalClipboard=clipboard.getPrimaryClip();
        TestTlsServer server=null;try{
            server=new TestTlsServer(test.getContext());TestTlsServer fixture=server;CompletableFuture<Boolean> cookie=new CompletableFuture<>();main(()->CookieManager.getInstance().setCookie(fixture.url("/"),"fixtureSession=authorized; Path=/; Secure",cookie::complete));check(cookie.get(5,TimeUnit.SECONDS),"Owned TLS fixture cookie failed");
            main(()->{originalClient=host.testWeb().getWebViewClient();host.testWeb().stopLoading();host.testWeb().setWebViewClient(new WebViewClient(){@Override public WebResourceResponse shouldInterceptRequest(WebView web,WebResourceRequest request){return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream("<html><title>Owned manual browser surface</title><body>Manual website continuation</body></html>".getBytes(java.nio.charset.StandardCharsets.UTF_8)));}});});
            Store.Item paused=create(server.url("/pdf?case=detail-paused"),"Paused sample 2026",Store.PAUSED);details(paused);capture("paused-primary");touch(host.getString(R.string.downloads_copy));ClipData copied=clipboard.getPrimaryClip();check(copied!=null&&copied.getItemCount()==1&&paused.url.contentEquals(copied.getItemAt(0).coerceToText(host)),"Copy address changed the selected task URL");node(host.getString(R.string.downloads_resume));report.put("copyAddressMatchesTaskAndKeepsDialog",true);capture("copy-reachable");touch(host.getString(R.string.downloads_resume));paused=ready(paused.id);check(server.requestsFor("/pdf?case=detail-paused")==1,"Detail resume repeated its transfer");report.put("pausedDetailResumesThroughNativePrimary",true);
            details(paused);capture("ready-primary");Instrumentation.ActivityMonitor monitor=test.addMonitor(ReaderActivity.class.getName(),null,false);touch(host.getString(R.string.downloads_read));reader=(ReaderActivity)monitor.waitForActivityWithTimeout(8000);test.removeMonitor(monitor);check(reader!=null,"Detail read did not open ReaderActivity");for(int n=0;n<100&&field(reader,"pdf")==null;n++)Thread.sleep(60);check(field(reader,"pdf")!=null&&((Store.Item)field(reader,"item")).id==paused.id,"Detail opened the wrong PDF");main(reader::finish);for(int n=0;n<80&&!reader.isDestroyed();n++)Thread.sleep(50);reader=null;report.put("readyDetailOpensSameBook",true);
            Store.Item failed=create(server.url("/pdf?case=detail-retry"),"Retry sample 2026",Store.FAILED);details(failed);touch(host.getString(R.string.downloads_retry));ready(failed.id);check(server.requestsFor("/pdf?case=detail-retry")==1,"Detail retry did not use the original task");report.put("failedDetailRetriesSameTask",true);
            Store.Item waiting=create("https://magazinelib.com/ux-details-waiting/","Waiting sample 2026",Store.WAITING);browser(waiting,R.string.downloads_open_page);check(Store.WAITING.equals(store.item(waiting.id).status),"Opening waiting page changed it into auth");report.put("waitingDetailKeepsWaitingAndOpensBrowser",true);capture("waiting-browser");
            Store.Item auth=create("https://magazinelib.com/ux-details-auth/","Manual verification 2026",Store.AUTH);browser(auth,R.string.downloads_open_verify);check(Store.AUTH.equals(store.item(auth.id).status),"Manual verification was auto-completed");report.put("authDetailOpensManualBrowser",true);
            Store.Item stale=create(server.url("/pdf?case=stale"),"Changed task 2026",Store.PAUSED);details(stale);store.status(stale.id,Store.AUTH,"");touch(host.getString(R.string.downloads_resume));node(host.getString(R.string.downloads_open_verify));check(server.requestsFor("/pdf?case=stale")==0&&Store.AUTH.equals(store.item(stale.id).status),"Stale primary started the wrong action");touch(host.getString(R.string.action_close));report.put("stalePrimaryReopensCurrentStateWithoutTransfer",true);
            Store.Item removed=create(server.url("/pdf?case=removed"),"Removed task 2026",Store.PAUSED);details(removed);store.remove(removed.id);touch(host.getString(R.string.downloads_resume));check(store.item(removed.id)==null&&server.requestsFor("/pdf?case=removed")==0,"Removed task was recreated");report.put("removedTaskActionClosesWithoutRestart",true);report.put("fontScale",host.getResources().getConfiguration().fontScale);report.put("widthDp",host.getResources().getConfiguration().screenWidthDp);report.put("heightDp",host.getResources().getConfiguration().screenHeightDp);
        }finally{
            if(reader!=null&&!reader.isDestroyed())main(reader::finish);
            for(long id:owned){Store.Item item=store.item(id);if(item!=null)Files.remove(host,item,!item.uri.isEmpty());}
            if(server!=null)server.close();main(()->{host.testWeb().stopLoading();if(originalClient!=null)host.testWeb().setWebViewClient(originalClient);host.showTab("downloads");});
            if(originalClipboard==null)clipboard.clearPrimaryClip();else clipboard.setPrimaryClip(originalClipboard);
            check(rows().equals(before),"Original library changed");report.put("originalRecordsPreserved",true);report.put("ownedTasksAndPdfsRemoved",true);
        }
    }
}
