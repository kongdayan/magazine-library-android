package com.magazinelibrary.app;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Owns one public HTTPS sample task; never changes TLS factories, cookies or network policy. */
final class NetworkProcessFixture {
    private static final String URL="https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/pdfreference1.7old.pdf";
    private static final String TITLE="UX Network Sample – October 2026";
    private static final String SHA="4aa598e7e2cc88867565fae793db38c140a10ca2b5551dccdb45e2124282ce29";
    private static String cookies()throws Exception{java.util.concurrent.FutureTask<String> task=new java.util.concurrent.FutureTask<>(()->android.webkit.CookieManager.getInstance().getCookie(URL));new android.os.Handler(android.os.Looper.getMainLooper()).post(task);return task.get(5,java.util.concurrent.TimeUnit.SECONDS);}
    private static String hex(byte[] bytes){StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();}
    private static String rows(Context context,long except)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");try(Cursor r=Store.get(context).getReadableDatabase().query("items",null,except<0?null:"id!=?",except<0?null:new String[]{""+except},null,null,"id")){
            while(r.moveToNext())for(int n=0;n<r.getColumnCount();n++)hash.update((r.getColumnName(n)+":"+(r.isNull(n)?"<null>":r.getString(n))+"\n").getBytes(StandardCharsets.UTF_8));
        }return hex(hash.digest());
    }
    static JSONObject run(Context context,Bundle args)throws Exception{
        Store store=Store.get(context);File journal=new File(context.getFilesDir(),"verification-network-r19.json");String mode=args.getString("mode","");
        if(mode.equals("networkFixtureCreate")){
            if(journal.exists()||DownloadService.isAlive)throw new IOException("An owned fixture or service is already active");
            String existing=cookies();if(existing!=null&&!existing.isEmpty())throw new IOException("Public sample host already has cookies; keep existing session isolated");
            for(Store.Item row:store.all())if(Store.RUNNING.equals(row.status)||Store.QUEUED.equals(row.status))throw new IOException("Existing active task must stay isolated");
            String before=rows(context,-1);Store.Item item=store.add(URL,URL,TITLE,"","");store.status(item.id,Store.PAUSED,"");
            JSONObject owner=new JSONObject().put("id",item.id).put("url",URL).put("title",TITLE).put("expectedBytes",32453129).put("expectedSha256",SHA).put("originalRows",before);
            try(FileWriter out=new FileWriter(journal)){out.write(owner.toString());}return owner.put("success",true).put("noActivityLaunched",true);
        }
        if(!journal.exists())throw new IOException("Owned network fixture absent");JSONObject owner=new JSONObject(new String(java.nio.file.Files.readAllBytes(journal.toPath()),StandardCharsets.UTF_8));long id=owner.getLong("id");Store.Item item=store.item(id);
        if(!rows(context,id).equals(owner.getString("originalRows")))throw new IOException("Original library changed");
        if(item!=null&&(!item.title.equals(TITLE)||!item.url.equals(URL)||!item.tree.isEmpty()))throw new IOException("Owned task identity changed");
        JSONObject report=new JSONObject().put("success",true).put("noActivityLaunched",true).put("status",item==null?"removed":item.status).put("partBytes",Files.part(context,id).length());
        if(item!=null){report.put("done",item.done).put("total",item.total).put("pages",item.pages).put("hasValidator",!item.etag.isEmpty());
            if(Store.READY.equals(item.status)){
                byte[] bytes;try(InputStream in=context.getContentResolver().openInputStream(Uri.parse(item.uri))){if(in==null)throw new IOException("Published sample unavailable");bytes=in.readAllBytes();}
                if(bytes.length!=32453129||!hex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(SHA))throw new IOException("Published sample bytes changed");
                report.put("publishedSha256",SHA).put("sampleReadable",item.pages>0);
            }
        }
        if(mode.equals("networkFixtureInspect"))return report;
        if(!mode.equals("networkFixtureCleanup"))throw new IOException("Unknown network fixture operation");
        if(item!=null)Files.remove(context,item,!item.uri.isEmpty());
        if(Files.part(context,id).exists()||!rows(context,-1).equals(owner.getString("originalRows")))throw new IOException("Owned fixture cleanup incomplete");
        String added=cookies();if(added!=null&&!added.isEmpty()){
            java.util.ArrayList<String> expired=new java.util.ArrayList<>();for(String value:added.split(";")){String name=value.trim().split("=",2)[0];if(!name.matches("[A-Za-z0-9_-]+"))throw new IOException("Unexpected sample cookie name");for(String domain:new String[]{"","; Domain=adobe.com","; Domain=opensource.adobe.com"})expired.add(name+"=; Max-Age=0; Path=/; Secure"+domain);}
            java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(expired.size());new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{for(String value:expired)android.webkit.CookieManager.getInstance().setCookie(URL,value,ok->done.countDown());});if(!done.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("Sample cookie cleanup timed out");
        }
        String left=cookies();if(left!=null&&!left.isEmpty())throw new IOException("Sample cookies remain");
        if(!journal.delete())throw new IOException("Owned journal cleanup failed");return report.put("ownedTaskAndPdfRemoved",true).put("originalRecordsPreserved",true);
    }
}
