package com.magazinelibrary.app;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** A journal-owned existing book backed by the separate streaming test provider. No UI. */
final class ReaderLoadingFixture {
    private static String rows(Context c,long except)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(Cursor cursor=Store.get(c).getReadableDatabase().query("items",null,except<0?null:"id!=?",except<0?null:new String[]{""+except},null,null,"id")){
            while(cursor.moveToNext())for(int n=0;n<cursor.getColumnCount();n++)hash.update((cursor.getColumnName(n)+":"+(cursor.isNull(n)?"<null>":cursor.getString(n))+"\n").getBytes(StandardCharsets.UTF_8));
        }return android.util.Base64.encodeToString(hash.digest(),2);
    }
    private static JSONObject provider(Context c,String name)throws Exception{
        Bundle result=c.getContentResolver().call(StorageFixtureControl.URI,name,null,null);
        if(result==null||result.containsKey("error"))throw new IOException("Owned provider unavailable");return new JSONObject(result.getString("report"));
    }
    private static File[] copies(Context c,long book){File[] list=c.getCacheDir().listFiles((d,n)->n.startsWith("reader-"+book+"-")&&n.endsWith(".pdf"));return list==null?new File[0]:list;}
    static JSONObject run(Context c,Bundle args)throws Exception{
        String fixture=args.getString("fixtureId","");if(!fixture.matches("r22-[a-z0-9-]{1,50}"))throw new IOException("Invalid fixture identity");
        File journal=new File(c.getFilesDir(),"verification-loading-"+fixture+".json");Store store=Store.get(c);String mode=args.getString("mode");
        if(mode.equals("readerLoadingPolicy")){
            long key=8000000000000L;File a=null,b=null;
            File stale=new File(c.getCacheDir(),"reader-"+(key+1)+"-"+System.nanoTime()+".pdf");
            File keep=new File(c.getCacheDir(),"reader-"+key+"-r22-keep.pdf");
            if(keep.exists())throw new IOException("Protected control fixture already exists");
            try{
                a=ReaderCopies.create(c,key);b=ReaderCopies.create(c,key);
                if(!stale.createNewFile()||!keep.createNewFile())throw new IOException("Control file creation failed");
                ReaderCopies.prune(c);
                if(!a.exists()||!b.exists()||stale.exists()||!keep.exists())throw new IOException("Copy ownership policy failed");
                ReaderCopies.release(a);if(a.exists()||!b.exists())throw new IOException("One reader closed another's copy");
                ReaderCopies.release(b);if(b.exists())throw new IOException("Released copy retained");
                return new JSONObject().put("success",true).put("concurrentReaderCopiesProtected",true).put("inactiveCopyPruned",true).put("unrecognizedCacheNamePreserved",true).put("onlyReleasedCopyRemoved",true).put("noActivityLaunched",true);
            }finally{ReaderCopies.release(a);ReaderCopies.release(b);stale.delete();keep.delete();}
        }
        if(mode.equals("readerLoadingCreate")){
            if(journal.exists()||DownloadService.isAlive)throw new IOException("Fixture already exists or transfer active");String original=rows(c,-1);
            JSONObject seeded=provider(c,"fixtureRecoverySeed"),document=seeded.getJSONArray("documents").getJSONObject(0);
            provider(c,"fixtureGrantRecoveryDocument");Uri uri=DocumentsContract.buildDocumentUri(SlowStorageProvider.AUTHORITY,"r17-1");FileRecovery.retain(c,uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Store.Item item=store.add("","","R22 Reading Atlas – October 2026","","");ContentValues values=new ContentValues();values.put("uri",uri.toString());values.put("series","My reading collection");values.put("status",Store.READY);values.put("pages",3);values.put("page",1);values.put("done",document.getLong("bytes"));values.put("total",document.getLong("bytes"));store.update(item.id,values);
            JSONObject owner=new JSONObject().put("fixtureId",fixture).put("id",item.id).put("title",item.title).put("series","My reading collection").put("uri",uri.toString()).put("originalRows",original).put("document",document);
            try(FileWriter out=new FileWriter(journal)){out.write(owner.toString());}return owner.put("success",true).put("noActivityLaunched",true);
        }
        if(!journal.exists())throw new IOException("Owned fixture journal absent");JSONObject owner=new JSONObject(new String(java.nio.file.Files.readAllBytes(journal.toPath()),StandardCharsets.UTF_8));long id=owner.getLong("id");Store.Item item=store.item(id);
        if(item==null||!item.title.equals(owner.getString("title"))||!item.series.equals(owner.getString("series"))||!item.uri.equals(owner.getString("uri"))||!Store.READY.equals(item.status)||!rows(c,id).equals(owner.getString("originalRows")))throw new IOException("Owned identity or original rows changed");
        JSONArray cache=new JSONArray();for(File file:copies(c,id))cache.put(new JSONObject().put("name",file.getName()).put("bytes",file.length()));JSONObject current=provider(c,"fixtureSnapshot");
        JSONObject report=new JSONObject().put("success",true).put("noActivityLaunched",true).put("id",id).put("page",item.page).put("pages",item.pages).put("copyFiles",cache).put("provider",current).put("grantCount",c.getContentResolver().getPersistedUriPermissions().size());
        if(mode.equals("readerLoadingInspect"))return report;
        if(!mode.equals("readerLoadingCleanup"))throw new IOException("Unknown fixture mode");
        if(current.getInt("activeReaders")!=0)throw new IOException("Owned reader remains active");
        if(!current.getJSONArray("documents").getJSONObject(0).getString("sha256").equals(owner.getJSONObject("document").getString("sha256")))throw new IOException("Owned source PDF changed");
        Files.remove(c,item,false);FileRecovery.releaseUnused(c,item.uri);for(File file:copies(c,id))if(!file.delete())throw new IOException("Owned cache removal failed");provider(c,"fixtureCleanup");
        if(!journal.delete()||!rows(c,-1).equals(owner.getString("originalRows")))throw new IOException("Cleanup or original rows differ");c.getSharedPreferences("settings",0).edit().remove("readerViewport."+id).commit();
        return report.put("originalRowsAndSourceBytesPreserved",true).put("ownedBookCopiesAndGrantRemoved",true);
    }
}
