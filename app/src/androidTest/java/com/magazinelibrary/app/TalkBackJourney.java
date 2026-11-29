package com.magazinelibrary.app;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Switch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/** Real TalkBack touch exploration, swipe focus traversal and double-tap activation. */
final class TalkBackJourney {
    private final Instrumentation test;
    private final MainActivity host;
    private android.app.Activity active;
    private final JSONObject report;
    private final UiAutomation automation;
    private final File output;
    TalkBackJourney(Instrumentation test,MainActivity host,JSONObject report){
        this.test=test;this.host=host;this.report=report;
        active=host;
        automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        AccessibilityServiceInfo info=automation.getServiceInfo();info.flags&=~AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;automation.setServiceInfo(info);
        output=new File(host.getExternalFilesDir(null),"talkback-journey");output.mkdirs();
    }
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean passed,String message){if(!passed)throw new AssertionError(message);}
    private View tag(View root,String name){if(name.equals(root.getTag()))return root;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=tag(group.getChildAt(n),name);if(found!=null)return found;}return null;}
    private View tag(String name){return tag(active.getWindow().getDecorView(),name);}
    private Object field(Object owner,String name){try{java.lang.reflect.Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private AccessibilityNodeInfo focus(){AccessibilityNodeInfo root=automation.getRootInActiveWindow();AccessibilityNodeInfo node=root==null?null:root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);if(node!=null)return node;for(android.view.accessibility.AccessibilityWindowInfo window:automation.getWindows()){root=window.getRoot();node=root==null?null:root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);if(node!=null&&node.isVisibleToUser())return node;}return null;}
    private String name(AccessibilityNodeInfo node){if(node==null)return "";return node.getContentDescription()!=null?node.getContentDescription().toString():node.getText()!=null?node.getText().toString():String.valueOf(node.getClassName());}
    private boolean webAncestor(AccessibilityNodeInfo node){for(AccessibilityNodeInfo current=node;current!=null;current=current.getParent())if("android.webkit.WebView".contentEquals(current.getClassName()))return true;return false;}
    private void focus(View view)throws Exception{
        check(view!=null,"Focus target missing");
        // Dialog/IME window changes may choose their initial accessibility focus late.
        // Prime the target only after its bounds and framework focus stay stable.
        long stable=0;
        for(int n=0;n<65;n++){
            Rect expected=new Rect();main(()->{check(view.isShown(),"Target is not visible");view.requestRectangleOnScreen(new Rect(0,0,view.getWidth(),view.getHeight()),true);check(view.getLocalVisibleRect(expected),"Focus target clipped");int[] screen=new int[2];view.getLocationOnScreen(screen);expected.offset(screen[0],screen[1]);});
            AccessibilityNodeInfo current=focus();Rect actual=new Rect();if(current!=null)current.getBoundsInScreen(actual);
            if(actual.equals(expected)){
                if(stable==0)stable=android.os.SystemClock.uptimeMillis();
                if(android.os.SystemClock.uptimeMillis()-stable>=800)return;
            }else{stable=0;if(n%3==0)main(()->view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,null));}
            Thread.sleep(100);
        }
        capture("focus-failure");report.put("focusFailureCurrent",name(focus()));
        throw new AssertionError("TalkBack focus did not settle on requested control");
    }
    private int gestureSequence;
    private void hardware(String kind)throws Exception{
        int id=++gestureSequence;
        File request=new File(output,"gesture-request.json"),temporary=new File(output,"gesture-request.tmp"),done=new File(output,"gesture-done");
        try(java.io.FileWriter writer=new java.io.FileWriter(temporary)){writer.write(new JSONObject().put("id",id).put("kind",kind).toString());}
        check(temporary.renameTo(request),"Gesture request could not be published");
        for(int n=0;n<200;n++){
            if(done.exists())try(java.io.FileInputStream in=new java.io.FileInputStream(done)){
                if(Integer.toString(id).equals(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).trim()))return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Host emulator-console gesture did not complete");
    }
    private void swipeRight()throws Exception{hardware("swipeRight");Thread.sleep(450);}
    private void doubleTap()throws Exception{hardware("doubleTap");Thread.sleep(550);}
    private void capture(String name)throws Exception{Bitmap bitmap=automation.takeScreenshot();check(bitmap!=null,"Screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    void run()throws Exception{
        SharedPreferences prefs=host.getSharedPreferences("settings",0);String originalTab=prefs.getString("tab","discover");boolean original=prefs.getBoolean("showCompleted",true);
        try{
            check("ranchu".equals(android.os.Build.HARDWARE)||"goldfish".equals(android.os.Build.HARDWARE),"Console-touch harness is emulator-only");
            try(android.os.ParcelFileDescriptor fd=automation.executeShellCommand("getevent -lp /dev/input/event1");java.io.InputStream in=new java.io.FileInputStream(fd.getFileDescriptor())){check(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).contains("virtio_input_multi_touch_1"),"Unexpected emulator input device");}
            report.put("gestureInput","Emulator console hardware touch events; no root or system policy changes");
            AccessibilityManager manager=host.getSystemService(AccessibilityManager.class);boolean talkBack=false;
            for(AccessibilityServiceInfo service:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN))if(service.getResolveInfo().serviceInfo.packageName.equals("com.google.android.marvin.talkback"))talkBack=true;
            check(talkBack&&manager.isTouchExplorationEnabled(),"Actual TalkBack service/touch exploration is not active");report.put("actualTalkBackAndTouchExplorationActive",true);
            main(()->host.showBrowser(false));
            for(int n=0;n<100&&host.testCatalog().snapshot()==null;n++)Thread.sleep(100);
            check(host.testCatalog().snapshot()!=null,"Native catalog not available for TalkBack");
            focus(tag("catalogSubmit"));JSONArray sequence=new JSONArray();String previous=name(focus());int changes=0;
            for(int n=0;n<8;n++){swipeRight();AccessibilityNodeInfo current=focus();check(current!=null&&"com.magazinelibrary.app".contentEquals(current.getPackageName())&&!webAncestor(current),"TalkBack traversed outside native app content");String label=name(current);if(!label.equals(previous))changes++;previous=label;sequence.put(label);}
            report.put("swipeFocusSequence",sequence);report.put("swipeFocusChanges",changes);capture("native-focus");
            check(changes>=6,"Real swipe gestures did not move TalkBack focus");report.put("realSwipesMoveNativeFocusWithoutBackend",true);
            focus(tag("settings"));doubleTap();Switch setting=(Switch)tag("settingSwitch:showCompleted");check(setting!=null,"TalkBack double-tap did not open Settings");report.put("doubleTapOpensSettings",true);
            focus(setting);doubleTap();check(setting.isChecked()!=original&&prefs.getBoolean("showCompleted",original)!=original,"TalkBack double-tap did not toggle the native switch");
            doubleTap();check(setting.isChecked()==original&&prefs.getBoolean("showCompleted",!original)==original,"Second double-tap did not restore the setting");report.put("doubleTapTogglesNativeSwitchAndRestoresIt",true);capture("settings-focus");
            focus(tag("discover"));doubleTap();check(tag("catalogSubmit").isShown(),"TalkBack did not return to Discover");report.put("doubleTapReturnsToDiscover",true);
            report.put("scope","Real installed TalkBack, gesture recognition and focus/activation. Audio output was not recorded or listened to; PDF text speech is not covered.");report.put("screenshots",output.getAbsolutePath());
        }finally{prefs.edit().putBoolean("showCompleted",original).putString("tab",originalTab).commit();for(String file:new String[]{"gesture-request.json","gesture-request.tmp","gesture-done"})new File(output,file).delete();}
    }

    private void focusText(String text)throws Exception{
        long stable=0;
        for(int n=0;n<75;n++){
            if(text.equals(name(focus()))){
                if(stable==0)stable=android.os.SystemClock.uptimeMillis();
                if(android.os.SystemClock.uptimeMillis()-stable>=800)return;
            }else{
                stable=0;AccessibilityNodeInfo root=automation.getRootInActiveWindow();
                if(root!=null&&n%3==0)for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(text))
                    if(text.contentEquals(node.getText())&&"com.magazinelibrary.app".contentEquals(node.getPackageName()))node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            }
            Thread.sleep(100);
        }
        report.put("focusFailureTextTarget",text);report.put("focusFailureCurrent",name(focus()));capture("focus-text-failure");
        throw new AssertionError("Native TalkBack text focus did not settle: "+text);
    }
    private void awaitLibrary(long id)throws Exception{
        for(int n=0;n<100;n++){boolean[] ready={false};main(()->ready[0]=tag("book:"+id)!=null);if(ready[0]){Thread.sleep(200);return;}Thread.sleep(60);}throw new AssertionError("Owned book not visible");
    }
    void runReader()throws Exception{
        SharedPreferences prefs=host.getSharedPreferences("settings",0);String oldMode=prefs.getString("readerMode",null),oldTab=prefs.getString("tab","discover");
        Store store=Store.get(host);java.util.Set<Long> before=new java.util.HashSet<>();for(Store.Item item:store.all())before.add(item.id);
        Store.Item owned=null;ReaderActivity reader=null;File pdf=null;android.net.Uri published=null;
        try{
            check("ranchu".equals(android.os.Build.HARDWARE)||"goldfish".equals(android.os.Build.HARDWARE),"Console gesture harness is emulator-only");
            AccessibilityManager manager=host.getSystemService(AccessibilityManager.class);boolean enabled=false;
            for(AccessibilityServiceInfo service:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN))if(service.getResolveInfo().serviceInfo.packageName.equals("com.google.android.marvin.talkback"))enabled=true;
            check(enabled&&manager.isTouchExplorationEnabled(),"Real TalkBack and touch exploration are required");report.put("actualTalkBackActive",true);report.put("originalBookCount",before.size());
            owned=store.add("","","UX TalkBack – Reading Atlas 2026","","");long id=owned.id;
            pdf=new File(host.getCacheDir(),"reader-talkback-owned-"+id+".pdf");android.graphics.pdf.PdfDocument doc=new android.graphics.pdf.PdfDocument();
            try{for(int n=1;n<=8;n++){android.graphics.pdf.PdfDocument.Page page=doc.startPage(new android.graphics.pdf.PdfDocument.PageInfo.Builder(600,840,n).create());android.graphics.Canvas canvas=page.getCanvas();canvas.drawColor(Ui.BG);android.graphics.Paint paint=new android.graphics.Paint(3);paint.setColor(Ui.GREEN);paint.setTextSize(38);canvas.drawText("READING ATLAS",35,100,paint);paint.setTextSize(22);canvas.drawText("Accessible controls / page "+n,35,160,paint);doc.finishPage(page);}try(FileOutputStream stream=new FileOutputStream(pdf)){doc.writeTo(stream);}}finally{doc.close();}
            published=Files.publish(host,owned,pdf);Files.makeCover(host,id,pdf);android.content.ContentValues values=new android.content.ContentValues();values.put("uri",published.toString());values.put("pages",8);values.put("page",1);values.put("status",Store.READY);values.put("done",pdf.length());values.put("total",pdf.length());store.update(id,values);owned=store.item(id);
            prefs.edit().putString("readerMode","single").commit();main(()->{host.showTab("library");((android.widget.EditText)tag("librarySearch")).setText("UX TalkBack");});awaitLibrary(id);
            focus(tag("book:"+id));AccessibilityNodeInfo bookFocus=focus();report.put("bookFocusBeforeDoubleTap",new JSONObject().put("name",name(bookFocus)).put("clickable",bookFocus.isClickable()).put("actions",bookFocus.getActionList().toString()));capture("book-focused");android.app.Instrumentation.ActivityMonitor monitor=test.addMonitor(ReaderActivity.class.getName(),null,false);doubleTap();report.put("bookFocusAfterDoubleTap",name(focus()));reader=(ReaderActivity)monitor.waitForActivityWithTimeout(7000);test.removeMonitor(monitor);check(reader!=null,"TalkBack double-tap did not open the book");active=reader;
            for(int n=0;n<100&&(int)field(reader,"pages")!=8;n++)Thread.sleep(60);Thread.sleep(350);report.put("doubleTapOpensOwnedBook",true);
            focus(tag("readerBack"));JSONArray labels=new JSONArray();String previous=name(focus());int changes=0;
            for(int n=0;n<5;n++){swipeRight();AccessibilityNodeInfo node=focus();check(node!=null&&"com.magazinelibrary.app".contentEquals(node.getPackageName())&&!webAncestor(node),"Reader focus left native content");String current=name(node);labels.put(current);if(!current.equals(previous))changes++;previous=current;}
            check(changes>=4,"Reader swipe traversal did not move focus");report.put("readerSwipeFocusSequence",labels);report.put("readerRealSwipeTraversal",true);
            focus(tag("readerNext"));doubleTap();ReaderActivity opened=reader;main(()->check(opened.currentPage()==2,"TalkBack next page failed"));focus(tag("readerPage"));check(name(focus()).contains("3")&&name(focus()).contains("8"),"TalkBack page count label is stale");report.put("nextPageAndCurrentTotalFocus",true);capture("reader-page-focus");
            doubleTap();for(int n=0;n<70&&field(reader,"jumpDialog")==null;n++)Thread.sleep(60);android.app.AlertDialog jump=(android.app.AlertDialog)field(reader,"jumpDialog");check(jump!=null&&jump.isShowing(),"TalkBack did not open the page editor");Thread.sleep(850);report.put("pageEditorOpened",true);focus(jump.getButton(android.app.AlertDialog.BUTTON_NEGATIVE));doubleTap();check(field(reader,"jumpDialog")==null&&reader.currentPage()==2,"Cancelling page editor lost the page");report.put("doubleTapOpensAndCancelsPageEditor",true);
            focus(tag("readerMode"));doubleTap();focusText(reader.getString(R.string.reader_continuous));doubleTap();check(reader.isContinuous()&&reader.currentPage()==2,"TalkBack native mode choice lost page or mode");report.put("doubleTapChangesReadingMode",true);capture("reader-continuous-focus");
            focus(tag("readerBack"));doubleTap();reader=null;active=host;awaitLibrary(id);check("UX TalkBack".contentEquals(((android.widget.EditText)tag("librarySearch")).getText()),"TalkBack reader return lost local query");
            View card=tag("book:"+id);focus(findButton(card));doubleTap();focusText(host.getString(R.string.library_menu_delete));doubleTap();focusText(host.getString(R.string.library_delete_file));doubleTap();
            for(int n=0;n<100&&store.item(id)!=null;n++)Thread.sleep(60);check(store.item(id)==null,"TalkBack delete did not remove the owned book");boolean removed=false;
            try(java.io.InputStream in=host.getContentResolver().openInputStream(published)){removed=in==null;}catch(java.io.FileNotFoundException expected){removed=true;}
            check(removed,"Owned PDF still exists after TalkBack file deletion");report.put("talkBackDeletesOwnedPdfAndRecord",true);check(!prefs.contains("readerViewport."+id),"Deleted book left its viewport state");report.put("deletedBookReadingPositionRemoved",true);capture("library-after-owned-delete");
            report.put("scope","Real installed TalkBack with emulator-console finger swipes/double-taps, native reader/mode/editor/delete controls. Audio was not captured or listened to; PDF text speech and TalkBack keyboard typing are not covered.");
        }finally{
            if(reader!=null){ReaderActivity opened=reader;main(opened::finish);Thread.sleep(250);}active=host;
            if(owned!=null&&store.item(owned.id)!=null)Files.remove(host,store.item(owned.id),true);if(pdf!=null)pdf.delete();if(published!=null)host.getContentResolver().delete(published,null,null);
            if(owned!=null)prefs.edit().remove("readerViewport."+owned.id).commit();SharedPreferences.Editor edit=prefs.edit().putString("tab",oldTab);if(oldMode==null)edit.remove("readerMode");else edit.putString("readerMode",oldMode);edit.commit();
            java.util.Set<Long> after=new java.util.HashSet<>();for(Store.Item item:store.all())after.add(item.id);check(after.equals(before),"Existing book membership changed");report.put("existingBookMembershipPreserved",true);report.put("ownedSourcePdfRemoved",pdf==null||!pdf.exists());
            for(String name:new String[]{"gesture-request.json","gesture-request.tmp","gesture-done"})new File(output,name).delete();
        }
    }
    private View findButton(View root){if(root instanceof android.widget.Button)return root;if(root instanceof ViewGroup group)for(int n=0;n<group.getChildCount();n++){View found=findButton(group.getChildAt(n));if(found!=null)return found;}return null;}
}
