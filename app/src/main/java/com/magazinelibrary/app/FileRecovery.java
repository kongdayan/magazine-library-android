package com.magazinelibrary.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Scoped document grants for an explicitly selected replacement; never requests storage access. */
final class FileRecovery {
    private FileRecovery() {}
    static final class Pending {
        final long book;final String previous,selected,token;
        Pending(long book,String previous,String selected,String token){this.book=book;this.previous=previous;this.selected=selected;this.token=token;}
    }
    private static final Map<Long,Pending> pending=new HashMap<>();
    private static final Set<String> validationFiles=new HashSet<>();
    private static AtomicFile journal(Context c,long id){File folder=new File(c.getFilesDir(),"replacements");folder.mkdirs();return new AtomicFile(new File(folder,id+".json"));}
    private static Pending read(Context c,long id)throws IOException{
        AtomicFile file=journal(c,id);if(!file.getBaseFile().exists()&&!new File(file.getBaseFile()+".bak").exists())return null;
        try(InputStream in=file.openRead();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buffer=new byte[1024];int n;while((n=in.read(buffer))!=-1){if(bytes.size()+n>16384)throw new IOException("Invalid replacement state");bytes.write(buffer,0,n);}
            JSONObject value=new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));String selected=value.getString("selected"),previous=value.getString("previous"),token=value.getString("token");
            if(id<=0||value.getLong("book")!=id||!"content".equals(Uri.parse(selected).getScheme())||previous.isEmpty()||!token.matches("[0-9a-f-]{36}"))throw new IOException("Invalid replacement state");
            return new Pending(id,previous,selected,token);
        }catch(org.json.JSONException invalid){throw new IOException("Invalid replacement state",invalid);}
    }
    /** Metadata I/O runs on the reader worker, before copying any replacement bytes. */
    static Pending remember(Context c,long book,String previous,String selected)throws IOException{
        Pending old,result;
        synchronized(FileRecovery.class){
            Store.Item current=Store.get(c).item(book);if(current==null||!previous.equals(current.uri))throw new IOException("Book changed");
            old=read(c,book);
            if(old!=null&&old.previous.equals(previous)&&old.selected.equals(selected)){pending.put(book,old);return old;}
            result=new Pending(book,previous,selected,UUID.randomUUID().toString());AtomicFile file=journal(c,book);FileOutputStream out=null;
            try{byte[] bytes=new JSONObject().put("book",book).put("previous",previous).put("selected",selected).put("token",result.token).toString().getBytes(StandardCharsets.UTF_8);out=file.startWrite();out.write(bytes);file.finishWrite(out);out=null;pending.put(book,result);}
            catch(Exception error){if(out!=null)file.failWrite(out);throw error instanceof IOException io?io:new IOException(error);}
        }
        if(old!=null&&!old.selected.equals(selected))releaseUnused(c,old.selected);return result;
    }
    static synchronized Pending restore(Context c,long book){try{Pending value=read(c,book);if(value!=null)pending.put(book,value);return value;}catch(IOException invalid){return null;}}
    private static boolean current(Pending value){Pending latest=pending.get(value.book);return latest!=null&&latest.token.equals(value.token);}
    /** Guard and library publication share the metadata lock; an older selection cannot win. */
    static synchronized Store.Item publish(Context c,Pending value,int pages,long bytes){return current(value)?Store.get(c).relink(value.book,value.previous,value.selected,pages,bytes):null;}
    static void finish(Context c,Pending value){
        if(value==null)return;
        synchronized(FileRecovery.class){try{Pending latest=read(c,value.book);if(latest!=null&&latest.token.equals(value.token))journal(c,value.book).delete();}catch(IOException ignored){}if(current(value))pending.remove(value.book);}
        releaseUnused(c,value.selected);
    }
    static void cancelPending(Context c,long book){
        Pending value;synchronized(FileRecovery.class){value=restore(c,book);journal(c,book).delete();pending.remove(book);}
        if(value!=null)releaseUnused(c,value.selected);pruneValidation(c,book);
    }
    private static synchronized boolean pendingUses(Context c,String uri){
        File[] files=new File(c.getFilesDir(),"replacements").listFiles((dir,name)->name.endsWith(".json")||name.endsWith(".json.bak"));if(files==null)return false;
        for(File file:files)try{Pending value=read(c,Long.parseLong(file.getName().substring(0,file.getName().indexOf('.'))));if(value!=null&&uri.equals(value.selected))return true;}catch(Exception ignored){}
        return false;
    }
    static synchronized void pruneValidation(Context c,long book){
        File[] files=c.getCacheDir().listFiles((dir,name)->name.startsWith("replacement-"+book+"-")&&name.endsWith(".pdf"));if(files==null)return;
        for(File file:files)if(!validationFiles.contains(file.getAbsolutePath()))file.delete();
    }
    static synchronized File validationFile(Context c,long book)throws IOException{pruneValidation(c,book);File file=File.createTempFile("replacement-"+book+"-",".pdf",c.getCacheDir());validationFiles.add(file.getAbsolutePath());return file;}
    static synchronized void releaseValidation(File file){if(file!=null){validationFiles.remove(file.getAbsolutePath());file.delete();}}

    static void retain(Context context, Uri uri, int flags) {
        if (!"content".equals(uri.getScheme()) || (flags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0)
            throw new SecurityException("No document read grant");
        context.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    static void releaseUnused(Context context, String value) {
        if (value == null || value.isEmpty()) return;
        if (pendingUses(context,value)) return;
        try (android.database.Cursor cursor = Store.get(context).getReadableDatabase().query(
                "items", new String[]{"id"}, "uri=? OR tree=?", new String[]{value, value},
                null, null, null, "1")) {if (cursor.moveToFirst()) return;}
        if (value.equals(context.getSharedPreferences("settings", 0).getString("tree", ""))) return;
        try {
            Uri uri = Uri.parse(value);
            for (android.content.UriPermission permission : context.getContentResolver().getPersistedUriPermissions())
                if (uri.equals(permission.getUri()) && permission.isReadPermission()) {
                    context.getContentResolver().releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    return;
                }
        } catch (SecurityException ignored) { }
    }
}
