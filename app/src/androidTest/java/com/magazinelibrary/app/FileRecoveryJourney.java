package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Real system document picker and owned HTTPS recovery; no user files or website challenges. */
final class FileRecoveryJourney {
    private final Instrumentation test;private MainActivity host;private final JSONObject report;
    private final File output;private ReaderActivity reader;
    private final ArrayList<Long> owned = new ArrayList<>();
    private final ArrayList<Uri> outputs = new ArrayList<>();
    private final Map<MainActivity,WebViewClient> clients = new HashMap<>();
    private final ArrayList<File> files = new ArrayList<>();
    FileRecoveryJourney(Instrumentation t,MainActivity h,Bundle args,JSONObject r) {
        test=t;host=h;report=r;output=new File(h.getExternalFilesDir(null),"file-recovery-"+args.getString("phase","candidate"));output.mkdirs();
    }
    MainActivity activity(){return host;}
    private void main(Runnable action){if(Looper.myLooper()==Looper.getMainLooper())action.run();else test.runOnMainSync(action);}
    private void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private void await(BooleanSupplier condition,String message)throws Exception {for(int n=0;n<240;n++){if(condition.getAsBoolean())return;Thread.sleep(60);}throw new AssertionError(message);}
    private View tag(View root,String name){if(name.equals(root.getTag()))return root;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),name);if(found!=null)return found;}return null;}
    private void click(Activity activity,String name){main(()->{View button=tag(activity.getWindow().getDecorView(),name);check(button!=null&&button.isEnabled(),"Missing action "+name);checkTarget(button);check(button.performClick(),"Cannot activate "+name);});}
    private void checkTarget(View view){
        view.requestRectangleOnScreen(new android.graphics.Rect(0,0,view.getWidth(),view.getHeight()),true);
        android.graphics.Rect bounds=new android.graphics.Rect();check(view.getGlobalVisibleRect(bounds)&&bounds.width()>=Ui.dp(host,48)&&bounds.height()>=Ui.dp(host,48),"Recovery action is clipped or smaller than 48dp: "+view.getTag());
    }
    private boolean present(Activity activity,String name){boolean[] present={false};main(()->{View view=tag(activity.getWindow().getDecorView(),name);present[0]=view!=null&&view.isShown();});return present[0];}
    private Object field(Object instance,String name){try{Field field=instance.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(instance);}catch(Exception error){throw new RuntimeException(error);}}
    private String fingerprint(Store store,long id)throws Exception {try(Cursor c=store.getReadableDatabase().query("items",null,"id=?",new String[]{""+id},null,null,null)){check(c.moveToFirst(),"Missing owned row");JSONObject row=new JSONObject();for(int n=0;n<c.getColumnCount();n++)row.put(c.getColumnName(n),c.isNull(n)?JSONObject.NULL:c.getString(n));return row.toString();}}
    private void capture(String name)throws Exception {Thread.sleep(400);Bitmap image=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(image!=null,"No screenshot");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){image.compress(Bitmap.CompressFormat.PNG,100,out);}finally{image.recycle();}}
    private void key(int key){UiAutomation ui=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);long now=SystemClock.uptimeMillis();ui.injectInputEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,key,0),true);ui.injectInputEvent(new KeyEvent(now,now+60,KeyEvent.ACTION_UP,key,0),true);}
    private AccessibilityNodeInfo find(AccessibilityNodeInfo node,String text,boolean description){if(node==null)return null;CharSequence value=description?node.getContentDescription():node.getText();if(value!=null&&text.equalsIgnoreCase(value.toString())&&(description||!node.isEditable()))return node;for(int n=0;n<node.getChildCount();n++){AccessibilityNodeInfo found=find(node.getChild(n),text,description);if(found!=null)return found;}return null;}
    private boolean systemClick(String label,boolean description){AccessibilityNodeInfo node=find(test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getRootInActiveWindow(),label,description);if(node==null)return false;while(!node.isClickable()&&node.getParent()!=null)node=node.getParent();node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());return node.isVisibleToUser()&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK);}
    private AccessibilityNodeInfo editor(AccessibilityNodeInfo node){if(node==null)return null;if(node.isEditable())return node;for(int n=0;n<node.getChildCount();n++){AccessibilityNodeInfo found=editor(node.getChild(n));if(found!=null)return found;}return null;}
    private Uri document(String title,byte[] bytes)throws Exception {ContentValues values=new ContentValues();values.put(MediaStore.MediaColumns.DISPLAY_NAME,title);values.put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf");values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/Magazine Library");Uri uri=host.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);check(uri!=null,"Cannot create owned picker fixture");outputs.add(uri);try(OutputStream out=host.getContentResolver().openOutputStream(uri)){out.write(bytes);}return uri;}
    private void chooseDocument(String name)throws Exception {
        // Search through the actual system picker; no synthetic Activity result/grant.
        boolean search=false;for(int n=0;n<80&&!search;n++){for(String label:new String[]{"Search","搜索"})if(systemClick(label,true)){search=true;break;}if(!search)Thread.sleep(60);}
        if(!search){
            check(systemClick("Show roots",true),"System picker roots unavailable");Thread.sleep(180);
            check(systemClick("Downloads",false)||systemClick("下载内容",false)||systemClick("Recent",false),"Searchable system picker root unavailable");
            for(int n=0;n<80&&!search;n++){for(String label:new String[]{"Search","搜索"})if(systemClick(label,true)){search=true;break;}if(!search)Thread.sleep(60);}
        }
        check(search,"System PDF picker search unavailable");
        AccessibilityNodeInfo[] input={null};await(()->{input[0]=editor(test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getRootInActiveWindow());return input[0]!=null;},"Picker search field unavailable");
        Bundle text=new Bundle();text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,name);check(input[0].performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text),"Cannot type picker search");key(KeyEvent.KEYCODE_ENTER);
        boolean selected=false;for(int n=0;n<160;n++){if(systemClick(name,false)){selected=true;break;}Thread.sleep(80);}if(!selected)capture("picker-file-not-found");check(selected,"Owned PDF not found in system picker: "+name);
    }
    private Store.Item book(Store store,String source,String link,String name,int page)throws Exception {
        Store.Item item=store.add(link,source,name,"","");owned.add(item.id);
        File absent=new File(host.getCacheDir(),"recovery-owned-absent-"+item.id+".pdf");check(!absent.exists(),"Fixture collision");files.add(absent);
        ContentValues values=new ContentValues();values.put("status",Store.READY);values.put("uri",Uri.fromFile(absent).toString());values.put("pages",8);values.put("page",page);values.put("series","My personal collection");store.update(item.id,values);return store.item(item.id);
    }
    private ReaderActivity open(long id)throws Exception {
        ReaderActivity opened=(ReaderActivity)test.startActivitySync(new Intent(host,ReaderActivity.class).putExtra("id",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        reader=opened;return opened;
    }
    private void closeReader()throws Exception {if(reader==null)return;ReaderActivity old=reader;main(old::finish);await(old::isDestroyed,"Reader did not close");reader=null;}
    private Store.Item terminal(Store store,long id)throws Exception {await(()->{Store.Item row=store.item(id);return row!=null&&!Store.RUNNING.equals(row.status)&&!Store.QUEUED.equals(row.status)&&!DownloadService.isAlive;},"Transfer did not settle");return store.item(id);}
    private void migration()throws Exception {
        String name="recovery-schema4-"+System.nanoTime()+".db";File path=host.getDatabasePath(name);SQLiteDatabase old=SQLiteDatabase.openOrCreateDatabase(path,null);
        old.execSQL("CREATE TABLE items (id INTEGER PRIMARY KEY AUTOINCREMENT,url TEXT,source TEXT,title TEXT,series TEXT,status TEXT,done INTEGER DEFAULT 0,total INTEGER DEFAULT -1,uri TEXT DEFAULT '',tree TEXT DEFAULT '',etag TEXT DEFAULT '',error TEXT DEFAULT '',ua TEXT DEFAULT '',verification TEXT DEFAULT '',link TEXT DEFAULT '',history_hidden INTEGER NOT NULL DEFAULT 0,page INTEGER DEFAULT 0,pages INTEGER DEFAULT 0,created INTEGER)");
        old.execSQL("INSERT INTO items (url,source,title,series,status,uri,page,pages,created,history_hidden) VALUES ('https://example.com/old.pdf','https://magazinelib.com/all/old/','A renamed title','Personal collection','ready','content://owned/old',7,19,12345,1)");old.setVersion(4);old.close();
        Store migrated=new Store(host,name);try{Store.Item item=migrated.item(1);check(item!=null&&item.title.equals("A renamed title")&&item.series.equals("Personal collection")&&item.page==7&&item.pages==19&&item.uri.equals("content://owned/old")&&item.replaces==0&&item.replacesUri.isEmpty(),"Schema4 migration changed book fields");try(Cursor c=migrated.getReadableDatabase().rawQuery("SELECT created,history_hidden FROM items",null)){check(c.moveToFirst()&&c.getLong(0)==12345&&c.getInt(1)==1,"Migration changed existing chronology/history");}check(migrated.getReadableDatabase().getVersion()==5,"Migration did not reach schema5");report.put("schema4MigrationKeepsMetadataAndProgress",true);}finally{migrated.close();host.deleteDatabase(name);}
    }
    private void fixture(MainActivity target,String source,String pdfUrl) {main(()->{
        WebViewClient original=target.testWeb().getWebViewClient();clients.put(target,original);
        target.testWeb().setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView web,WebResourceRequest request){if(source.equals(request.getUrl().toString())){String html="<html><main id='primary'><article><h1 class='entry-title'>A different page heading</h1><div class='entry-content'><a href='"+pdfUrl+"'>Selected Recovery Issue.pdf</a></div></article></main></html>";return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));}return original.shouldInterceptRequest(web,request);}
            @Override public void onPageStarted(WebView web,String url,Bitmap icon){original.onPageStarted(web,url,icon);}
            @Override public void onPageFinished(WebView web,String url){original.onPageFinished(web,url);}
        });
    });}
    private void clickDialog(AlertDialog dialog,String name){View action=tag(dialog.getWindow().getDecorView(),name);check(action!=null,"Missing confirmation action");checkTarget(action);action.performClick();}
    private void recreateConfirmation(String source,String pdfUrl)throws Exception {
        Application app=(Application)host.getApplicationContext();MainActivity prior=host;
        java.util.concurrent.atomic.AtomicReference<MainActivity> created=new java.util.concurrent.atomic.AtomicReference<>();
        Application.ActivityLifecycleCallbacks listener=new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){}public void onActivityStarted(Activity a){}public void onActivityResumed(Activity a){}public void onActivityPaused(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}public void onActivityDestroyed(Activity a){}
            public void onActivityPostCreated(Activity a,Bundle state){if(a instanceof MainActivity current&&current!=prior){host=current;fixture(current,source,pdfUrl);current.testCatalog().load(source);created.set(current);}}
        };
        main(()->{app.registerActivityLifecycleCallbacks(listener);prior.recreate();});
        try {await(()->created.get()!=null&&field(created.get(),"recoveryDialog")!=null,"Recovery confirmation did not restore");await(()->present(host,"catalogPdf:"+pdfUrl),"Selected PDF document did not restore");check(present(host,"recoveryCancel"),"Recovery context lost on recreation");report.put("selectedRecoveryConfirmationSurvivesRecreation",true);capture("confirmation-restored");}
        finally{main(()->app.unregisterActivityLifecycleCallbacks(listener));}
    }
    void run()throws Exception {
        Store store=Store.get(host);SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> originalPrefs=prefs.getAll();Map<Long,String> originals=new HashMap<>();for(Store.Item item:store.all())originals.put(item.id,fingerprint(store,item.id));
        report.put("fontScale",host.getResources().getConfiguration().fontScale);report.put("screenWidthDp",host.getResources().getConfiguration().screenWidthDp);report.put("screenHeightDp",host.getResources().getConfiguration().screenHeightDp);migration();
        try(TestTlsServer server=new TestTlsServer(test.getContext())) {
            main(()->CookieManager.getInstance().setCookie(server.url("/"),"fixtureSession=authorized; Path=/; Secure"));
            String suffix=""+System.nanoTime(), validName="UX Recovery Valid "+suffix+".pdf", invalidName="UX Recovery Invalid "+suffix+".pdf";
            document(validName,server.pdf);document(invalidName,"This is not a PDF".getBytes(StandardCharsets.UTF_8));
            Store.Item local=book(store,"","https://example.com/recovery-local-"+suffix+".pdf","My renamed magazine",7);String unchanged=fingerprint(store,local.id);
            open(local.id);await(()->present(reader,"recoverySelect"),"Missing PDF recovery not displayed");check(!present(reader,"recoverySource"),"Local-only book offered an invalid website");capture("missing-file-recovery");
            click(reader,"recoverySelect");Thread.sleep(500);key(KeyEvent.KEYCODE_BACK);await(()->reader.hasWindowFocus(),"Picker cancel did not return");check(unchanged.equals(fingerprint(store,local.id)),"Cancelling picker changed book");report.put("cancelKeepsOriginalRecord",true);
            click(reader,"recoverySelect");chooseDocument(invalidName);await(()->present(reader,"recoveryError"),"Invalid PDF did not show inline recovery");check(unchanged.equals(fingerprint(store,local.id)),"Invalid PDF replaced original metadata");capture("invalid-pdf-retains-book");report.put("invalidFileKeepsOriginalRecord",true);
            click(reader,"recoverySelect");Thread.sleep(350);
            Instrumentation.ActivityMonitor recreated=test.addMonitor(ReaderActivity.class.getName(),null,false);ReaderActivity prior=reader;main(prior::recreate);reader=(ReaderActivity)recreated.waitForActivityWithTimeout(8000);test.removeMonitor(recreated);check(reader!=null&&reader!=prior,"Reader picker parent did not recreate");
            chooseDocument(validName);await(()->(int)field(reader,"pages")==3,"Selected PDF did not open");Store.Item linked=store.item(local.id);
            check(linked.page==2&&linked.title.equals(local.title)&&linked.series.equals(local.series)&&!linked.uri.equals(local.uri),"Relink lost personal metadata or reading page");check(host.getContentResolver().getPersistedUriPermissions().stream().anyMatch(grant->grant.isReadPermission()&&grant.getUri().toString().equals(linked.uri)),"Selected PDF read grant was not persisted");report.put("systemPickerRecreationRelinksSameBook",true);report.put("relinkKeepsTitleCollectionAndProgress",true);report.put("shorterPdfClampsReadingPage",true);capture("relinked-reader");closeReader();Files.rename(host,store.item(local.id),"My newly renamed local issue");check(store.item(local.id).uri.equals(linked.uri),"Read-only relink rename changed the selected file URI");report.put("linkedReadOnlyFileAllowsBookRename",true);open(local.id);await(()->(int)field(reader,"pages")==3,"Relinked book did not reopen");check(reader.currentPage()==2,"Reopening lost reading position");closeReader();report.put("relinkedBookReopens",true);

            String source="https://magazinelib.com/all/ux-owned-recovery-"+suffix+"/", pdfUrl=server.url("/slow/recovery.pdf?case=recover-"+suffix);
            Store.Item remote=book(store,source,pdfUrl,"My custom download title",1);String original=fingerprint(store,remote.id);fixture(host,source,pdfUrl);
            open(remote.id);await(()->present(reader,"recoverySource"),"Original page recovery action unavailable");capture("missing-file-source-options");click(reader,"recoverySource");ReaderActivity old=reader;await(old::isDestroyed,"Reader did not return to discovery");reader=null;
            await(()->present(host,"catalogPdf:"+pdfUrl),"Recovery page PDF entry unavailable");check(present(host,"recoveryCancel"),"Recovery context not visible");capture("source-recovery-context");click(host,"catalogPdf:"+pdfUrl);await(()->field(host,"recoveryDialog")!=null,"Recovery consent not shown");capture("confirm-selected-link");
            AlertDialog canceled=(AlertDialog)field(host,"recoveryDialog");main(()->clickDialog(canceled,"recoveryKeepOriginal"));check(original.equals(fingerprint(store,remote.id)),"Cancelling recovery changed original book");
            click(host,"catalogPdf:"+pdfUrl);await(()->field(host,"recoveryDialog")!=null,"Recovery confirmation unavailable");recreateConfirmation(source,pdfUrl);AlertDialog accepted=(AlertDialog)field(host,"recoveryDialog");main(()->clickDialog(accepted,"recoveryConfirm"));
            await(()->store.all().stream().anyMatch(row->row.replaces==remote.id),"Recovery transfer not created");Store.Item job=store.all().stream().filter(row->row.replaces==remote.id).findFirst().orElseThrow();owned.add(job.id);
            check(original.equals(fingerprint(store,remote.id)),"Original changed before download validated");check(job.title.equals("Selected Recovery Issue"),"Recovery used page heading instead of selected link title");
            ContentValues renamed=new ContentValues();renamed.put("title","A newer personal title");renamed.put("series","My newer collection");store.update(remote.id,renamed);
            Store.Item finished=terminal(store,job.id);check(Store.READY.equals(finished.status),"Recovery download failed: "+finished.error);outputs.add(Uri.parse(finished.uri));Store.Item restored=store.item(remote.id);
            check(restored.id==remote.id&&restored.title.equals("A newer personal title")&&restored.series.equals("My newer collection")&&restored.page==1&&restored.pages==3&&restored.uri.equals(finished.uri),"Published replacement lost original identity/metadata/progress");
            main(()->host.showTab("library"));await(()->present(host,"book:"+remote.id),"Restored original missing from library");check(!present(host,"book:"+job.id),"Recovery duplicated the library book");capture("restored-library");report.put("downloadKeepsOriginalUntilPublished",true);report.put("downloadRestoresSameLibraryIdentity",true);report.put("selectedAnchorTitleUsedForRecoveryTransfer",true);report.put("oneLibraryBookAfterRecovery",true);
            String after=fingerprint(store,remote.id);Store.Item failure=store.addRecovery(remote.id,server.url("/gone?case=recovery-"+suffix),source,"Bad response.pdf","","");owned.add(failure.id);store.status(failure.id,Store.QUEUED,"");main(()->DownloadService.start(host));check(Store.FAILED.equals(terminal(store,failure.id).status),"Invalid recovery response was not rejected");check(after.equals(fingerprint(store,remote.id)),"Failed recovery changed restored book");report.put("failedDownloadKeepsOriginalBook",true);
            Store.Item conflict=store.addRecovery(remote.id,server.url("/slow/conflict.pdf?case="+suffix),source,"Conflicting Recovery "+suffix,"","");owned.add(conflict.id);store.status(conflict.id,Store.QUEUED,"");main(()->DownloadService.start(host));
            await(()->Files.part(host,conflict.id).length()>0,"Conflicting recovery did not begin");
            ContentValues changed=new ContentValues();changed.put("uri",outputs.get(0).toString());store.update(remote.id,changed);String protectedRow=fingerprint(store,remote.id);
            Store.Item rejected=terminal(store,conflict.id);check(Store.FAILED.equals(rejected.status)&&rejected.error.equals(host.getString(R.string.recovery_changed)),"A stale recovery replaced a newer file");check(protectedRow.equals(fingerprint(store,remote.id)),"A newer file selection was overwritten");
            try(Cursor cursor=host.getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,new String[]{MediaStore.MediaColumns._ID},MediaStore.MediaColumns.DISPLAY_NAME+"=?",new String[]{Names.fileName(conflict.title)},null)){check(cursor!=null&&cursor.getCount()==0,"Rejected recovery left a published orphan");}
            report.put("simultaneousFileChangeRejectsStaleRecovery",true);report.put("rejectedRecoveryDoesNotPublishOrphanFile",true);
            FileRecovery.releaseUnused(host, linked.uri);check(host.getContentResolver().getPersistedUriPermissions().stream().anyMatch(grant->grant.getUri().toString().equals(linked.uri)),"Grant for a referenced book was released");
            Files.remove(host,store.item(local.id),false);check(host.getContentResolver().getPersistedUriPermissions().stream().noneMatch(grant->grant.getUri().toString().equals(linked.uri)),"Unused replacement read grant was retained");report.put("referencedGrantKeptAndUnusedGrantReleased",true);
            report.put("newRecoveryActionTargetsAtLeast48dp",true);report.put("successfullyRestoredBooks",2);
        } catch(Exception | AssertionError failure) {capture("failure-window");throw failure;} finally {
            for(int n=0;n<4;n++){AccessibilityNodeInfo window=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getRootInActiveWindow();if(window==null||window.getPackageName()==null||!window.getPackageName().toString().contains("documentsui"))break;key(KeyEvent.KEYCODE_BACK);Thread.sleep(180);}
            closeReader();await(()->!DownloadService.isAlive,"Recovery worker still running during cleanup");
            for(long id:owned){Store.Item item=store.item(id);if(item!=null)Files.remove(host,item,false);}
            for(Uri uri:outputs)try{host.getContentResolver().delete(uri,null,null);}catch(Exception ignored){}
            for(File file:files)file.delete();
            main(()->{for(Map.Entry<MainActivity,WebViewClient> entry:clients.entrySet())if(!entry.getKey().isDestroyed()){entry.getKey().testWeb().stopLoading();entry.getKey().testWeb().setWebViewClient(entry.getValue());}host.showTab("settings");});
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort","recoveryBook"}){Object value=originalPrefs.get(key);if(value==null)edit.remove(key);else if(value instanceof String text)edit.putString(key,text);else if(value instanceof Long number)edit.putLong(key,number);}edit.commit();
            check(store.all().size()==originals.size(),"Owned recovery rows remain");for(long id:originals.keySet())check(originals.get(id).equals(fingerprint(store,id)),"Existing user record changed");report.put("existingRecordsPreserved",true);report.put("ownedRecoveryRecordsRemoved",true);
        }
    }
}
