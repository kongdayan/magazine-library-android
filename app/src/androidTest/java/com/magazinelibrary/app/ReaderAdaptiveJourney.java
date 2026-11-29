package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Owned PDF, real reader windows and recreation; never changes existing user books. */
final class ReaderAdaptiveJourney {
    private final Instrumentation test;
    private final MainActivity host;
    private final Bundle args;
    private final JSONObject report;
    private final File output;
    private final AtomicReference<ReaderActivity> resumed=new AtomicReference<>();
    private final UiAutomation automation;
    private ReaderActivity reader;
    private Store.Item owned;
    private File file;
    ReaderAdaptiveJourney(Instrumentation test, MainActivity host, Bundle args, JSONObject report){
        this.test=test;this.host=host;this.args=args;this.report=report;
        output=new File(host.getExternalFilesDir(null),"reader-adaptive-"+args.getString("phase","normal"));output.mkdirs();
        automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        android.accessibilityservice.AccessibilityServiceInfo info=automation.getServiceInfo();
        info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;automation.setServiceInfo(info);
    }
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private View tag(View v,String name){if(name.equals(v.getTag()))return v;if(v instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),name);if(found!=null)return found;}return null;}
    private View tag(String name){return tag(reader.getWindow().getDecorView(),name);}
    private void click(View v){main(()->{check(v!=null&&v.isShown(),"Missing visible action");check(v.performClick(),"Action did not click");});}
    private String hash(Store store,long id)throws Exception{
        try(android.database.Cursor c=store.getReadableDatabase().query("items",null,"id=?",new String[]{""+id},null,null,null)){
            check(c.moveToFirst(),"Existing row missing");StringBuilder s=new StringBuilder();for(int n=0;n<c.getColumnCount();n++)s.append(c.getColumnName(n)).append('=').append(c.isNull(n)?"<null>":c.getString(n)).append('\n');
            return android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP);
        }
    }
    private void fixture(Store store)throws Exception{
        owned=store.add("","","Field Notes — A personal guide to design, reading and everyday exploration · October 2026","","");
        file=new File(host.getCacheDir(),"reader-adaptive-owned-"+owned.id+".pdf");PdfDocument doc=new PdfDocument();
        try{for(int n=1;n<=8;n++){
            PdfDocument.Page p=doc.startPage(new PdfDocument.PageInfo.Builder(600,840,n).create());Canvas c=p.getCanvas();c.drawColor(Ui.BG);Paint ink=new Paint(3);ink.setColor(Ui.GREEN);ink.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));ink.setTextSize(15);c.drawText("FIELD NOTES   /   OCTOBER 2026",40,50,ink);
            ink.setTextSize(48);c.drawText(n==1?"Room to read":"A slower rhythm",40,126,ink);ink.setColor(0xffc4a16b);c.drawCircle(410,290,110,ink);ink.setColor(0xff547b6d);c.drawRect(40,198,337,390,ink);ink.setColor(Ui.INK);ink.setTextSize(22);c.drawText("Ideas deserve a little breathing space.",40,446,ink);ink.setTypeface(Typeface.DEFAULT);ink.setTextSize(15);
            for(int line=0;line<10;line++)c.drawText(line%2==0?"Make a quiet place for ideas, observation and discovery.":"Return to the page, and pick up where you left off.",40,492+line*22,ink);ink.setColor(Ui.MUTED);c.drawText("PERSONAL READING COLLECTION",40,794,ink);c.drawText("0"+n,530,794,ink);doc.finishPage(p);
        }try(FileOutputStream out=new FileOutputStream(file)){doc.writeTo(out);}}finally{doc.close();}
        ContentValues v=new ContentValues();v.put("uri",Uri.fromFile(file).toString());v.put("pages",8);v.put("page",1);v.put("done",file.length());v.put("total",file.length());v.put("status",Store.READY);store.update(owned.id,v);owned=store.item(owned.id);
    }
    private void settled()throws Exception{
        for(int n=0;n<120;n++){
            ReaderActivity latest=resumed.get();boolean[] ready={false};main(()->ready[0]=latest!=null&&!latest.isDestroyed()&&latest.getWindow().getDecorView().isShown()&&(int)field(latest,"pages")==8&&((ReaderActivity.PageView)field(latest,"pageView")).getWidth()>0);
            if(ready[0]){reader=latest;test.waitForIdleSync();Thread.sleep(220);return;}Thread.sleep(70);
        }throw new AssertionError("Reader did not settle");
    }
    private void capture(String name)throws Exception{Thread.sleep(350);test.waitForIdleSync();Bitmap b=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(b!=null,"Screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}finally{b.recycle();}}
    private void layout()throws Exception{
        final JSONObject[] shape={null};main(()->{try{View viewport=(View)field(reader,"viewport");TextView label=(TextView)field(reader,"pageLabel");shape[0]=new JSONObject().put("viewportHeightDp",viewport.getHeight()/reader.getResources().getDisplayMetrics().density).put("viewportWidthDp",viewport.getWidth()/reader.getResources().getDisplayMetrics().density).put("pageLabel",label.getText()).put("pageDescription",String.valueOf(label.getContentDescription()));}catch(Exception e){throw new RuntimeException(e);}});report.put("layout",shape[0]);
    }
    private void targets(){main(()->{
        for(String name:new String[]{"readerBack","readerMode","readerPrevious","readerNext","readerPage"}){View v=tag(name);Rect r=new Rect();check(v!=null&&v.isShown()&&v.getGlobalVisibleRect(r),"Hidden reader control: "+name);check(r.width()>=Ui.dp(reader,48)&&r.height()>=Ui.dp(reader,48),"Undersized reader control: "+name);AccessibilityNodeInfo node=v.createAccessibilityNodeInfo();check(node.getContentDescription()!=null&&node.getContentDescription().length()>0,"Unlabelled reader control: "+name);}
        View viewport=(View)field(reader,"viewport");check(viewport.getHeight()>=Ui.dp(reader,100),"Reader tools consume the viewport");
        TextView page=(TextView)tag("readerPage");check(page.getLayout()!=null,"Page count not laid out");for(int n=0;n<page.getLineCount();n++)check(page.getLayout().getEllipsisCount(n)==0,"Page count truncated");
    });}
    private AlertDialog dialog(){return (AlertDialog)field(reader,"jumpDialog");}
    private EditText input(){return (EditText)tag(dialog().getWindow().getDecorView(),"readerJumpInput");}
    private int keyboardTop(){for(android.view.accessibility.AccessibilityWindowInfo w:automation.getWindows())if(w.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD){Rect r=new Rect();w.getBoundsInScreen(r);if(!r.isEmpty())return r.top;}return -1;}
    private void keyboard()throws Exception{
        EditText input=input();
        for(int n=0;n<100&&keyboardTop()<0;n++)Thread.sleep(60);
        check(keyboardTop()>=0,"Jump did not open its keyboard");Thread.sleep(300);
        Rect bounds=new Rect();main(()->{check(dialog()!=null&&dialog().isShowing(),"Jump closed before keyboard tap");check(input.getLocalVisibleRect(bounds),"Page input not visible");int[] p=new int[2];input.getLocationOnScreen(p);bounds.offset(p[0],p[1]);});
        MotionEvent.PointerProperties pointer=new MotionEvent.PointerProperties();pointer.id=0;pointer.toolType=MotionEvent.TOOL_TYPE_FINGER;MotionEvent.PointerCoords point=new MotionEvent.PointerCoords();point.x=bounds.exactCenterX();point.y=bounds.exactCenterY();point.pressure=1;point.size=1;long down=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,1,new MotionEvent.PointerProperties[]{pointer},new MotionEvent.PointerCoords[]{point},0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);try{check(automation.injectInputEvent(event,true),"Page editor finger tap failed");}finally{event.recycle();}Thread.sleep(50);}
        main(()->{check(input.hasFocus(),"Page editor not focused");host.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(input,0);});
        for(int n=0;n<100&&keyboardTop()<0;n++)Thread.sleep(60);capture("page-keyboard");check(keyboardTop()>=0,"Software keyboard missing");
        Rect visible=new Rect();main(()->{input.getLocalVisibleRect(visible);int[] p=new int[2];input.getLocationOnScreen(p);visible.offset(p[0],p[1]);});
        report.put("keyboardTop",keyboardTop());report.put("pageEditorVisibleBounds",visible.toShortString());check(visible.height()>=Ui.dp(reader,48)&&visible.bottom<=keyboardTop(),"Page editor covered by keyboard or too short");report.put("pageKeyboardActuallyShownAndInputReachable",true);
        main(()->{for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE}){View button=dialog().getButton(which);Rect r=new Rect();check(button.getLocalVisibleRect(r),"Dialog action hidden");int[] p=new int[2];button.getLocationOnScreen(p);r.offset(p[0],p[1]);check(r.height()>=Ui.dp(reader,48)&&r.width()>=Ui.dp(reader,48)&&r.bottom<=keyboardTop(),"Dialog action clipped by keyboard");}});report.put("jumpActionsReachableAboveKeyboard",true);
    }
    private void swipeAtEnd()throws Exception{
        View view=(View)field(reader,"continuousView");Rect r=new Rect();main(()->{check(view.getLocalVisibleRect(r),"Continuous PDF viewport hidden");int[] p=new int[2];view.getLocationOnScreen(p);r.offset(p[0],p[1]);});
        MotionEvent.PointerProperties pointer=new MotionEvent.PointerProperties();pointer.id=0;pointer.toolType=MotionEvent.TOOL_TYPE_FINGER;MotionEvent.PointerCoords point=new MotionEvent.PointerCoords();point.x=r.exactCenterX();point.pressure=1;point.size=1;long down=SystemClock.uptimeMillis();
        for(int n=0;n<=12;n++){point.y=r.top+r.height()*(.75f-.5f*n/12f);int action=n==0?MotionEvent.ACTION_DOWN:n==12?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,1,new MotionEvent.PointerProperties[]{pointer},new MotionEvent.PointerCoords[]{point},0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);try{check(automation.injectInputEvent(event,true),"PDF finger swipe failed");}finally{event.recycle();}Thread.sleep(20);}
        Thread.sleep(400);main(()->check(reader.currentPage()==7&&!tag("readerNext").isEnabled(),"Scrolling at the PDF end changed the last-page state"));report.put("lastPageRemainsCurrentAfterEndScroll",true);
    }
    private void page(int wanted)throws Exception{for(int n=0;n<80;n++){int[] value={-1};main(()->value[0]=reader.currentPage());if(value[0]==wanted)return;Thread.sleep(70);}throw new AssertionError("Reader page did not change to "+wanted);}
    private void renderRecovery()throws Exception{
        main(()->{reader.setMode(false);reader.goToPage(1);});Thread.sleep(350);
        android.graphics.pdf.PdfRenderer original=(android.graphics.pdf.PdfRenderer)field(reader,"pdf");
        android.graphics.pdf.PdfRenderer closed=new android.graphics.pdf.PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY));closed.close();
        Field renderer=ReaderActivity.class.getDeclaredField("pdf");renderer.setAccessible(true);
        try{main(()->{try{renderer.set(reader,closed);reader.goToPage(2);}catch(Exception e){throw new RuntimeException(e);}});
            for(int n=0;n<80;n++){boolean[] failed={false};main(()->failed[0]=tag("readerRetry").isShown());if(failed[0])break;Thread.sleep(60);}main(()->check(tag("readerRetry").isShown(),"Render failure has no retry action"));capture("page-retry");
        }finally{main(()->{try{renderer.set(reader,original);}catch(Exception e){throw new RuntimeException(e);}});}
        click(tag("readerRetry"));for(int n=0;n<80;n++){boolean[] rendered={false};main(()->rendered[0]=field(field(reader,"pageView"),"bitmap")!=null&&!tag("readerRetry").isShown());if(rendered[0]){report.put("renderFailureRetryRecoversSamePage",true);page(2);return;}Thread.sleep(60);}throw new AssertionError("Retry did not render the selected page");
    }
    void run()throws Exception{
        Store store=Store.get(host);
        // Recover only this journey's app-cache fixture after an interrupted test.
        for(Store.Item stale:store.all())if(stale.uri.startsWith("file:")){File prior=new File(Uri.parse(stale.uri).getPath());if(prior.getParentFile().equals(host.getCacheDir())&&prior.getName().equals("reader-adaptive-owned-"+stale.id+".pdf")){prior.delete();Files.remove(host,stale,false);}}
        Map<Long,String> before=new HashMap<>();for(Store.Item item:store.all())before.put(item.id,hash(store,item.id));report.put("originalRecordCount",before.size());SharedPreferences prefs=host.getSharedPreferences("settings",0);String oldMode=prefs.getString("readerMode",null);
        Application app=(Application)host.getApplication();Application.ActivityLifecycleCallbacks lifecycle=new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){}public void onActivityStarted(Activity a){}public void onActivityResumed(Activity a){if(a instanceof ReaderActivity r)resumed.set(r);}public void onActivityPaused(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}public void onActivityDestroyed(Activity a){}
        };
        main(()->app.registerActivityLifecycleCallbacks(lifecycle));
        try{
            fixture(store);reader=(ReaderActivity)test.startActivitySync(new Intent(host,ReaderActivity.class).putExtra("id",owned.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));settled();main(()->reader.setMode(false));Thread.sleep(250);layout();capture("single");
            if(args.getString("phase","").startsWith("baseline")){main(()->reader.setMode(true));Thread.sleep(300);capture("continuous");report.put("baselineOnly",true);return;}
            targets();report.put("adaptiveControlsAndViewport",true);
            click(tag("readerPage"));Thread.sleep(250);keyboard();main(()->{input().setText("0");dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();});capture("invalid-page");
            main(()->{check(dialog().isShowing(),"Invalid page closed the dialog");TextView error=(TextView)tag(dialog().getWindow().getDecorView(),"readerJumpError");check(error!=null&&error.isShown()&&error.getText().toString().contains("8"),"Missing inline page range error");check("0".contentEquals(input().getText()),"Invalid page input lost");});main(()->{View error=tag(dialog().getWindow().getDecorView(),"readerJumpError");Rect r=new Rect();check(error.getLocalVisibleRect(r)&&r.height()==error.getHeight(),"Range error is clipped or scrolled out of view");int[] location=new int[2];error.getLocationOnScreen(location);r.offset(location[0],location[1]);check(keyboardTop()<0||r.bottom<=keyboardTop(),"Range error is under the keyboard");});report.put("inlineRangeErrorKeepsInput",true);report.put("inlineRangeErrorFullyVisible",true);
            ReaderActivity previous=reader;main(previous::recreate);for(int n=0;n<100&&resumed.get()==previous;n++)Thread.sleep(70);settled();for(int n=0;n<80;n++){boolean[] open={false};main(()->open[0]=dialog()!=null&&dialog().isShowing());if(open[0])break;Thread.sleep(70);}
            main(()->{check(dialog()!=null&&dialog().isShowing(),"Jump dialog not restored");check("0".contentEquals(input().getText()),"Draft lost on recreation");check(tag(dialog().getWindow().getDecorView(),"readerJumpError").getVisibility()==View.VISIBLE,"Range error lost on recreation");AccessibilityNodeInfo invalid=input().createAccessibilityNodeInfo();check(invalid.isContentInvalid()&&invalid.getError()!=null,"Range error absent from input accessibility node");input().setText("5");AccessibilityNodeInfo edited=input().createAccessibilityNodeInfo();check(!edited.isContentInvalid()&&edited.getError()==null,"Editing did not clear accessible range error");input().onEditorAction(EditorInfo.IME_ACTION_GO);});page(4);report.put("jumpDraftAndErrorSurviveRecreation",true);report.put("jumpInputExposesAndClearsAccessibleRangeError",true);report.put("imeGoJumpsToSelectedPage",true);for(int n=0;n<70&&keyboardTop()>=0;n++)Thread.sleep(60);check(keyboardTop()<0,"Keyboard remained after page submission");report.put("pageSubmissionHidesKeyboard",true);capture("page-five");
            main(()->{AccessibilityNodeInfo node=tag("readerPage").createAccessibilityNodeInfo();String description=String.valueOf(node.getContentDescription());check(description.contains("5")&&description.contains("8"),"Accessible page description stale");check("android.widget.Button".contentEquals(node.getClassName()),"Jump control lacks button role");});report.put("pageAccessibilityIncludesCurrentAndTotal",true);
            View single=(View)field(reader,"pageView");main(()->{AccessibilityNodeInfo info=single.createAccessibilityNodeInfo();check(info.isScrollable(),"Page view lacks accessible navigation");check(single.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,null),"Accessible next page failed");});page(5);report.put("accessibleNextPage",true);
            click(tag("readerMode"));Thread.sleep(250);capture("mode-picker");
            java.util.List<AccessibilityNodeInfo> options=automation.getRootInActiveWindow().findAccessibilityNodeInfosByText(reader.getString(R.string.reader_continuous));check(!options.isEmpty(),"Native reading-mode choice missing");AccessibilityNodeInfo option=options.get(0);check(option.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Reading-mode option did not activate");Thread.sleep(400);page(5);main(()->check(reader.isContinuous(),"Mode picker did not select continuous reading"));report.put("nativeModePickerWorks",true);targets();capture("continuous");main(()->reader.goToPage(7));page(7);main(()->check(!tag("readerNext").isEnabled(),"Last page next remains enabled"));report.put("modeSwitchKeepsPageAndLastBoundary",true);swipeAtEnd();
            click(tag("readerMode"));Thread.sleep(150);ReaderActivity old=reader;main(old::recreate);for(int n=0;n<100&&resumed.get()==old;n++)Thread.sleep(70);settled();page(7);main(()->check(reader.isContinuous(),"Continuous mode lost on recreation"));report.put("modeAndProgressSurviveRecreation",true);
            main(()->{AlertDialog picker=(AlertDialog)field(reader,"modeDialog");check(picker!=null&&picker.isShowing(),"Reading-mode picker lost on recreation");});
            java.util.List<AccessibilityNodeInfo> current=automation.getRootInActiveWindow().findAccessibilityNodeInfosByText(reader.getString(R.string.reader_continuous));check(!current.isEmpty()&&current.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK),"Current mode could not be selected");Thread.sleep(200);main(()->check(field(reader,"modeDialog")==null,"Selecting current mode did not close the picker"));report.put("modePickerRestoresAndCurrentChoiceCloses",true);
            main(()->reader.goToPage(0));page(0);main(()->check(!tag("readerPrevious").isEnabled(),"First page previous remains enabled"));report.put("firstPageBoundary",true);renderRecovery();
            report.put("fontScale",reader.getResources().getConfiguration().fontScale);report.put("widthDp",reader.getResources().getConfiguration().screenWidthDp);report.put("heightDp",reader.getResources().getConfiguration().screenHeightDp);
        }finally{
            if(reader!=null&&!reader.isDestroyed()){main(reader::finish);for(int n=0;n<60&&!reader.isDestroyed();n++)Thread.sleep(50);}main(()->app.unregisterActivityLifecycleCallbacks(lifecycle));
            if(owned!=null)Files.remove(host,store.item(owned.id),false);if(file!=null)check(!file.exists()||file.delete(),"Owned PDF cleanup failed");SharedPreferences.Editor edit=prefs.edit();if(oldMode==null)edit.remove("readerMode");else edit.putString("readerMode",oldMode);edit.apply();
            for(Map.Entry<Long,String> e:before.entrySet())check(e.getValue().equals(hash(store,e.getKey())),"Existing user record changed");report.put("existingRecordsPreserved",true);report.put("ownedPdfAndRowRemoved",owned==null||store.item(owned.id)==null&&!file.exists());
        }
    }
}
