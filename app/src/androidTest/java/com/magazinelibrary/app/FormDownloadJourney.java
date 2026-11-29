package com.magazinelibrary.app;

import android.app.AlertDialog;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/** Exercises retryable edits and history filtering without changing a user's books. */
final class FormDownloadJourney {
    private final Instrumentation test;
    private final MainActivity host;
    private final JSONObject report;
    private final File output;
    private final UiAutomation automation;
    private final Store store;
    private long ownedId = -1;
    private Uri published;
    private File pdf;
    private WebViewClient originalClient;
    private final String initial = "https://magazinelib.com/ux-input-tests/start/";
    private final String selected = "https://magazinelib.com/ux-input-tests/selected/";
    private final String external = "https://example.com/ux-input-tests/browser/";

    FormDownloadJourney(Instrumentation test, MainActivity host, Bundle args, JSONObject report) {
        this.test=test;this.host=host;this.report=report;store=Store.get(host);
        output=new File(host.getExternalFilesDir(null),"form-download-"+args.getString("phase","normal"));output.mkdirs();
        automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }
    private void main(Runnable action){test.runOnMainSync(action);}
    private Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private void setStore(Store value){main(()->{try{Field f=MainActivity.class.getDeclaredField("store");f.setAccessible(true);f.set(host,value);}catch(Exception e){throw new RuntimeException(e);}});}
    private View tag(View root,String value){if(value.equals(root.getTag()))return root;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),value);if(found!=null)return found;}return null;}
    private View tag(String value){return tag(host.getWindow().getDecorView(),value);}
    private void click(String value){main(()->{View v=tag(value);check(v!=null&&v.performClick(),"Missing control: "+value);});}
    private void check(boolean pass,String message){if(!pass)throw new AssertionError(message);}
    private AlertDialog dialog(){return (AlertDialog)field(host,"inputDialog");}
    private EditText input(String value){return (EditText)tag(dialog().getWindow().getDecorView(),value);}
    private boolean errorShown(String value){TextView error=(TextView)tag(dialog().getWindow().getDecorView(),value);return error!=null&&error.getVisibility()==View.VISIBLE&&error.length()>0;}
    private void clickText(int resource)throws Exception {
        String value=host.getString(resource);AccessibilityNodeInfo found=null;
        for(int n=0;n<40;n++){
            AccessibilityNodeInfo root=automation.getRootInActiveWindow();
            if(root!=null)for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(value))
                if(value.contentEquals(node.getText())&&"com.magazinelibrary.app".contentEquals(node.getPackageName())){found=node;break;}
            if(found!=null)break;Thread.sleep(75);
        }
        check(found!=null,"Dialog action unavailable: "+value);
        AccessibilityNodeInfo action=found;
        while(!action.isClickable()&&action.getParent()!=null)action=action.getParent();
        check(action.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Dialog action did not click: "+value);
        Thread.sleep(180);
    }
    private void capture(String name)throws Exception {
        // Native IME/window animations can outlive the first inset visibility change.
        Thread.sleep(650);test.waitForIdleSync();Bitmap bitmap=automation.takeScreenshot();
        check(bitmap!=null,"Screenshot unavailable");
        try(FileOutputStream stream=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}finally{bitmap.recycle();}
    }
    private void awaitCatalog(String url)throws Exception {
        for(int n=0;n<100;n++){boolean[] ready={false};main(()->{JSONObject data=host.testCatalog().snapshot();ready[0]=data!=null&&url.equals(data.optString("url"));});if(ready[0])return;Thread.sleep(75);}throw new AssertionError("Owned catalog route not ready");
    }
    private void fixture()throws Exception {
        main(()->{
            WebView web=host.testWeb();originalClient=web.getWebViewClient();web.stopLoading();
            web.setWebViewClient(new WebViewClient(){
                @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
                    String url=request.getUrl().toString();
                    if(url.equals(initial)||url.equals(selected)||url.equals(external)){
                        String html=url.equals(external)?"<html><head><title>Owned browser route</title></head><body>Browser destination</body></html>":"<html><head><title>Owned catalog</title></head><body><main id='primary'><article><h3 class='entry-title'><a href='/all/ux-input-tests-issue/'>Field Notes – October 2026</a></h3></article></main></body></html>";
                        return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
                    }return originalClient.shouldInterceptRequest(view,request);
                }
                @Override public void onPageStarted(WebView view,String url,Bitmap icon){originalClient.onPageStarted(view,url,icon);}
                @Override public void onPageFinished(WebView view,String url){originalClient.onPageFinished(view,url);}
                @Override public void onPageCommitVisible(WebView view,String url){originalClient.onPageCommitVisible(view,url);}
                @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return originalClient.shouldOverrideUrlLoading(view,request);}
            });host.testCatalog().load(initial);
        });awaitCatalog(initial);
    }
    private String rowHash(long id)throws Exception {
        try(android.database.Cursor c=store.getReadableDatabase().query("items",null,"id=?",new String[]{""+id},null,null,null)){
            if(!c.moveToFirst())return "missing";StringBuilder data=new StringBuilder();
            for(int n=0;n<c.getColumnCount();n++)data.append(c.getColumnName(n)).append('=').append(c.isNull(n)?"<null>":c.getString(n)).append('\n');
            return android.util.Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(data.toString().getBytes(StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP);
        }
    }
    private String pdfHash()throws Exception {
        MessageDigest hash=MessageDigest.getInstance("SHA-256");try(InputStream in=host.getContentResolver().openInputStream(published)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)hash.update(buf,0,n);}return android.util.Base64.encodeToString(hash.digest(),android.util.Base64.NO_WRAP);
    }
    private void createBook()throws Exception {
        Store.Item item=store.add("https://example.com/ux-owned-edit-"+System.nanoTime()+".pdf",initial,"UX Recovery – Original 2026","","");ownedId=item.id;
        pdf=new File(host.getCacheDir(),"ux-recovery-owned-"+ownedId+".pdf");PdfDocument document=new PdfDocument();
        try{for(int n=1;n<=3;n++){PdfDocument.Page page=document.startPage(new PdfDocument.PageInfo.Builder(320,460,n).create());Paint paint=new Paint();paint.setTextSize(24);page.getCanvas().drawText("UX RECOVERY / "+n,24,70,paint);document.finishPage(page);}try(FileOutputStream out=new FileOutputStream(pdf)){document.writeTo(out);}}finally{document.close();}
        published=Files.publish(host,item,pdf);Files.makeCover(host,ownedId,pdf);ContentValues values=new ContentValues();values.put("uri",published.toString());values.put("status",Store.READY);values.put("pages",3);values.put("page",1);values.put("done",pdf.length());values.put("total",pdf.length());store.update(ownedId,values);PendingSave.committed(host,ownedId,published);
    }
    private Button more(View root){if(root instanceof Button button)return button;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){Button found=more(group.getChildAt(n));if(found!=null)return found;}return null;}
    private void editBook(int action)throws Exception {main(()->{View card=tag("book:"+ownedId);check(card!=null,"Owned book missing");more(card).performClick();});clickText(action);check(dialog()!=null&&dialog().isShowing(),"Edit dialog missing");}
    private void awaitSaved(String title,String series)throws Exception {
        for(int n=0;n<100;n++){Store.Item current=store.item(ownedId);if((title==null||title.equals(current.title))&&(series==null||series.equals(current.series))&&dialog()==null)return;Thread.sleep(75);}throw new AssertionError("Edit did not commit and dismiss");
    }
    private void forms()throws Exception {
        main(()->host.showTab("settings"));click("setting:"+host.getString(R.string.settings_open_url));
        EditText url=input("openUrlInput");main(()->{url.setText("http://example.com/");dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();});
        check(dialog().isShowing()&&errorShown("openUrlError")&&url.getText().toString().equals("http://example.com/"),"Invalid URL lost its dialog or input");
        capture("invalid-url");report.put("invalidUrlKeepsInputAndDialog",true);
        main(()->{url.setText(selected);url.onEditorAction(EditorInfo.IME_ACTION_GO);});awaitCatalog(selected);
        check(!(boolean)field(host,"browserVisible"),"Magazine URL did not use native results");report.put("magazineUrlOpensNativeRoute",true);
        main(()->host.showTab("settings"));click("setting:"+host.getString(R.string.settings_open_url));
        main(()->{input("openUrlInput").setText(external);dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();});
        for(int n=0;n<80;n++){String[] current={null};main(()->current[0]=host.testWeb().getUrl());if(external.equals(current[0]))break;Thread.sleep(75);}
        String[] finalUrl={null};main(()->finalUrl[0]=host.testWeb().getUrl());check(external.equals(finalUrl[0]),"External destination was not loaded");
        check((boolean)field(host,"browserVisible"),"External URL stayed hidden behind native UI");report.put("externalUrlOpensVisibleBrowser",true);
        createBook();String originalHash=pdfHash();main(()->host.showTab("library"));
        main(()->((EditText)tag("librarySearch")).setText("UX Recovery"));Thread.sleep(350);
        editBook(R.string.library_menu_rename);EditText name=input("bookNameInput");
        main(()->{name.setText(" / ");dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();});
        check(dialog().isShowing()&&errorShown("bookNameError")&&store.item(ownedId).title.equals("UX Recovery – Original 2026"),"Empty rename silently replaced the book name");
        capture("invalid-book-name");report.put("invalidBookNameDoesNotRenameOrDismiss",true);
        ContentValues missing=new ContentValues();missing.put("uri","content://media/external/downloads/9223372036854775806");store.update(ownedId,missing);
        String revised="UX Recovery – Revised 2026";boolean[] busy={false};
        main(()->{name.setText(revised);Button save=dialog().getButton(AlertDialog.BUTTON_POSITIVE);save.performClick();busy[0]=!save.isEnabled()&&!name.isEnabled();});
        check(busy[0],"Save did not prevent duplicate submissions");
        for(int n=0;n<80;n++){if(name.isEnabled()&&errorShown("bookNameError"))break;Thread.sleep(75);}
        check(dialog().isShowing()&&name.isEnabled()&&errorShown("bookNameError")&&name.getText().toString().equals(revised),"Failed rename lost editable input");
        check(store.item(ownedId).title.equals("UX Recovery – Original 2026")&&originalHash.equals(pdfHash()),"Failed rename changed the original PDF");
        capture("rename-retry");report.put("failedRenameKeepsInputAndPdf",true);
        ContentValues restored=new ContentValues();restored.put("uri",published.toString());store.update(ownedId,restored);
        main(()->dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick());awaitSaved(revised,null);
        try(android.database.Cursor c=host.getContentResolver().query(published,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            check(c!=null&&c.moveToFirst()&&Names.fileName(revised).equals(c.getString(0)),"Actual PDF name not updated");
        }
        check(originalHash.equals(pdfHash())&&store.item(ownedId).page==1,"Rename changed PDF content or reading progress");report.put("renameRetryUpdatesFileAndKeepsContentAndProgress",true);
        editBook(R.string.library_menu_group);EditText group=input("bookNameInput");
        main(()->{group.setText("");dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();});
        check(errorShown("bookNameError")&&dialog().isShowing(),"Empty group dismissed");
        main(()->{group.setText("UX Research Collection");group.onEditorAction(EditorInfo.IME_ACTION_DONE);});awaitSaved(null,"UX Research Collection");
        check(originalHash.equals(pdfHash())&&store.item(ownedId).page==1,"Grouping changed content or progress");report.put("groupNameValidationAndImeSave",true);
    }
    private void downloads()throws Exception {
        Thread.sleep(2600); // Let the preceding save confirmation leave the screen.
        String dbName="ux-download-rows-"+System.nanoTime()+".db";Store temporary=new Store(host,dbName);
        try{
            long running=-1;for(int n=0;n<6;n++){Store.Item item=temporary.add("https://example.com/ux-task-"+n+".pdf",initial,"Design Journal – Issue "+(n+1)+" 2026","","");temporary.status(item.id,new String[]{Store.PAUSED,Store.READY,Store.FAILED,Store.AUTH,Store.WAITING,Store.RUNNING}[n],"");if(n==5)running=item.id;}
            host.getSharedPreferences("settings",0).edit().putBoolean("showCompleted",true).putBoolean("downloadSizes",false).commit();setStore(temporary);main(()->host.showTab("downloads"));test.waitForIdleSync();Thread.sleep(200);
            for(Store.Item item:temporary.history()){
                TextView status=(TextView)tag("downloadStatus:"+item.id);check(status!=null&&status.getLayout()!=null,"Task state not laid out");
                for(int line=0;line<status.getLayout().getLineCount();line++)check(status.getLayout().getEllipsisCount(line)==0,"Task state truncated");
                check(status.getLayout().getLineEnd(status.getLayout().getLineCount()-1)==status.length(),"Task state missing text");
            }
            capture("downloads-readable");report.put("downloadStatesReadable",true);
            long active=running;View row=tag("download:"+active);
            for(int n=0;n<20;n++){ContentValues value=new ContentValues();value.put("done",n*1000L);value.put("total",50000L);temporary.update(active,value);main(()->host.sendBroadcast(new Intent(DownloadService.EVENT).setPackage(host.getPackageName()).putExtra("id",active)));Thread.sleep(65);check(row==tag("download:"+active),"Progress rebuilt the task row");}
            report.put("progressKeepsRows",true);
            click("downloadFilter");clickText(R.string.downloads_show_unfinished);check(tag("download:2")==null,"Unfinished filter left a completed task");
            click("clearDownloadHistory");check(temporary.history().size()==4&&temporary.item(2).status.equals(Store.READY),"Clear history removed a book or unfinished task");
            report.put("clearHistoryKeepsBooksAndUnfinishedTasks",true);
            for(Store.Item item:temporary.history())temporary.status(item.id,Store.READY,"");
            main(()->host.showTab("downloads"));check(tag("downloadsShowAll")!=null,"Filtered empty state has no Show all recovery");
            capture("downloads-filter-empty");click("downloadsShowAll");check(tag("download:"+active)!=null,"Show all did not recover completed tasks");
            report.put("downloadFilterAndEmptyRecovery",true);
        }finally{setStore(store);temporary.close();host.deleteDatabase(dbName);}
    }
    void run()throws Exception {
        SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();Map<Long,String> original=new HashMap<>();for(Store.Item item:store.all())original.put(item.id,rowHash(item.id));
        try{fixture();forms();downloads();report.put("fontScale",host.getResources().getConfiguration().fontScale);report.put("widthDp",host.getResources().getConfiguration().screenWidthDp);report.put("locale",host.getResources().getConfiguration().getLocales().toLanguageTags());report.put("originalRecords",original.size());report.put("screenshots",output.getAbsolutePath());}
        finally{
            main(()->{AlertDialog d=dialog();if(d!=null)d.dismiss();host.testCatalog().close();host.testWeb().stopLoading();if(originalClient!=null)host.testWeb().setWebViewClient(originalClient);});
            if(published!=null)host.getContentResolver().delete(published,null,null);if(ownedId>0){store.remove(ownedId);Files.cover(host,ownedId).delete();}if(pdf!=null)pdf.delete();
            main(()->host.showTab("settings"));SharedPreferences.Editor edit=prefs.edit();
            for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort","showCompleted","downloadSizes"}){
                Object value=before.get(key);if(value==null)edit.remove(key);else if(value instanceof String text)edit.putString(key,text);else if(value instanceof Boolean checked)edit.putBoolean(key,checked);
            }edit.commit();
            for(long id:original.keySet())check(original.get(id).equals(rowHash(id)),"User record changed");report.put("userRecordsPreserved",true);report.put("ownedBookRemoved",ownedId<0||store.item(ownedId)==null);
        }
    }
}
