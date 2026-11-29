package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Owned HTTPS/PDF/storage failures; no real website or user file is used. */
final class StorageRecoveryJourney {
    private final Instrumentation test;
    private MainActivity host;
    private final Bundle args;
    private final JSONObject report;
    private final File output;
    private final ArrayList<Long> owned=new ArrayList<>();
    StorageRecoveryJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){
        this.test=test;this.host=host;this.args=args;this.report=report;
        output=new File(host.getExternalFilesDir(null),"storage-recovery-"+args.getString("phase","baseline"));output.mkdirs();
    }
    MainActivity activity(){return host;}
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean pass,String why){if(!pass)throw new AssertionError(why);}
    private View tag(View root,String name){if(name.equals(root.getTag()))return root;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),name);if(found!=null)return found;}return null;}
    private View tag(String name){return tag(host.getWindow().getDecorView(),name);}
    private void clickText(String text)throws Exception{
        android.app.UiAutomation automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        for(int n=0;n<100;n++){AccessibilityNodeInfo root=automation.getRootInActiveWindow();if(root!=null)for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(text))if(node.getText()!=null&&text.equalsIgnoreCase(node.getText().toString())){
            AccessibilityNodeInfo action=node;while(!action.isClickable()&&action.getParent()!=null)action=action.getParent();
            action.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());Thread.sleep(100);action.refresh();
            if(action.isVisibleToUser()&&action.performAction(AccessibilityNodeInfo.ACTION_CLICK)){Thread.sleep(200);return;}
        }Thread.sleep(60);}throw new AssertionError("Native action missing: "+text);
    }
    private void capture(String name)throws Exception{
        Thread.sleep(650);Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"Screenshot unavailable");
        try(FileOutputStream stream=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}finally{bitmap.recycle();}
    }
    private String sha(byte[] bytes)throws Exception{StringBuilder value=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))value.append(String.format(Locale.ROOT,"%02x",b&255));return value.toString();}
    private String hash(Store store,long id)throws Exception{
        try(android.database.Cursor c=store.getReadableDatabase().query("items",null,"id=?",new String[]{""+id},null,null,null)){
            if(!c.moveToFirst())return "missing";StringBuilder value=new StringBuilder();for(int n=0;n<c.getColumnCount();n++)value.append(c.getColumnName(n)).append('=').append(c.isNull(n)?"<null>":c.getString(n)).append('\n');return sha(value.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
    private Store.Item terminal(Store store,long id)throws Exception{
        for(int n=0;n<400;n++){Store.Item current=store.item(id);if(current!=null&&!Store.QUEUED.equals(current.status)&&!Store.RUNNING.equals(current.status)){for(int wait=0;wait<100&&DownloadService.isAlive;wait++)Thread.sleep(40);return store.item(id);}Thread.sleep(60);}throw new AssertionError("Transfer did not reach a terminal state");
    }
    private void retry(Store.Item item){main(()->{try{Method method=MainActivity.class.getDeclaredMethod("retry",Store.Item.class);method.setAccessible(true);method.invoke(host,item);}catch(Exception e){throw new RuntimeException(e);}});}
    private void historyKeepsSaveTask(Store source,Store.Item saved)throws Exception{
        String name="ux-storage-history-"+System.nanoTime()+".db";Store temporary=new Store(host,name);
        Field active=MainActivity.class.getDeclaredField("store");active.setAccessible(true);
        try{
            Store.Item waiting=temporary.add("https://example.com/owned-save.pdf",MainActivity.HOME,"UX Storage – Waiting for save",saved.tree,"");
            ContentValues values=new ContentValues();values.put("status","save_failed");values.put("done",saved.done);values.put("total",saved.total);values.put("pages",saved.pages);temporary.update(waiting.id,values);
            Store.Item ready=temporary.add("https://example.com/owned-ready.pdf",MainActivity.HOME,"UX Storage – Done","","");temporary.status(ready.id,Store.READY,"");
            Store.Item failed=temporary.add("https://example.com/owned-failed.pdf",MainActivity.HOME,"UX Storage – Failed","","");temporary.status(failed.id,Store.FAILED,"");
            main(()->{try{active.set(host,temporary);host.showTab("downloads");tag("clearDownloadHistory").performClick();}catch(Exception e){throw new RuntimeException(e);}});
            check(temporary.history().size()==1&&temporary.history().get(0).id==waiting.id,"Clear history hid an unfinished save task");
            check(Files.part(host,saved.id).length()==saved.total,"Clear history lost retained PDF bytes");report.put("historyClearKeepsWaitingSaveAndLocalPdf",true);
        }finally{main(()->{try{active.set(host,source);host.showTab("downloads");}catch(Exception e){throw new RuntimeException(e);}});temporary.close();host.deleteDatabase(name);}
    }
    private void ready(Store.Item item,TestTlsServer fixture)throws Exception{
        check(Store.READY.equals(item.status),"Owned transfer failed: "+item.status+" / "+item.error);
        try(InputStream in=host.getContentResolver().openInputStream(Uri.parse(item.uri))){check(in!=null&&sha(in.readAllBytes()).equals(sha(fixture.pdf)),"Published PDF content differs");}
        check(item.pages==3&&!Files.part(host,item.id).exists(),"Published PDF page count or local cleanup is wrong");
    }
    private Store.Item start(Store store,TestTlsServer server,String route,String title,String tree)throws Exception{
        Store.Item item=store.add(server.url(route),MainActivity.HOME,title,tree,"");owned.add(item.id);
        main(()->{DownloadService.start(host);host.showTab("downloads");});return item;
    }
    private void legacySave(Store store,TestTlsServer server)throws Exception{
        Store.Item old=store.add(server.url("/pdf?case=legacy"),MainActivity.HOME,"UX Storage – Legacy save 2026","","");owned.add(old.id);
        try(FileOutputStream stream=new FileOutputStream(Files.part(host,old.id))){stream.write(server.pdf);}
        ContentValues v=new ContentValues();v.put("status",Store.FAILED);v.put("total",server.pdf.length);v.put("done",server.pdf.length);v.put("etag","\"fixture-v1\"");store.update(old.id,v);
        main(()->{host.showTab("downloads");tag("downloadMenu:"+old.id).performClick();});clickText(host.getString(R.string.downloads_retry));
        ready(terminal(store,old.id),server);check(server.requestsFor("/pdf?case=legacy")==0,"Legacy completed file was downloaded again");report.put("legacyCompleteDownloadSavedWithoutNetwork",true);
    }
    private void selectFolder(long id,boolean recreate)throws Exception{
        main(()->{host.showTab("downloads");tag("download:"+id).performClick();});clickText(host.getString(R.string.downloads_choose_save_folder));
        if(recreate){
            Instrumentation.ActivityMonitor monitor=test.addMonitor(MainActivity.class.getName(),null,false);MainActivity prior=host;main(prior::recreate);
            MainActivity renewed=(MainActivity)monitor.waitForActivityWithTimeout(8000);test.removeMonitor(monitor);check(renewed!=null&&renewed!=prior,"Picker parent did not recreate");host=renewed;Thread.sleep(400);
        }
        String[] uses={"USE THIS FOLDER","Use this folder","使用此文件夹"};boolean selected=false;
        for(String label:uses)try{clickText(label);selected=true;break;}catch(AssertionError ignored){}
        check(selected,"System folder confirmation not available");
        for(String label:new String[]{"ALLOW","Allow","允许"})try{clickText(label);break;}catch(AssertionError ignored){}
        for(int n=0;n<140;n++){Store.Item item=Store.get(host).item(id);if(item!=null&&!"save_failed".equals(item.status))return;Thread.sleep(60);}
        capture("picker-save-not-started");throw new AssertionError("Folder result did not resume the target save task");
    }
    private void folderRecovery(Store store,TestTlsServer server,Uri tree)throws Exception{
        String defaultBefore=host.getSharedPreferences("settings",0).getString("tree","");
        Store.Item first=start(store,server,"/pdf?case=folder","UX Storage – Folder recovery 2026",tree.toString());first=terminal(store,first.id);
        check("save_failed".equals(first.status),"Ungrantable folder did not retain a save task");selectFolder(first.id,false);
        first=terminal(store,first.id);ready(first,server);check(tree.equals(Uri.parse(first.tree)),"Picker saved into a different folder");
        check(server.requestsFor("/pdf?case=folder")==1,"Folder recovery fetched the PDF again");
        check(defaultBefore.equals(host.getSharedPreferences("settings",0).getString("tree","")),"Per-task folder choice changed the global destination");
        report.put("systemPickerSavesRetainedPdfToChosenFolder",true);Uri firstUri=Uri.parse(first.uri);
        Store.Item revoked=start(store,server,"/slow?case=revoked","UX Storage – Revoked folder 2026",tree.toString());
        for(int n=0;n<100&&Files.part(host,revoked.id).length()==0;n++)Thread.sleep(50);
        host.getContentResolver().releasePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(host.checkUriPermission(tree,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED)
            host.revokeUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        check(host.getContentResolver().getPersistedUriPermissions().stream().noneMatch(p->p.getUri().equals(tree)),"Owned folder permission was not actually revoked");
        if(host.checkUriPermission(tree,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED){
            MainActivity prior=host;main(prior::finishAndRemoveTask);for(int n=0;n<80&&!prior.isDestroyed();n++)Thread.sleep(50);
            host=(MainActivity)test.startActivitySync(new Intent(prior,MainActivity.class).putExtra("tab","downloads").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            for(int n=0;n<80&&!host.hasWindowFocus();n++)Thread.sleep(50);Thread.sleep(250);
        }
        check(host.checkUriPermission(tree,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_DENIED,"Transient write permission was not revoked after closing its task");
        report.put("ownedFolderWritePermissionActuallyRevoked",true);
        revoked=terminal(store,revoked.id);check("save_failed".equals(revoked.status),"Revoked folder was misclassified or lost its task");capture("revoked-folder-row");
        selectFolder(revoked.id,true);revoked=terminal(store,revoked.id);ready(revoked,server);
        check(server.requestsFor("/slow?case=revoked")==1,"Regranting the folder repeated the network transfer");
        try(InputStream in=host.getContentResolver().openInputStream(firstUri)){check(in!=null&&sha(in.readAllBytes()).equals(sha(server.pdf)),"Regranting did not restore the earlier owned PDF");}
        report.put("revokedGrantRechosenAndSaveRestored",true);report.put("pickerRecreationKeepsTargetTask",true);capture("folder-restored");
    }
    private void backgroundResume(Store store,TestTlsServer server)throws Exception{
        Store.Item item=start(store,server,"/slow?case=background","UX Storage – Background resume 2026","");long id=item.id;
        for(int n=0;n<100&&Files.part(host,id).length()==0;n++)Thread.sleep(50);
        main(()->tag("downloadMenu:"+id).performClick());clickText(host.getString(R.string.downloads_pause));item=terminal(store,id);
        long bytes=Files.part(host,id).length();check(Store.PAUSED.equals(item.status)&&bytes>0&&bytes<server.pdf.length,"Pause did not retain partial bytes");capture("paused-download");
        main(()->tag("downloadMenu:"+id).performClick());clickText(host.getString(R.string.downloads_resume));
        main(()->host.moveTaskToBack(true));item=terminal(store,id);ready(item,server);
        check(server.requestsFor("/slow?case=background")==2&&server.rangeSeen&&server.lastRange==bytes,"Background resume did not request the retained range");
        check(item.tree.isEmpty(),"Resume changed the task destination");
        main(()->{for(ActivityManager.AppTask task:host.getSystemService(ActivityManager.class).getAppTasks())task.moveToFront();host.showTab("downloads");});Thread.sleep(300);
        report.put("pauseKeepsPartialAndBackgroundResumeMatchesPdf",true);report.put("resumeOffset",bytes);capture("background-complete");
    }
    void run()throws Exception{
        Store store=Store.get(host);Map<Long,String> original=new HashMap<>();for(Store.Item item:store.all()){
            check(!Store.RUNNING.equals(item.status)&&!Store.QUEUED.equals(item.status),"An existing active task must not join this fixture queue");original.put(item.id,hash(store,item.id));
        }
        check(!DownloadService.isAlive,"A real service is already active");SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();
        TestTlsServer server=null;Uri grantedTree=null;
        try{
            server=new TestTlsServer(test.getContext());TestTlsServer fixture=server;CompletableFuture<Boolean> cookie=new CompletableFuture<>();main(()->android.webkit.CookieManager.getInstance().setCookie(fixture.url("/"),"fixtureSession=authorized; Path=/; Secure",cookie::complete));check(cookie.get(5,TimeUnit.SECONDS),"Fixture cookie was not accepted");
            String badTree="content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FMagazine-UX-ungranted-"+System.nanoTime();
            Store.Item item=store.add(server.url("/pdf"),MainActivity.HOME,"UX Storage – Reading Atlas 2026",badTree,"");owned.add(item.id);long id=item.id;
            main(()->{DownloadService.start(host);host.showTab("downloads");});item=terminal(store,id);
            check(item.uri.isEmpty()&&Files.part(host,id).length()==server.pdf.length,"Save failure lost complete local bytes or published a book");check(sha(java.nio.file.Files.readAllBytes(Files.part(host,id).toPath())).equals(sha(server.pdf)),"Local PDF differs from fixture");
            report.put("initialFailureStatus",item.status);report.put("downloadedBytesRetained",true);report.put("firstRequestCount",server.requestsFor("/pdf"));capture("save-failure-row");main(()->tag("download:"+id).performClick());capture("save-failure-details");clickText(host.getString(R.string.action_close));
            if(args.getString("phase","baseline").startsWith("baseline")){
                prefs.edit().remove("tree").commit();retry(item);Store.Item retried=terminal(store,id);
                report.put("retryStatus",retried.status);report.put("retryError",retried.error);report.put("requestsAfterRetry",server.requestsFor("/pdf"));report.put("rangeOffsetAfterRetry",server.lastRange);report.put("pdfBytes",server.pdf.length);
                check(Store.FAILED.equals(retried.status)&&retried.error.contains("416"),"Expected baseline complete-file retry defect did not reproduce");capture("retry-416");report.put("baselineDefectReproduced",true);
            }else{
                check("save_failed".equals(item.status),"Storage failure still appears as a network failure");
                Store.Item pending=item;main(()->host.prepareNativeDownload(pending.url,pending.title,"https://magazinelib.com/owned-non-current-source/"));clickText(host.getString(R.string.action_close));
                check(server.requestsFor("/pdf")==1,"Pending save unnecessarily visited its website");report.put("pendingSaveRecoveryDoesNotNeedBrowser",true);historyKeepsSaveTask(store,item);
                main(()->tag("download:"+id).performClick());clickText(host.getString(R.string.downloads_save_default));
                Store.Item saved=terminal(store,id);ready(saved,server);check(server.requestsFor("/pdf")==1,"Saving again fetched the PDF from the network");
                check(saved.tree.isEmpty(),"Explicit default save did not use MediaStore Downloads");
                report.put("defaultSaveUsesRetainedPdfWithoutNetwork",true);report.put("requestsAfterSaving",server.requestsFor("/pdf"));capture("saved-to-default");
                legacySave(store,server);
                if(args.containsKey("directory")){
                    String path=args.getString("directory");grantedTree=Uri.parse("content://com.android.externalstorage.documents/tree/"+Uri.encode("primary:Documents/"+path));
                    folderRecovery(store,server,grantedTree);backgroundResume(store,server);
                }
            }
            report.put("originalRecordCount",original.size());
        }finally{
            for(long id:owned){Store.Item item=store.item(id);if(item!=null&&!Store.READY.equals(item.status))store.status(id,Store.PAUSED,"");}
            for(int n=0;n<120&&DownloadService.isAlive;n++)Thread.sleep(50);if(server!=null)server.close();
            for(long id:owned){Store.Item item=store.item(id);if(item!=null)try{Files.remove(host,item,true);}catch(IOException failure){store.remove(id);Files.part(host,id).delete();Files.cover(host,id).delete();report.put("ownedFolderCleanupDeferredToHost",true);}}
            if(grantedTree!=null)try{host.getContentResolver().releasePersistableUriPermission(grantedTree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(SecurityException ignored){}
            main(()->android.webkit.CookieManager.getInstance().setCookie("https://localhost/","fixtureSession=; Max-Age=0; Path=/; Secure",null));
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","tree","lastUrl","catalogUrl","catalogList","catalogTerm","catalogCategory","catalogCategoryTitle","catalogMonth","catalogSort","askedNotify"}){Object value=before.get(key);if(value==null)edit.remove(key);else if(value instanceof String text)edit.putString(key,text);else if(value instanceof Boolean flag)edit.putBoolean(key,flag);}edit.commit();
            for(long id:original.keySet())check(original.get(id).equals(hash(store,id)),"Original record changed");report.put("existingRecordsPreserved",true);report.put("ownedTasksAndFilesRemoved",owned.stream().noneMatch(id->store.item(id)!=null||Files.part(host,id).exists()||Files.cover(host,id).exists()));
        }
    }
}
