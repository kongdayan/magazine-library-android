package com.magazinelibrary.app;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Seeds a complete validated PDF, so ordinary saves need no test TLS policy in the app. */
final class StorageProcessFixture {
    private static String hex(byte[] b){StringBuilder out=new StringBuilder();for(byte v:b)out.append(String.format(Locale.ROOT,"%02x",v&255));return out.toString();}
    private static String rows(Context c,long exclude)throws Exception{MessageDigest hash=MessageDigest.getInstance("SHA-256");try(Cursor r=Store.get(c).getReadableDatabase().query("items",null,exclude<0?null:"id!=?",exclude<0?null:new String[]{""+exclude},null,null,"id")){while(r.moveToNext())for(int n=0;n<r.getColumnCount();n++)hash.update((r.getColumnName(n)+":"+(r.isNull(n)?"<null>":r.getString(n))+"\n").getBytes(StandardCharsets.UTF_8));}return hex(hash.digest());}
    private static String sha(File f)throws Exception{MessageDigest hash=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)hash.update(b,0,n);}return hex(hash.digest());}
    private static String read(File f)throws Exception{StringBuilder out=new StringBuilder();try(Reader in=new FileReader(f)){char[] b=new char[4096];int n;while((n=in.read(b))!=-1)out.append(b,0,n);}return out.toString();}
    private static String grants(Context c)throws Exception{ArrayList<String> values=new ArrayList<>();for(android.content.UriPermission p:c.getContentResolver().getPersistedUriPermissions())values.add(p.getUri()+":"+p.isReadPermission()+":"+p.isWritePermission());Collections.sort(values);return hex(MessageDigest.getInstance("SHA-256").digest(values.toString().getBytes(StandardCharsets.UTF_8)));}
    static JSONObject run(Context c,Bundle args)throws Exception{
        File journal=new File(c.getFilesDir(),"verification-storage-r17.json");Store store=Store.get(c);String operation=args.getString("mode","");
        if("storageFixtureGrantAudit".equals(operation))return new JSONObject().put("success",true).put("grantsSha256",grants(c)).put("grantCount",c.getContentResolver().getPersistedUriPermissions().size()).put("noActivityLaunched",true);
        if("storageFixtureCleanupUnjournaled".equals(operation)){
            if(journal.exists()||store.all().size()!=1)throw new IOException("Interrupted setup is not isolated");Store.Item orphan=store.all().get(0);
            if(!orphan.uri.isEmpty()||!orphan.url.equals("https://localhost:1/owned-r17.pdf")||!orphan.title.equals("R17 Storage Atlas – October 2026")||!orphan.tree.equals(SlowStorageProvider.TREE.toString())||Files.validate(Files.part(c,orphan.id))!=3)throw new IOException("Not the interrupted owned setup");
            Files.remove(c,orphan,false);return new JSONObject().put("success",true).put("onlyInterruptedOwnedSetupRemoved",true);
        }
        if("storageFixtureCreate".equals(operation)){
            if(journal.exists())throw new IOException("Owned fixture already exists");String original=rows(c,-1),originalGrants=grants(c);long id=store.add("https://localhost:1/owned-r17.pdf","","R17 Storage Atlas – October 2026",SlowStorageProvider.TREE.toString(),"").id;File part=Files.part(c,id);
            JSONObject initial=new JSONObject().put("bookId",id).put("title",store.item(id).title).put("tree",SlowStorageProvider.TREE.toString()).put("originalRecordsSha256",original).put("originalGrantsSha256",originalGrants);try(FileWriter out=new FileWriter(journal)){out.write(initial.toString());}
            Bitmap noise=Bitmap.createBitmap(768,768,Bitmap.Config.ARGB_8888);int[] pixels=new int[768*768];Random random=new Random(17);for(int n=0;n<pixels.length;n++)pixels[n]=0xff000000|random.nextInt(0x1000000);noise.setPixels(pixels,0,768,0,0,768,768);PdfDocument pdf=new PdfDocument();
            try{for(int n=0;n<3;n++){PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(600,840,n+1).create());Canvas canvas=page.getCanvas();canvas.drawColor(Ui.BG);Paint ink=new Paint(3);ink.setColor(Ui.GREEN);ink.setTextSize(32);canvas.drawText("STORAGE ATLAS",30,70,ink);ink.setTextSize(20);canvas.drawText("Process recovery / page "+(n+1),30,110,ink);canvas.drawBitmap(noise,null,new Rect(30,180,570,720),ink);pdf.finishPage(page);}try(OutputStream out=new FileOutputStream(part)){pdf.writeTo(out);}}finally{pdf.close();noise.recycle();}
            if(part.length()<524288||Files.validate(part)!=3)throw new IOException("Fixture PDF too small or invalid");Bundle config=new Bundle();config.putLong("expected",part.length());Bundle result=c.getContentResolver().call(StorageFixtureControl.URI,"fixtureGrant","r17",config);if(result==null||result.containsKey("error"))throw new IOException("Fixture provider grant failed: "+result);
            c.getContentResolver().takePersistableUriPermission(SlowStorageProvider.TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            ContentValues values=new ContentValues();values.put("status",Store.PAUSED);values.put("done",part.length());values.put("total",part.length());values.put("pages",3);store.update(id,values);
            JSONObject owner=new JSONObject().put("bookId",id).put("title",store.item(id).title).put("tree",SlowStorageProvider.TREE.toString()).put("bytes",part.length()).put("pdfSha256",sha(part)).put("originalRecordsSha256",original).put("originalGrantsSha256",originalGrants);
            try(FileWriter out=new FileWriter(journal)){out.write(owner.toString());}return owner.put("success",true).put("noActivityLaunched",true);
        }
        if(!journal.exists())throw new IOException("Fixture journal absent");JSONObject owner=new JSONObject(read(journal));long id=owner.getLong("bookId");Store.Item item=store.item(id);
        if(!rows(c,id).equals(owner.getString("originalRecordsSha256")))throw new IOException("Original library changed");
        File outputJournal=new File(Files.part(c,id).getParentFile(),id+".output.json");
        if(item==null){if(Files.part(c,id).exists()||outputJournal.exists())throw new IOException("Removed task retained private transfer/output data");}
        else if(!item.title.equals(owner.getString("title"))||!item.url.equals("https://localhost:1/owned-r17.pdf")||(!item.tree.isEmpty()&&!item.tree.equals(owner.getString("tree"))))throw new IOException("Owned task identity changed");
        File[] deferred=Files.part(c,id).getParentFile().listFiles((dir,name)->name.startsWith(id+".abandoned-")&&name.endsWith(".json"));int deferredCount=deferred==null?0:deferred.length;
        JSONObject inspect=new JSONObject().put("success",true).put("status",item==null?"removed":item.status).put("partBytes",Files.part(c,id).length()).put("outputJournalPresent",outputJournal.exists()).put("deferredOutputCount",deferredCount).put("ownedTreeWritePermission",c.checkUriPermission(SlowStorageProvider.TREE,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED).put("noActivityLaunched",true);
        if(item!=null){inspect.put("uri",item.uri).put("done",item.done).put("total",item.total).put("pages",item.pages);
            if(Store.READY.equals(item.status)){MessageDigest hash=MessageDigest.getInstance("SHA-256");try(InputStream in=c.getContentResolver().openInputStream(Uri.parse(item.uri))){if(in==null)throw new IOException("No published stream");byte[] bytes=new byte[65536];int n;while((n=in.read(bytes))!=-1)hash.update(bytes,0,n);}String actual=hex(hash.digest());if(!actual.equals(owner.getString("pdfSha256")))throw new IOException("Owned published PDF changed");inspect.put("publishedSha256",actual);}
        }
        if("storageFixtureInspect".equals(operation))return inspect;
        if(!"storageFixtureCleanup".equals(operation))throw new IOException("Unknown fixture mode");
        if(deferredCount>0){Bundle config=new Bundle();config.putLong("expected",owner.getLong("bytes"));Bundle granted=c.getContentResolver().call(StorageFixtureControl.URI,"fixtureGrant","r17",config);if(granted==null||granted.containsKey("error"))throw new IOException("Owned regrant failed");c.getContentResolver().takePersistableUriPermission(SlowStorageProvider.TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}
        if(item!=null)Files.remove(c,item,!item.uri.isEmpty());
        File[] left=Files.part(c,id).getParentFile().listFiles((dir,name)->name.startsWith(id+".abandoned-")&&name.endsWith(".json"));if(left!=null&&left.length>0)throw new IOException("Owned deferred cleanup did not recover after regrant");
        if(c.getContentResolver().getPersistedUriPermissions().stream().anyMatch(p->p.getUri().equals(SlowStorageProvider.TREE)))c.getContentResolver().releasePersistableUriPermission(SlowStorageProvider.TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);Bundle cleanup=c.getContentResolver().call(StorageFixtureControl.URI,"fixtureCleanup","r17",null);if(cleanup==null||cleanup.containsKey("error"))throw new IOException("Provider cleanup failed: "+cleanup);
        if(!grants(c).equals(owner.getString("originalGrantsSha256"))||!rows(c,-1).equals(owner.getString("originalRecordsSha256")))throw new IOException("Original grants/library changed");
        if(!journal.delete())throw new IOException("Fixture journal cleanup failed");return new JSONObject().put("success",true).put("originalRecordsAndGrantsUnchanged",true).put("ownedRowAndOutputsRemoved",true).put("noActivityLaunched",true);
    }
}
