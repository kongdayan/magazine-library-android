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

/** Owns only the PDF/row declared in its private journal; never launches an Activity. */
final class ReaderProcessFixture {
    private static String hex(byte[] data){StringBuilder text=new StringBuilder();for(byte b:data)text.append(String.format(Locale.ROOT,"%02x",b&255));return text.toString();}
    private static String sha(File file)throws Exception{MessageDigest hash=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)hash.update(buffer,0,n);}return hex(hash.digest());}
    private static String rows(Store store,long exclude)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(Cursor cursor=store.getReadableDatabase().query("items",null,exclude<0?null:"id!=?",exclude<0?null:new String[]{String.valueOf(exclude)},null,null,"id")){
            while(cursor.moveToNext())for(int n=0;n<cursor.getColumnCount();n++)hash.update((cursor.getColumnName(n)+":"+(cursor.isNull(n)?"<null>":cursor.getString(n))+"\n").getBytes(StandardCharsets.UTF_8));
        }return hex(hash.digest());
    }
    static JSONObject run(Context context,Bundle args)throws Exception{
        String id=args.getString("fixtureId","");if(!id.matches("[a-z0-9-]{1,64}"))throw new IOException("Invalid fixture id");
        File journal=new File(context.getFilesDir(),"verification-reader-"+id+".json");File pdf=new File(context.getFilesDir(),"verification-reader-"+id+".pdf");Store store=Store.get(context);
        if("readerFixtureCreate".equals(args.getString("mode"))){
            if(journal.exists()||pdf.exists())throw new IOException("Owned fixture already exists");
            String original=rows(store,-1);String title="R16 Reader Atlas – October 2026";
            PdfDocument document=new PdfDocument();try{for(int page=0;page<8;page++){
                PdfDocument.Page output=document.startPage(new PdfDocument.PageInfo.Builder(600,1100,page+1).create());Canvas canvas=output.getCanvas();canvas.drawColor(Ui.BG);Paint paint=new Paint(3);paint.setColor(Ui.GREEN);paint.setTextSize(36);canvas.drawText("READING ATLAS",30,75,paint);paint.setTextSize(20);canvas.drawText("PAGE "+(page+1)+" / PROCESS RECOVERY",30,110,paint);
                for(int line=0;line<18;line++){int y=160+line*48;paint.setColor(line%2==0?0xffd9e8df:0xffefe2c8);canvas.drawRect(25,y-25,575,y+15,paint);paint.setColor(Ui.INK);paint.setTextSize(17);canvas.drawText("A personal space for reading.",35,y,paint);canvas.drawText(String.format(Locale.ROOT,"LINE %02d",line+1),465,y,paint);}document.finishPage(output);
            }try(OutputStream out=new FileOutputStream(pdf)){document.writeTo(out);}}finally{document.close();}
            long book=store.add("","",title,"","").id;ContentValues values=new ContentValues();values.put("uri",Uri.fromFile(pdf).toString());values.put("status",Store.READY);values.put("pages",8);values.put("page",2);values.put("done",pdf.length());values.put("total",pdf.length());store.update(book,values);
            JSONObject owner=new JSONObject().put("fixtureId",id).put("bookId",book).put("title",title).put("uri",Uri.fromFile(pdf).toString()).put("bytes",pdf.length()).put("pdfSha256",sha(pdf)).put("originalRecordsSha256",original);
            try(FileWriter out=new FileWriter(journal)){out.write(owner.toString());}
            return owner.put("success",true).put("noActivityLaunched",true);
        }
        if(!journal.exists())throw new IOException("Owned fixture journal absent");StringBuilder source=new StringBuilder();try(Reader in=new FileReader(journal)){char[] buffer=new char[4096];int count;while((count=in.read(buffer))!=-1)source.append(buffer,0,count);}JSONObject owner=new JSONObject(source.toString());long book=owner.getLong("bookId");Store.Item item=store.item(book);
        if(item==null||!owner.getString("title").equals(item.title)||!owner.getString("uri").equals(item.uri)||!Store.READY.equals(item.status)||!rows(store,book).equals(owner.getString("originalRecordsSha256")))throw new IOException("Ownership or original records changed; fixture retained");
        if(!pdf.exists()||!sha(pdf).equals(owner.getString("pdfSha256")))throw new IOException("Owned PDF changed; retained for review");
        if("readerFixtureReset".equals(args.getString("mode"))){ContentValues reset=new ContentValues();reset.put("page",2);store.update(book,reset);context.getSharedPreferences("settings",0).edit().remove("readerViewport."+book).commit();return owner.put("success",true).put("onlyOwnedProgressReset",true).put("noActivityLaunched",true);}
        if(!"readerFixtureCleanup".equals(args.getString("mode")))throw new IOException("Unknown fixture operation");
        Files.remove(context,item,false);context.getSharedPreferences("settings",0).edit().remove("readerViewport."+book).commit();
        if(!pdf.delete()||!journal.delete())throw new IOException("Fixture cleanup did not complete");
        if(!rows(store,-1).equals(owner.getString("originalRecordsSha256")))throw new IOException("Original records differ after cleanup");
        return new JSONObject().put("success",true).put("fixtureId",id).put("ownedRecordAndPdfRemoved",true).put("originalRecordsUnchanged",true).put("ownedPdfBytesUnchanged",true).put("noActivityLaunched",true);
    }
}
