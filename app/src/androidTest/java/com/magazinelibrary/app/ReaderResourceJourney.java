package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.system.Os;
import android.view.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;

/** Count the actual descriptors belonging to an owned corrupt PDF across native retries. */
final class ReaderResourceJourney {
    private final Instrumentation test;private final MainActivity host;private final JSONObject report;private final Bundle args;
    ReaderResourceJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){this.test=test;this.host=host;this.args=args;this.report=report;}
    private void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private View tag(View root,String name){if(name.equals(root.getTag()))return root;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),name);if(found!=null)return found;}return null;}
    private void recovery(ReaderActivity reader)throws Exception {for(int n=0;n<150;n++){boolean[] shown={false};test.runOnMainSync(()->{View action=tag(reader.getWindow().getDecorView(),"recoveryRetry");shown[0]=action!=null&&action.isShown();});if(shown[0])return;Thread.sleep(25);}throw new AssertionError("Corrupt PDF did not offer retry");}
    private int descriptors(String prefix){int count=0;String[] entries=new File("/proc/self/fd").list();if(entries==null)throw new AssertionError("Descriptor inventory unavailable");for(String entry:entries)try{if(new File(Os.readlink("/proc/self/fd/"+entry)).getName().startsWith(new File(prefix).getName()))count++;}catch(Exception ignored){}return count;}
    void run()throws Exception {
        Store store=Store.get(host);Store.Item item=store.add("","","UX owned corrupt reader resource","","");
        File invalid=new File(host.getCacheDir(),"ux-owned-corrupt-"+item.id+".pdf");ReaderActivity reader=null;
        try {
            try(FileOutputStream out=new FileOutputStream(invalid)){out.write("%PDF-1.7\nThis deliberately incomplete owned file is not a readable PDF.\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            ContentValues values=new ContentValues();values.put("uri",Uri.fromFile(invalid).toString());values.put("status",Store.READY);values.put("page",3);values.put("pages",8);store.update(item.id,values);
            test.runOnMainSync(()->{host.testCatalog().close();host.testWeb().stopLoading();});
            String controlPrefix=new File(host.getCacheDir(),"reader-"+item.id+"-").getPath();File control=new File(controlPrefix+"control.pdf");
            try {try(FileOutputStream out=new FileOutputStream(control)){out.write(new byte[]{1,2,3});}try(android.os.ParcelFileDescriptor held=android.os.ParcelFileDescriptor.open(control,android.os.ParcelFileDescriptor.MODE_READ_ONLY)){report.put("ownedControlFdTarget",Os.readlink("/proc/self/fd/"+held.getFd()));check(descriptors(controlPrefix)>=1,"Descriptor probe cannot observe its known open control file");}check(descriptors(controlPrefix)==0,"Control descriptor did not close");report.put("descriptorInventoryPositiveControl",true);}finally{control.delete();}
            reader=(ReaderActivity)test.startActivitySync(new Intent(host,ReaderActivity.class).putExtra("id",item.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            String prefix=new File(host.getCacheDir(),"reader-"+item.id+"-").getPath();JSONArray samples=new JSONArray();ReaderActivity active=reader;
            for(int n=0;n<12;n++){recovery(active);samples.put(descriptors(prefix));if(n<11)test.runOnMainSync(()->check(tag(active.getWindow().getDecorView(),"recoveryRetry").performClick(),"Native reader retry unavailable"));}
            report.put("ownedFallbackDescriptorsAfterEachAttempt",samples);int maximum=0;for(int n=0;n<samples.length();n++)maximum=Math.max(maximum,samples.getInt(n));report.put("maximumOwnedFallbackDescriptors",maximum);report.put("resourceLeakObserved",maximum>0);report.put("originalReadingPageRetained",store.item(item.id).page==3);
            check(store.item(item.id).page==3&&Store.READY.equals(store.item(item.id).status),"Repeated corrupt retries changed reading metadata");
            if("true".equals(args.getString("requireClosed")))check(maximum==0,"Failed PDF open retained its fallback descriptor");
        } finally {
            if(reader!=null){ReaderActivity active=reader;test.runOnMainSync(active::finish);for(int n=0;n<100&&!active.isDestroyed();n++)Thread.sleep(25);check(active.isDestroyed(),"Resource-test reader did not close");}
            store.remove(item.id);invalid.delete();Files.cover(host,item.id).delete();Files.part(host,item.id).delete();host.getSharedPreferences("settings",0).edit().remove("readerViewport."+item.id).apply();report.put("ownedRecordAndFileRemoved",store.item(item.id)==null&&!invalid.exists());
        }
    }
}
