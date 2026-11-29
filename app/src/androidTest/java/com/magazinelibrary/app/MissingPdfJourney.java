package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reproduce a missing-file dead end using one owned record, without transferring a PDF. */
final class MissingPdfJourney {
    private final Instrumentation test;private final MainActivity host;private final JSONObject report;private final File output;
    MissingPdfJourney(Instrumentation t,MainActivity h,Bundle a,JSONObject r){test=t;host=h;report=r;output=new File(h.getExternalFilesDir(null),"missing-pdf-"+a.getString("phase","baseline"));output.mkdirs();}
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private View tag(View root,String name){if(name.equals(root.getTag()))return root;if(root instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){View v=tag(g.getChildAt(n),name);if(v!=null)return v;}return null;}
    private void capture(String name)throws Exception{Thread.sleep(250);Bitmap b=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){check(b!=null,"Screenshot unavailable");b.compress(Bitmap.CompressFormat.PNG,100,out);}finally{if(b!=null)b.recycle();}}
    private void buttons(AccessibilityNodeInfo node,JSONArray labels){if(node==null)return;if("android.widget.Button".contentEquals(node.getClassName())&&node.getText()!=null)labels.put(node.getText().toString());for(int n=0;n<node.getChildCount();n++)buttons(node.getChild(n),labels);}
    void run()throws Exception{
        Store store=Store.get(host);Set<Long> original=new HashSet<>();for(Store.Item row:store.all())original.add(row.id);
        SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();WebViewClient[] captured={null};main(()->captured[0]=host.testWeb().getWebViewClient());WebViewClient client=captured[0];
        String source="https://magazinelib.com/all/ux-owned-missing-file/",url="https://example.com/ux-owned-missing-file.pdf";
        Store.Item item=store.add(url,source,"UX Missing – Field Notes 2026","","");check(!original.contains(item.id),"Owned record collided with an existing book");ReaderActivity reader=null;
        try{
            File absent=new File(host.getCacheDir(),"ux-absent-"+item.id+".pdf");check(!absent.exists(),"Expected absent file already exists");ContentValues values=new ContentValues();values.put("status",Store.READY);values.put("uri",Uri.fromFile(absent).toString());values.put("pages",8);values.put("page",3);store.update(item.id,values);
            reader=(ReaderActivity)test.startActivitySync(new Intent(host,ReaderActivity.class).putExtra("id",item.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            boolean found=false;for(int n=0;n<100;n++){AccessibilityNodeInfo root=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getRootInActiveWindow();if(root!=null&&!root.findAccessibilityNodeInfosByText(host.getString(R.string.reader_open_failed_title)).isEmpty()){found=true;break;}Thread.sleep(60);}check(found,"Missing PDF did not show an opening error");
            JSONArray actions=new JSONArray();buttons(test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getRootInActiveWindow(),actions);report.put("openingErrorActions",actions);check(actions.length()==1,"Expected baseline single-back recovery gap changed");capture("opening-error-only-back");
            ReaderActivity prior=reader;main(prior::finish);for(int n=0;n<100&&!prior.isDestroyed();n++)Thread.sleep(40);check(prior.isDestroyed(),"Reader did not close");reader=null;
            main(()->{host.testWeb().stopLoading();host.testWeb().setWebViewClient(new WebViewClient(){
                @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){if(r.getUrl().toString().equals(source)){String html="<html><main id='primary'><article><h1 class='entry-title'>UX Missing – Field Notes 2026</h1><div class='entry-content'><a href='"+url+"'>UX Missing - Field Notes 2026.pdf</a></div></article></main></html>";return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));}return client.shouldInterceptRequest(v,r);}
                @Override public void onPageStarted(WebView v,String u,Bitmap b){client.onPageStarted(v,u,b);}
                @Override public void onPageFinished(WebView v,String u){client.onPageFinished(v,u);}
            });host.showTab("discover");host.showBrowser(false);host.testCatalog().load(source);});
            View[] pdf={null};for(int n=0;n<120;n++){main(()->pdf[0]=tag(host.testCatalog().view,"catalogPdf:"+url));if(pdf[0]!=null)break;Thread.sleep(60);}check(pdf[0]!=null,"Owned native PDF entry unavailable");main(()->pdf[0].performClick());Thread.sleep(250);
            main(()->{TextView status=(TextView)tag(host.testCatalog().view,"catalogStatus");check(host.getString(R.string.library_already_offline).contentEquals(status.getText()),"Expected already-offline dead end changed");});check(Store.READY.equals(store.item(item.id).status)&&store.item(item.id).page==3,"Missing-file discovery changed stored status or reading page");check(!Files.part(host,item.id).exists()&&!DownloadService.isAlive,"Baseline unexpectedly started a new transfer");capture("download-still-already-offline");
            report.put("missingPdfStillTreatedAsAlreadyOffline",true);report.put("originalPageRetained",true);report.put("baselineDefectReproduced",true);
        }finally{
            ReaderActivity remaining=reader;if(remaining!=null){main(remaining::finish);for(int n=0;n<100&&!remaining.isDestroyed();n++)Thread.sleep(40);}
            main(()->{host.testCatalog().close();host.testWeb().stopLoading();host.testWeb().setWebViewClient(client);host.showTab("settings");});store.remove(item.id);prefs.edit().remove("readerViewport."+item.id).apply();
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort"}){Object v=before.get(key);if(v==null)edit.remove(key);else if(v instanceof String s)edit.putString(key,s);}edit.commit();Set<Long> after=new HashSet<>();for(Store.Item row:store.all())after.add(row.id);check(after.equals(original),"Existing record membership changed");report.put("ownedRecordRemoved",store.item(item.id)==null);report.put("existingRecordMembershipPreserved",true);
        }
    }
}
