package com.magazinelibrary.app;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** A private reservation for a newly created output, retained until library publication commits. */
final class PendingSave {
    private PendingSave() {}
    private static final java.util.Map<Long,java.lang.ref.WeakReference<TaskLock>> locks=new java.util.WeakHashMap<>();
    private static final class TaskLock {final Long key;TaskLock(Long key){this.key=key;}}
    private static synchronized TaskLock lock(long id){
        Long key=id;java.lang.ref.WeakReference<TaskLock> ref=locks.get(key);TaskLock value=ref==null?null:ref.get();
        if(value==null){value=new TaskLock(key);locks.put(key,new java.lang.ref.WeakReference<>(value));}return value;
    }

    private static AtomicFile journal(Context c,long id) {
        return new AtomicFile(new File(Files.part(c,id).getParentFile(),id+".output.json"));
    }
    private static JSONObject read(Context c,long id)throws IOException {
        return read(journal(c,id),id);
    }
    private static JSONObject read(AtomicFile file,long id)throws IOException {
        if(!file.getBaseFile().exists()&&!new File(file.getBaseFile()+".bak").exists())return null;
        try(InputStream in=file.openRead();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buffer=new byte[1024];int n;
            while((n=in.read(buffer))!=-1){if(bytes.size()+n>16384)throw new IOException("Invalid output reservation");bytes.write(buffer,0,n);}
            JSONObject state=new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
            Uri uri=Uri.parse(state.getString("uri"));String tree=state.getString("tree");
            if(state.getLong("id")!=id||!"content".equals(uri.getScheme())||state.getString("name").isEmpty())throw new IOException(T.s(R.string.cleanup_unavailable));
            if(tree.isEmpty()){
                if(!"media".equals(uri.getAuthority()))throw new IOException(T.s(R.string.cleanup_unavailable));
            }else{
                Uri parent=Uri.parse(tree);
                if(!"content".equals(parent.getScheme())||!DocumentsContract.isTreeUri(parent)||!java.util.Objects.equals(parent.getAuthority(),uri.getAuthority()))throw new IOException(T.s(R.string.cleanup_unavailable));
                if(DocumentsContract.isTreeUri(uri)&&!DocumentsContract.getTreeDocumentId(parent).equals(DocumentsContract.getTreeDocumentId(uri)))throw new IOException(T.s(R.string.cleanup_unavailable));
            }
            return state;
        }catch(org.json.JSONException invalid){throw new IOException("Invalid output reservation",invalid);}
    }
    static Uri acquire(Context c,Store.Item item)throws IOException {
        synchronized(lock(item.id)) {
        cleanupDeferred(c,item.id);
        String name=Names.fileName(item.title);JSONObject state=read(c,item.id);
        if(state!=null){
            if(item.tree.equals(state.optString("tree"))&&name.equals(state.optString("name")))return Uri.parse(state.optString("uri"));
            try{discard(c,item);}catch(IOException unavailable){
                // A lost grant must not prevent rescuing the complete PDF elsewhere.
                // Retain ownership of the old partial output for later authorized cleanup.
                File current=journal(c,item.id).getBaseFile();
                File deferred=new File(current.getParentFile(),item.id+".abandoned-"+java.util.UUID.randomUUID()+".json");
                if(!current.renameTo(deferred))throw unavailable;
                journal(c,item.id).delete();
            }
        }
        Uri uri=null;FileOutputStream out=null;AtomicFile file=journal(c,item.id);
        try{
            if(!item.tree.isEmpty()){
                Uri tree=Uri.parse(item.tree);
                Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
                uri=DocumentsContract.createDocument(c.getContentResolver(),parent,"application/pdf",name);
            }else{
                ContentValues values=new ContentValues();values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
                values.put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Magazine Library");
                values.put(MediaStore.MediaColumns.IS_PENDING,1);
                uri=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
            }
            if(uri==null)throw new IOException(T.s(R.string.error_create_file));
            byte[] data=new JSONObject().put("id",item.id).put("uri",uri.toString()).put("tree",item.tree).put("name",name).toString().getBytes(StandardCharsets.UTF_8);
            out=file.startWrite();out.write(data);file.finishWrite(out);out=null;
            return uri;
        }catch(Exception error){
            if(out!=null)file.failWrite(out);
            if(uri!=null)try{Files.deleteOutput(c,uri);}catch(IOException ignored){}
            throw error instanceof IOException io?io:new IOException(error);
        }
    
        }
    }
    /** Never removes an output that has already become this book's committed PDF. */
    static void discard(Context c,Store.Item item)throws IOException {
        synchronized(lock(item.id)) {
        cleanupDeferred(c,item.id);
        JSONObject state=read(c,item.id);if(state==null)return;
        Uri uri=Uri.parse(state.optString("uri"));
        if(!Store.READY.equals(item.status)||!uri.toString().equals(item.uri)){
            try{Files.deleteOutput(c,uri);}catch(IOException failure){
                Throwable reason=failure;while(reason!=null&&!(reason instanceof FileNotFoundException))reason=reason.getCause();
                if(reason==null)throw failure;
            }
        }
        journal(c,item.id).delete();
    
        }
    }
    static void committed(Context c,long id,Uri uri) {
        synchronized(lock(id)) {
        try{JSONObject state=read(c,id);if(state!=null&&uri.toString().equals(state.optString("uri")))journal(c,id).delete();}
        catch(IOException ignored){/* A committed book remains readable if private cleanup needs another attempt. */}
        cleanupDeferred(c,id);
    
        }
    }
    private static void cleanupDeferred(Context c,long id) {
        File[] files=Files.part(c,id).getParentFile().listFiles((dir,name)->name.startsWith(id+".abandoned-")&&name.endsWith(".json"));
        if(files==null)return;int count=0;
        for(File file:files){
            if(count++>=32)break;
            try{
                JSONObject state=read(new AtomicFile(file),id);if(state==null)continue;
                Uri uri=Uri.parse(state.getString("uri"));
                if(referenced(c,uri.toString())){new AtomicFile(file).delete();continue;}
                if(c.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)continue;
                try{Files.deleteOutput(c,uri);}catch(IOException missing){Throwable cause=missing;while(cause!=null&&!(cause instanceof FileNotFoundException))cause=cause.getCause();if(cause==null)throw missing;}
                new AtomicFile(file).delete();
            }catch(Exception ignored){/* Keep the private ownership record until the old destination is available. */}
        }
    }

