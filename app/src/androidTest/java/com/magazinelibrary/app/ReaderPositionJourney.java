package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.*;
import android.view.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;

/** Real PDF touches and Activity lifetimes; all content is owned by this journey. */
final class ReaderPositionJourney {
    private final Instrumentation test;
    private final MainActivity host;
    private final Bundle args;
    private final JSONObject report;
    private final File output;
    private ReaderActivity reader;
    private Store.Item owned;
    private File file;
    ReaderPositionJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){
        this.test=test;this.host=host;this.args=args;this.report=report;
        output=new File(host.getExternalFilesDir(null),"reader-position-"+args.getString("phase","candidate"));output.mkdirs();
    }
    private void main(Runnable run){test.runOnMainSync(run);}
    private void check(boolean pass,String why){if(!pass)throw new AssertionError(why);}
    private Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private View viewport(){return (View)field(reader,reader.isContinuous()?"continuousView":"pageView");}
    private void settled()throws Exception{
        for(int n=0;n<120;n++){
            boolean[] ready={false};main(()->ready[0]=reader!=null&&!reader.isDestroyed()&&reader.hasWindowFocus()&&(int)field(reader,"pages")==8
                    &&viewport().getWidth()>0&&(reader.isContinuous()?((Map<?,?>)field(viewport(),"cache")).containsKey(reader.currentPage()):field(viewport(),"bitmap")!=null));
            if(ready[0]){Thread.sleep(150);test.waitForIdleSync();return;}Thread.sleep(60);
        }throw new AssertionError("Reader did not render the owned page");
    }
    private void open()throws Exception{reader=(ReaderActivity)test.startActivitySync(new Intent(host,ReaderActivity.class).putExtra("id",owned.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));settled();}
    private void openDuringLoading()throws Exception{
        boolean[] chosen={false};Application app=(Application)host.getApplication();
        Application.ActivityLifecycleCallbacks callback=new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){}public void onActivityStarted(Activity a){}public void onActivityResumed(Activity a){}public void onActivityPaused(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}public void onActivityDestroyed(Activity a){}
            public void onActivityPostCreated(Activity a,Bundle b){if(a instanceof ReaderActivity opening){check((int)field(opening,"pages")==0,"Mode injection was not before readiness");opening.setMode(true);check(((View)field(opening,"pageState")).getVisibility()==View.VISIBLE,"Early mode choice hid loading feedback");opening.setMode(false);chosen[0]=true;}}
        };
        main(()->app.registerActivityLifecycleCallbacks(callback));try{open();check(chosen[0],"Loading-time mode choice not exercised");report.put("loadingTimeModeChoiceStillRenders",true);report.put("loadingTimeFeedbackRetained",true);}finally{main(()->app.unregisterActivityLifecycleCallbacks(callback));}
    }
    private void recreate(boolean rotate)throws Exception{
        ReaderActivity old=reader;Instrumentation.ActivityMonitor monitor=test.addMonitor(ReaderActivity.class.getName(),null,false);
        main(()->{if(rotate)old.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);else old.recreate();});
        reader=(ReaderActivity)monitor.waitForActivityWithTimeout(8000);test.removeMonitor(monitor);check(reader!=null&&reader!=old,"Reader Activity was not recreated");settled();
    }
    private void rotate(int orientation)throws Exception{
        ReaderActivity old=reader;Instrumentation.ActivityMonitor monitor=test.addMonitor(ReaderActivity.class.getName(),null,false);
        main(()->old.setRequestedOrientation(orientation));reader=(ReaderActivity)monitor.waitForActivityWithTimeout(8000);test.removeMonitor(monitor);
        check(reader!=null&&reader!=old,"Rotation did not recreate the reader");settled();
    }
    private void touch(long down,int action,float x,float y)throws Exception{
        MotionEvent.PointerProperties pointer=new MotionEvent.PointerProperties();pointer.id=0;pointer.toolType=MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords point=new MotionEvent.PointerCoords();point.x=x;point.y=y;point.pressure=1;point.size=1;
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,1,new MotionEvent.PointerProperties[]{pointer},new MotionEvent.PointerCoords[]{point},0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try{check(test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).injectInputEvent(e,true),"PDF finger input failed");}finally{e.recycle();}
    }
    private Rect bounds(){Rect r=new Rect();main(()->{check(viewport().getGlobalVisibleRect(r),"PDF viewport hidden");});return r;}
    private void zoomAndPan()throws Exception{
        Rect r=bounds();
        for(int n=0;n<2;n++){long down=SystemClock.uptimeMillis();touch(down,MotionEvent.ACTION_DOWN,r.exactCenterX(),r.exactCenterY());Thread.sleep(45);touch(down,MotionEvent.ACTION_UP,r.exactCenterX(),r.exactCenterY());Thread.sleep(70);}
        Thread.sleep(250);long down=SystemClock.uptimeMillis();
        for(int n=0;n<=14;n++){float f=n/14f;touch(down,n==0?MotionEvent.ACTION_DOWN:n==14?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE,r.left+r.width()*(.65f-.15f*f),r.top+r.height()*(.7f-.18f*f));Thread.sleep(28);}
        Thread.sleep(850);settled();check(snapshot().getDouble("zoom")>1.5,"Actual PDF double-tap did not zoom");
    }
    private JSONObject snapshot()throws Exception{
        JSONObject[] value={null};main(()->{try{
            View v=viewport();float zoom=(float)field(v,"zoom"),w,h,x,y;
            if(reader.isContinuous()){
                w=(v.getWidth()-Ui.dp(reader,12))*zoom;h=w*((float[])field(v,"aspects"))[reader.currentPage()];
                x=.5f-(float)field(v,"pan")/w;y=((float)field(v,"position")+v.getHeight()/2f-((float[])field(v,"offsets"))[reader.currentPage()]*zoom)/h;
            }else{
                Bitmap bitmap=(Bitmap)field(v,"bitmap");float fit=Math.min((v.getWidth()-16f)/bitmap.getWidth(),(v.getHeight()-16f)/bitmap.getHeight());w=bitmap.getWidth()*fit*zoom;h=bitmap.getHeight()*fit*zoom;
                x=.5f-(float)field(v,"dx")/w;y=.5f-(float)field(v,"dy")/h;
            }
            value[0]=new JSONObject().put("page",reader.currentPage()).put("zoom",zoom).put("x",x).put("y",y).put("width",v.getWidth()).put("height",v.getHeight()).put("paperWidth",w).put("paperHeight",h);
        }catch(Exception e){throw new RuntimeException(e);}});return value[0];
    }
    private void same(JSONObject before,JSONObject after,String why)throws Exception{
        check(before.getInt("page")==after.getInt("page"),why+": page changed");
        check(Math.abs(before.getDouble("zoom")-after.getDouble("zoom"))<.025,why+": zoom changed");
        double expectedX=before.getDouble("x"),expectedY=before.getDouble("y");
        if(!reader.isContinuous()){
            double rx=Math.max(0,(1-after.getDouble("width")/after.getDouble("paperWidth"))/2),ry=Math.max(0,(1-after.getDouble("height")/after.getDouble("paperHeight"))/2);
            expectedX=Math.max(.5-rx,Math.min(.5+rx,expectedX));expectedY=Math.max(.5-ry,Math.min(.5+ry,expectedY));
        }
        check(Math.abs(expectedX-after.getDouble("x"))<.015&&Math.abs(expectedY-after.getDouble("y"))<.015,why+": PDF content point changed");
    }
    private void capture(String name)throws Exception{
        Thread.sleep(650);Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"Screenshot missing");
        try(FileOutputStream stream=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}finally{bitmap.recycle();}
    }
    private void fixture(Store store)throws Exception{
        owned=store.add("","","Reading Atlas – October 2026 · position fixture","","");file=new File(host.getCacheDir(),"reader-position-owned-"+owned.id+".pdf");
        PdfDocument doc=new PdfDocument();try{for(int n=0;n<8;n++){
            PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(600,1100,n+1).create());Canvas c=page.getCanvas();c.drawColor(Ui.BG);Paint p=new Paint(3);p.setColor(Ui.GREEN);p.setTextSize(36);c.drawText("READING ATLAS",30,75,p);p.setTextSize(20);c.drawText("PAGE "+(n+1)+" / FOLLOW THE SAME LINE",30,110,p);
            for(int row=0;row<18;row++){int y=160+row*48;p.setColor(row%2==0?0xffd9e8df:0xffefe2c8);c.drawRect(25,y-25,575,y+15,p);p.setColor(Ui.INK);p.setTextSize(17);c.drawText("A personal space for reading.",35,y,p);c.drawText(String.format(Locale.ROOT,"LINE %02d",row+1),465,y,p);}
            doc.finishPage(page);
        }try(FileOutputStream stream=new FileOutputStream(file)){doc.writeTo(stream);}}finally{doc.close();}
        ContentValues v=new ContentValues();v.put("uri",Uri.fromFile(file).toString());v.put("status",Store.READY);v.put("pages",8);v.put("page",2);v.put("done",file.length());v.put("total",file.length());store.update(owned.id,v);owned=store.item(owned.id);
    }
    void run()throws Exception{
        Store store=Store.get(host);Set<Long> original=new HashSet<>();for(Store.Item item:store.all())original.add(item.id);
        SharedPreferences prefs=host.getSharedPreferences("settings",0);String oldMode=prefs.getString("readerMode",null);boolean candidate=args.getString("phase","candidate").startsWith("candidate");
        try{
            fixture(store);
            for(boolean scrolling:new boolean[]{false,true}){
                prefs.edit().putString("readerMode",scrolling?"continuous":"single").remove("readerViewport."+owned.id).commit();if(candidate&&!scrolling)openDuringLoading();else open();main(()->reader.goToPage(2));settled();zoomAndPan();JSONObject before=snapshot();capture(scrolling?"continuous-before":"single-before");recreate(false);JSONObject after=snapshot();capture(scrolling?"continuous-recreated":"single-recreated");
                report.put(scrolling?"continuousRecreation":"singleRecreation",new JSONObject().put("before",before).put("after",after));
                if(candidate){same(before,after,"Activity recreation");ReaderActivity closing=reader;main(closing::finish);for(int n=0;n<60&&!closing.isDestroyed();n++)Thread.sleep(50);reader=null;open();same(after,snapshot(),"Closing and reopening book");report.put(scrolling?"continuousReopenKeepsContent":"singleReopenKeepsContent",true);}
                ReaderActivity closing=reader;main(closing::finish);for(int n=0;n<60&&!closing.isDestroyed();n++)Thread.sleep(50);reader=null;
            }
            if(candidate){
                prefs.edit().putString("readerMode","single").remove("readerViewport."+owned.id).commit();open();main(()->reader.goToPage(2));settled();zoomAndPan();JSONObject single=snapshot();main(()->reader.setMode(true));settled();same(single,snapshot(),"Changing to continuous");main(()->reader.setMode(false));settled();same(single,snapshot(),"Changing back to single");report.put("modeChangesKeepPageZoomAndContent",true);
                JSONObject singlePortrait=snapshot();rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);same(singlePortrait,snapshot(),"Rotating single reader within page bounds");JSONObject singleLandscape=snapshot();capture("single-landscape");rotate(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);same(singleLandscape,snapshot(),"Returning single reader to portrait");report.put("singleRotationKeepsContentWithinPageBounds",true);
                main(()->reader.setMode(true));settled();JSONObject portrait=snapshot();recreate(true);same(portrait,snapshot(),"Rotating continuous reader");report.put("continuousRotationKeepsContent",true);capture("continuous-landscape");
            }
            report.put("touchInput","Real injected finger double-tap and drag on owned PDF");report.put("originalRecordCount",original.size());
        }finally{
            if(reader!=null){ReaderActivity closing=reader;main(closing::finish);for(int n=0;n<60&&!closing.isDestroyed();n++)Thread.sleep(50);reader=null;}
            if(owned!=null){Files.remove(host,owned,false);prefs.edit().remove("readerViewport."+owned.id).commit();}if(file!=null)file.delete();
            SharedPreferences.Editor edit=prefs.edit();if(oldMode==null)edit.remove("readerMode");else edit.putString("readerMode",oldMode);edit.commit();
            Set<Long> remaining=new HashSet<>();for(Store.Item item:store.all())remaining.add(item.id);check(remaining.equals(original),"Existing book membership changed");report.put("ownedPdfAndRecordRemoved",(owned==null||store.item(owned.id)==null)&&(file==null||!file.exists()));
        }
    }
}
