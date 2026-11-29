package com.magazinelibrary.app;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Test-APK-only SAF backend in a process independent of the real app's lifetime. */
public final class SlowStorageProvider extends DocumentsProvider {
    static final String AUTHORITY="com.magazinelibrary.app.test.storage", ROOT="r17-root";
    static final Uri BASE=Uri.parse("content://"+AUTHORITY);
    static final Uri TREE=DocumentsContract.buildTreeDocumentUri(AUTHORITY,ROOT);
    private final AtomicInteger active=new AtomicInteger();
    private final AtomicInteger readers=new AtomicInteger();
    private volatile boolean slowRead, unknownReadSize;
    private volatile int delay=35;
    private volatile long expected;
    private File directory;
    @Override public boolean onCreate(){directory=new File(getContext().getFilesDir(),"owned-r17-storage");directory.mkdirs();try{File f=new File(directory,"config");if(f.exists()){JSONObject c=new JSONObject(read(f));expected=c.getLong("expected");delay=c.getInt("delay");}}catch(Exception e){throw new IllegalStateException(e);}return true;}
    private static String read(File file)throws IOException{StringBuilder out=new StringBuilder();try(Reader in=new FileReader(file)){char[] b=new char[4096];int n;while((n=in.read(b))!=-1)out.append(b,0,n);}return out.toString();}
    private File file(String id)throws FileNotFoundException{if(!id.matches("r17-[0-9]+"))throw new FileNotFoundException("Not an owned document");return new File(directory,id+".pdf");}
    private File meta(String id)throws FileNotFoundException{return new File(directory,file(id).getName()+".name");}
    private List<String> documents(){String[] names=directory.list((d,n)->n.matches("r17-[0-9]+\\.pdf"));ArrayList<String> ids=new ArrayList<>();if(names!=null)for(String n:names)ids.add(n.substring(0,n.length()-4));Collections.sort(ids);return ids;}
    private void event(String action,String id)throws IOException{synchronized(this){try(FileWriter out=new FileWriter(new File(directory,"events"),true)){out.write(action+" "+id+"\n");}}}
    private void checkFixtureCaller(){int uid=Binder.getCallingUid();try{int app=getContext().getPackageManager().getApplicationInfo("com.magazinelibrary.app",0).uid;if(uid!=app&&uid!=android.os.Process.myUid()&&uid!=2000&&uid!=0)throw new SecurityException("Fixture caller required");}catch(android.content.pm.PackageManager.NameNotFoundException e){throw new SecurityException(e);}}
    @Override public Bundle call(String method,String arg,Bundle extras){
        if(!method.startsWith("fixture"))return super.call(method,arg,extras);
        checkFixtureCaller();Bundle out=new Bundle();
        try{
            if("fixtureGrant".equals(method)){
                if(!"r17".equals(arg)||extras==null)throw new IOException("Fixture identity missing");
                expected=extras.getLong("expected");if(expected<524288||expected>16777216)throw new IOException("Fixture length outside bounds");delay=35;
                try(FileWriter writer=new FileWriter(new File(directory,"config"))){writer.write(new JSONObject().put("expected",expected).put("delay",delay).toString());}
                getContext().grantUriPermission("com.magazinelibrary.app",TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            } else if("fixtureRecoverySeed".equals(method)){
                if(!documents().isEmpty())throw new IOException("Owned provider must be empty");
                android.graphics.Bitmap noise=android.graphics.Bitmap.createBitmap(768,768,android.graphics.Bitmap.Config.ARGB_8888);int[] pixels=new int[768*768];Random random=new Random(20);for(int n=0;n<pixels.length;n++)pixels[n]=0xff000000|random.nextInt(0x1000000);noise.setPixels(pixels,0,768,0,0,768,768);
                android.graphics.pdf.PdfDocument pdf=new android.graphics.pdf.PdfDocument();try{for(int n=0;n<3;n++){android.graphics.pdf.PdfDocument.Page page=pdf.startPage(new android.graphics.pdf.PdfDocument.PageInfo.Builder(600,840,n+1).create());android.graphics.Canvas canvas=page.getCanvas();canvas.drawColor(0xfff6f4eb);android.graphics.Paint paint=new android.graphics.Paint(3);paint.setColor(0xff14675d);paint.setTextSize(32);canvas.drawText("RECOVERY ATLAS / "+(n+1),30,80,paint);canvas.drawBitmap(noise,null,new android.graphics.Rect(30,180,570,720),paint);pdf.finishPage(page);}try(OutputStream target=new FileOutputStream(file("r17-1"))){pdf.writeTo(target);}}finally{pdf.close();noise.recycle();}
                try(FileWriter name=new FileWriter(meta("r17-1"))){name.write("R20 Replacement Sample.pdf");}slowRead=true;
            } else if("fixtureSlowRead".equals(method)){slowRead=true;
            } else if("fixtureGrantRecoveryDocument".equals(method)){
                getContext().grantUriPermission("com.magazinelibrary.app",DocumentsContract.buildDocumentUri(AUTHORITY,"r17-1"),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            } else if("fixtureFastRead".equals(method)){slowRead=false;
            } else if("fixtureUnknownReadSize".equals(method)){unknownReadSize=true;
            } else if("fixtureKnownReadSize".equals(method)){unknownReadSize=false;
            } else if("fixtureFast".equals(method)){delay=0;
            } else if("fixtureRevoke".equals(method)){
                getContext().revokeUriPermission(TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } else if("fixtureCleanup".equals(method)){
                if(active.get()!=0||readers.get()!=0)throw new IOException("Owned stream still active");
                for(String id:documents())deleteDocument(id);
                getContext().revokeUriPermission(TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                unknownReadSize=false;
            } else if(!"fixtureSnapshot".equals(method))throw new IOException("Unknown fixture command");
            JSONArray docs=new JSONArray();for(String id:documents()){
                File f=file(id);JSONObject doc=new JSONObject().put("id",id).put("name",read(meta(id))).put("bytes",f.length());
                if(active.get()==0){MessageDigest sha=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)sha.update(b,0,n);}StringBuilder h=new StringBuilder();for(byte v:sha.digest())h.append(String.format(Locale.ROOT,"%02x",v&255));doc.put("sha256",h.toString());}docs.put(doc);
            }
            File events=new File(directory,"events");out.putString("report",new JSONObject().put("success",true).put("providerPid",android.os.Process.myPid()).put("activeWriters",active.get()).put("activeReaders",readers.get()).put("slowRead",slowRead).put("expectedBytes",expected).put("documents",docs).put("events",events.exists()?read(events):"").toString());return out;
        }catch(Exception e){out.putString("error",e.toString());return out;}
    }
    private static final String[] DOC_COLUMNS={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_FLAGS,DocumentsContract.Document.COLUMN_SIZE};
    private void row(MatrixCursor cursor,String id)throws FileNotFoundException{
        boolean root=ROOT.equals(id);try{String name=root?"R17 owned storage fixture":read(meta(id));MatrixCursor.RowBuilder row=cursor.newRow();for(String col:cursor.getColumnNames())row.add(col,switch(col){case DocumentsContract.Document.COLUMN_DOCUMENT_ID->id;case DocumentsContract.Document.COLUMN_DISPLAY_NAME->name;case DocumentsContract.Document.COLUMN_MIME_TYPE->root?DocumentsContract.Document.MIME_TYPE_DIR:"application/pdf";case DocumentsContract.Document.COLUMN_FLAGS->root?DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE:DocumentsContract.Document.FLAG_SUPPORTS_WRITE|DocumentsContract.Document.FLAG_SUPPORTS_DELETE;case DocumentsContract.Document.COLUMN_SIZE->{if(root)yield 0L;yield unknownReadSize?null:Long.valueOf(file(id).length());}default->null;});}catch(IOException e){throw new FileNotFoundException(e.toString());}
    }
    @Override public Cursor queryRoots(String[] projection){String[] columns=projection==null?new String[]{DocumentsContract.Root.COLUMN_ROOT_ID,DocumentsContract.Root.COLUMN_DOCUMENT_ID,DocumentsContract.Root.COLUMN_TITLE,DocumentsContract.Root.COLUMN_FLAGS}:projection;MatrixCursor cursor=new MatrixCursor(columns);MatrixCursor.RowBuilder row=cursor.newRow();for(String c:columns)row.add(c,switch(c){case DocumentsContract.Root.COLUMN_ROOT_ID,DocumentsContract.Root.COLUMN_DOCUMENT_ID->ROOT;case DocumentsContract.Root.COLUMN_TITLE->"R17 owned storage fixture";case DocumentsContract.Root.COLUMN_FLAGS->DocumentsContract.Root.FLAG_SUPPORTS_CREATE|DocumentsContract.Root.FLAG_LOCAL_ONLY|DocumentsContract.Root.FLAG_SUPPORTS_IS_CHILD;default->null;});return cursor;}
    @Override public Cursor queryDocument(String id,String[] projection)throws FileNotFoundException{MatrixCursor c=new MatrixCursor(projection==null?DOC_COLUMNS:projection);row(c,id);return c;}
    @Override public Cursor queryChildDocuments(String parent,String[] projection,String sort)throws FileNotFoundException{if(!ROOT.equals(parent))throw new FileNotFoundException();MatrixCursor c=new MatrixCursor(projection==null?DOC_COLUMNS:projection);for(String id:documents())row(c,id);return c;}
    @Override public boolean isChildDocument(String parent,String id){return ROOT.equals(parent)&&documents().contains(id);}
    @Override public synchronized String createDocument(String parent,String mime,String name)throws FileNotFoundException{if(!ROOT.equals(parent)||!"application/pdf".equals(mime)||!name.startsWith("R17 Storage Atlas"))throw new FileNotFoundException("Not an owned fixture");try{int n=1;while(file("r17-"+n).exists())n++;String id="r17-"+n;if(!file(id).createNewFile())throw new IOException("Already exists");try(FileWriter out=new FileWriter(meta(id))){out.write(name);}event("create",id);return id;}catch(IOException e){throw new FileNotFoundException(e.toString());}}
    @Override public void deleteDocument(String id)throws FileNotFoundException{File f=file(id);if(!f.exists())throw new FileNotFoundException();if(!f.delete())throw new FileNotFoundException("Delete failed");meta(id).delete();try{event("delete",id);}catch(IOException e){throw new FileNotFoundException(e.toString());}}
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException{
        File target=file(id);if(!target.exists())throw new FileNotFoundException();if("r".equals(mode)){
            if(!slowRead)return ParcelFileDescriptor.open(target,ParcelFileDescriptor.MODE_READ_ONLY);
            try{ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createReliablePipe();readers.incrementAndGet();event("read",id);new Thread(()->{try(InputStream in=new FileInputStream(target);OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])){byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1){out.write(buffer,0,n);out.flush();if(slowRead)Thread.sleep(35);}}catch(Exception ignored){}finally{readers.decrementAndGet();}},"owned-slow-reader").start();return pipe[0];}catch(IOException error){throw new FileNotFoundException(error.toString());}
        }
        try{
            ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createReliablePipe();FileOutputStream output=new FileOutputStream(target,false);active.incrementAndGet();event("write",id);
            new Thread(()->{try(InputStream input=new ParcelFileDescriptor.AutoCloseInputStream(pipe[0]);OutputStream out=output){byte[] buffer=new byte[4096];int n;while((n=input.read(buffer))!=-1){out.write(buffer,0,n);out.flush();if(delay>0)Thread.sleep(delay);}}catch(Exception ignored){}finally{active.decrementAndGet();}},"owned-slow-provider").start();return pipe[1];
        }catch(IOException e){throw new FileNotFoundException(e.toString());}
    }
}