    static final class Deferred {
        final String token,name,tree,uri;final long id;final boolean valid,writable,referenced;
        Deferred(String token,long id,JSONObject state,Context c){
            this.token=token;this.id=id;valid=state!=null;name=valid?state.optString("name",""):"";
            tree=valid?state.optString("tree",""):"";uri=valid?state.optString("uri",""):"";
            writable=valid&&(tree.isEmpty()||c.checkUriPermission(Uri.parse(uri),android.os.Process.myPid(),android.os.Process.myUid(),android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED);
            referenced=valid&&PendingSave.referenced(c,uri);
        }
    }
    enum Cleanup { REMOVED, PRESERVED, GONE }
    private static boolean referenced(Context c,String uri){
        if(uri.isEmpty())return false;
        try(android.database.Cursor cursor=Store.get(c).getReadableDatabase().query("items",new String[]{"id"},"uri=?",new String[]{uri},null,null,null,"1")){return cursor.moveToFirst();}
    }
    private static File deferredFile(Context c,String token)throws IOException{
        if(token==null||!token.matches("[1-9][0-9]*\\.abandoned-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.json"))throw new IOException(T.s(R.string.cleanup_unavailable));
        return new File(new File(c.getFilesDir(),"transfers"),token);
    }
    static java.util.List<Deferred> deferred(Context c){
        java.util.ArrayList<Deferred> result=new java.util.ArrayList<>();File dir=new File(c.getFilesDir(),"transfers");File[] files=dir.listFiles((d,n)->n.contains(".abandoned-")&&n.endsWith(".json"));if(files==null)return result;
        java.util.Arrays.sort(files,java.util.Comparator.comparing(File::getName));
        for(File file:files)try{deferredFile(c,file.getName());long id=Long.parseLong(file.getName().substring(0,file.getName().indexOf('.')));JSONObject state;
            try{state=read(new AtomicFile(file),id);}catch(IOException invalid){state=null;}
            if(state!=null||file.exists())result.add(new Deferred(file.getName(),id,state,c));
        }catch(Exception invalid){/* Unknown files are never accepted as cleanup targets. */}
        return result;
    }
    static Cleanup cleanup(Context c,String token,boolean forget)throws IOException{
        File file=deferredFile(c,token);long id;
        try{id=Long.parseLong(token.substring(0,token.indexOf('.')));}catch(NumberFormatException invalid){throw new IOException(T.s(R.string.cleanup_unavailable));}
        synchronized(lock(id)){
            if(!file.exists())return Cleanup.GONE;
            if(forget){new AtomicFile(file).delete();return Cleanup.PRESERVED;}
            JSONObject state=read(new AtomicFile(file),id);if(state==null)return Cleanup.GONE;
            String uri=state.optString("uri");
            if(referenced(c,uri)){new AtomicFile(file).delete();return Cleanup.PRESERVED;}
            try{Files.deleteOutput(c,Uri.parse(uri));}catch(IOException failure){Throwable reason=failure;while(reason!=null&&!(reason instanceof FileNotFoundException))reason=reason.getCause();if(reason==null)throw failure;}
            new AtomicFile(file).delete();return Cleanup.REMOVED;
        }
    }
    static boolean usesTree(Context c,String tree){
        if(tree.isEmpty())return true;
        if(tree.equals(c.getSharedPreferences("settings",0).getString("tree","")))return true;
        for(Store.Item item:Store.get(c).all())if(tree.equals(item.tree)||item.uri.startsWith(tree+"/"))return true;
        for(Deferred entry:deferred(c))if(tree.equals(entry.tree))return true;
        return false;
    }

}
