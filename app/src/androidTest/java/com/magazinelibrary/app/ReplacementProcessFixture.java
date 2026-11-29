package com.magazinelibrary.app;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Owns a missing personal book and a selectable independent provider PDF. No Activity launch. */
final class ReplacementProcessFixture {
    private static String rows(Context c,long except)throws Exception{MessageDigest h=MessageDigest.getInstance("SHA-256");try(Cursor r=Store.get(c).getReadableDatabase().query("items",null,except<0?null:"id!=?",except<0?null:new String[]{""+except},null,null,"id")){while(r.moveToNext())for(int n=0;n<r.getColumnCount();n++)h.update((r.getColumnName(n)+":"+(r.isNull(n)?"<null>":r.getString(n))+"\n").getBytes(StandardCharsets.UTF_8));}return android.util.Base64.encodeToString(h.digest(),2);}
    private static JSONObject provider(Context c,String method)throws Exception{Bundle b=c.getContentResolver().call(StorageFixtureControl.URI,method,null,null);if(b==null||b.containsKey("error"))throw new IOException("Owned provider unavailable");return new JSONObject(b.getString("report"));}
    static JSONObject run(Context c,Bundle args)throws Exception{
        File journal=new File(c.getFilesDir(),"verification-replacement-r20.json");Store store=Store.get(c);String mode=args.getString("mode","");
        if(mode.equals("replacementFixtureCreate")){
            if(journal.exists()||DownloadService.isAlive)throw new IOException("Owned fixture or transfer already active");
            String original=rows(c,-1);JSONObject seeded=provider(c,"fixtureRecoverySeed");JSONObject document=seeded.getJSONArray("documents").getJSONObject(0);
            Store.Item item=store.add("","","R20 Reader Atlas – October 2026","","");String missing=Uri.fromFile(new File(c.getFilesDir(),"verification-r20-missing.pdf")).toString();ContentValues v=new ContentValues();v.put("uri",missing);v.put("series","My recovery collection");v.put("status",Store.READY);v.put("pages",8);v.put("page",6);v.put("done",12345);v.put("total",12345);store.update(item.id,v);
            JSONObject owner=new JSONObject().put("id",item.id).put("title",item.title).put("series","My recovery collection").put("originalUri",missing).put("originalPage",6).put("originalRows",original).put("document",document);
            try(FileWriter out=new FileWriter(journal)){out.write(owner.toString());}return owner.put("success",true).put("noActivityLaunched",true);
        }
        if(!journal.exists())throw new IOException("Owned fixture absent");JSONObject owner=new JSONObject(new String(java.nio.file.Files.readAllBytes(journal.toPath()),StandardCharsets.UTF_8));long id=owner.getLong("id");Store.Item item=store.item(id);
        if(item==null||!owner.getString("title").equals(item.title)||!owner.getString("series").equals(item.series)||!rows(c,id).equals(owner.getString("originalRows")))throw new IOException("Original records or owned identity changed");
        if(mode.equals("replacementFixturePolicy")){
            if(!item.uri.equals(owner.getString("originalUri")))throw new IOException("Policy fixture must be an unrestored book");
            provider(c,"fixtureGrantRecoveryDocument");Uri selected=android.provider.DocumentsContract.buildDocumentUri(SlowStorageProvider.AUTHORITY,"r17-1");FileRecovery.retain(c,selected,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            FileRecovery.Pending pending=FileRecovery.remember(c,id,item.uri,selected.toString());FileRecovery.releaseUnused(c,selected.toString());boolean kept=c.getContentResolver().getPersistedUriPermissions().stream().anyMatch(p->p.getUri().equals(selected));if(!kept)throw new IOException("Pending selection lost its read permission");
            FileRecovery.Pending restored=FileRecovery.restore(c,id);if(restored==null||!restored.token.equals(pending.token))throw new IOException("Durable selection identity changed");
            ContentValues newer=new ContentValues();newer.put("uri",item.uri+"?newer");store.update(id,newer);if(FileRecovery.publish(c,pending,3,owner.getJSONObject("document").getLong("bytes"))!=null||!store.item(id).uri.equals(item.uri+"?newer"))throw new IOException("Pending selection overwrote a changed book");newer.put("uri",item.uri);store.update(id,newer);
            FileRecovery.finish(c,pending);if(c.getContentResolver().getPersistedUriPermissions().stream().anyMatch(p->p.getUri().equals(selected)))throw new IOException("Finished unused selection retained access");
            return new JSONObject().put("success",true).put("pendingOnlyReferenceKeepsGrant",true).put("pendingIdentityRestoresFromDisk",true).put("changedBookRejectsPublication",true).put("finishedUnusedGrantReleased",true).put("noActivityLaunched",true);
        }
        JSONObject report=new JSONObject().put("success",true).put("noActivityLaunched",true).put("id",id).put("uri",item.uri).put("page",item.page).put("pages",item.pages).put("grantCount",c.getContentResolver().getPersistedUriPermissions().size());
        JSONArray cached=new JSONArray();File[] files=c.getCacheDir().listFiles((dir,name)->name.startsWith("replacement-"+id+"-")&&name.endsWith(".pdf"));if(files!=null)for(File f:files)cached.put(new JSONObject().put("name",f.getName()).put("bytes",f.length()));report.put("validationCache",cached);report.put("pendingChoicePresent",new File(c.getFilesDir(),"replacements/"+id+".json").exists());if(!item.uri.equals(owner.getString("originalUri"))){MessageDigest hash=MessageDigest.getInstance("SHA-256");try(InputStream in=c.getContentResolver().openInputStream(Uri.parse(item.uri))){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)hash.update(buffer,0,n);}StringBuilder hex=new StringBuilder();for(byte value:hash.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",value&255));report.put("selectedPdfHashMatches",hex.toString().equals(owner.getJSONObject("document").getString("sha256")));}
        if(mode.equals("replacementFixtureInspect"))return report;
        if(!mode.equals("replacementFixtureCleanup"))throw new IOException("Unknown fixture mode");
        Files.remove(c,item,false);for(android.content.UriPermission p:c.getContentResolver().getPersistedUriPermissions())if(p.getUri().getAuthority().equals(SlowStorageProvider.AUTHORITY))c.getContentResolver().releasePersistableUriPermission(p.getUri(),Intent.FLAG_GRANT_READ_URI_PERMISSION);
        provider(c,"fixtureCleanup");if(files!=null)for(File f:files)f.delete();if(!journal.delete()||!rows(c,-1).equals(owner.getString("originalRows")))throw new IOException("Owned fixture cleanup incomplete");return report.put("ownedRowsFilesAndGrantsRemoved",true).put("originalRecordsPreserved",true);
    }
}
