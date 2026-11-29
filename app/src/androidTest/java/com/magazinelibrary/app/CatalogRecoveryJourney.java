package com.magazinelibrary.app;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** Owned selected responses across real Activity recreation; never changes existing library rows. */
final class CatalogRecoveryJourney {
    private final Instrumentation test;
    private MainActivity host;
    private final Bundle args;
    private final JSONObject report;
    private final File output;
    private final AtomicReference<MainActivity> resumed=new AtomicReference<>();
    private final Map<MainActivity,WebViewClient> clients=new WeakHashMap<>();
    private final ArrayList<Long> owned=new ArrayList<>();
    private final Map<String,Integer> requests=new ConcurrentHashMap<>();
    CatalogRecoveryJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){
        this.test=test;this.host=host;this.args=args;this.report=report;
        output=new File(host.getExternalFilesDir(null),"catalog-recovery-"+args.getString("phase","baseline"));output.mkdirs();
    }
    MainActivity activity(){return host;}
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private View tag(View root,String name){if(name.equals(root.getTag()))return root;if(root instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){View v=tag(g.getChildAt(n),name);if(v!=null)return v;}return null;}
    private View tag(String name){return tag(host.getWindow().getDecorView(),name);}
    private Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new RuntimeException(e);}}
    private AlertDialog dialog(){return host.testCatalog().dialog();}
    private EditText editor(View root){if(root instanceof EditText e)return e;if(root instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){EditText e=editor(g.getChildAt(n));if(e!=null)return e;}return null;}
    private EditText editor(){return editor(dialog().getWindow().getDecorView());}
    private void capture(String name)throws Exception{Thread.sleep(300);Bitmap b=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(b!=null,"Screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}finally{b.recycle();}}
    private String html(String url){
        StringBuilder s=new StringBuilder("<html><meta name='viewport' content='width=device-width,initial-scale=1'><body><nav id='g1-primary-nav'><a href='/art/'>Art</a><a href='/computers/'>Computers</a></nav><main id='primary'>");
        for(int n=0;n<18;n++)s.append("<article><h3 class='entry-title'><a href='/all/recovery-").append(n).append("/'>Field Notes – Issue ").append(n+1).append(" 2026</a></h3><time datetime='2026-10-25T10:00:00Z'></time></article>");
        int page=CatalogRoutes.number(url);s.append("<nav class='g1-pagination'><span class='g1-pagination-item-current'>").append(page).append("</span><a class='next' href='").append(CatalogRoutes.page(url,page+1)).append("'>Next</a></nav></main><aside class='widget_archive'><a href='/2026/10/'>October 2026</a><a href='/2026/09/'>September 2026</a></aside></body></html>");return s.toString();
    }
    private void install(MainActivity current,boolean initial){
        WebView web=current.testWeb();WebViewClient original=web.getWebViewClient();clients.put(current,original);if(initial)web.stopLoading();
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){String url=request.getUrl().toString();if(url.equals("https://example.com/catalog-owned/"))return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream("<html><title>Owned browser handoff</title><body>Manual website step</body></html>".getBytes(StandardCharsets.UTF_8)));if(CatalogRoutes.site(url)){requests.merge(url,1,Integer::sum);return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(html(url).getBytes(StandardCharsets.UTF_8)));}return original.shouldInterceptRequest(view,request);}
            @Override public void onPageStarted(WebView v,String u,Bitmap b){original.onPageStarted(v,u,b);}
            @Override public void onPageFinished(WebView v,String u){original.onPageFinished(v,u);}
            @Override public void onPageCommitVisible(WebView v,String u){original.onPageCommitVisible(v,u);}
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return original.shouldOverrideUrlLoading(v,r);}
        });
    }
    private void route(String url)throws Exception{
        for(int n=0;n<140;n++){boolean[] ready={false};main(()->{JSONObject page=host.testCatalog().snapshot();ready[0]=page!=null&&url.equals(page.optString("url"))&&!(boolean)field(host.testCatalog(),"loading");});if(ready[0]){Thread.sleep(180);return;}Thread.sleep(50);}main(()->{try{report.put("failedRouteExpected",url);report.put("failedRouteActual",host.testCatalog().snapshot()==null?"none":host.testCatalog().snapshot().optString("url"));report.put("failedRouteRequested",field(host.testCatalog(),"requested"));report.put("failedRouteDocument",host.testWeb().getUrl());}catch(Exception e){throw new RuntimeException(e);}});throw new AssertionError("Owned response unavailable: "+url);
    }
    private void recreate()throws Exception{
        MainActivity prior=host;resumed.set(null);main(prior::recreate);
        for(int n=0;n<140;n++){MainActivity current=resumed.get();if(current!=null&&current!=prior&&!current.isDestroyed()){host=current;Thread.sleep(600);return;}Thread.sleep(60);}throw new AssertionError("Activity did not recreate");
    }
    private void click(String name)throws Exception{main(()->{View action=tag(name);check(action!=null,"Missing action: "+name);action.performClick();});Thread.sleep(200);}
    private void filter(boolean category)throws Exception{
        boolean[] compact={false};main(()->compact[0]=!(category?tag("catalogCategory"):tag("catalogMonth")).isShown());
        if(compact[0]){click("catalogFilters");main(()->tag(dialog().getWindow().getDecorView(),category?"catalogCategory":"catalogMonth").performClick());Thread.sleep(180);}
        else click(category?"catalogCategory":"catalogMonth");
    }
    private void manualMonth()throws Exception{filter(false);main(()->dialog().getListView().performItemClick(null,1,1));Thread.sleep(180);check(dialog()!=null,"Manual month editor unavailable");}
    private int keyboardTop(){for(android.view.accessibility.AccessibilityWindowInfo w:test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getWindows())if(w.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD){android.graphics.Rect r=new android.graphics.Rect();w.getBoundsInScreen(r);if(!r.isEmpty())return r.top;}return Integer.MAX_VALUE;}
    private void recordEditorEnvironment(){main(()->{try{
        EditText input=editor();JSONObject value=new JSONObject().put("kind",field(host.testCatalog(),"editorKind")).put("inputType",input.getInputType()).put("imeOptions",input.getImeOptions()).put("hardwareKeyboard",host.getResources().getConfiguration().keyboard).put("hardKeyboardHidden",host.getResources().getConfiguration().hardKeyboardHidden);
        int[] location=new int[2];input.getLocationOnScreen(location);value.put("editorScreen",new JSONArray(new int[]{location[0],location[1],location[0]+input.getWidth(),location[1]+input.getHeight()}));
        if(android.os.Build.VERSION.SDK_INT>=33)value.put("autoHandwritingEnabled",input.isAutoHandwritingEnabled());
        WindowInsets insets=dialog().getWindow().getDecorView().getRootWindowInsets();
        if(insets!=null){value.put("imeVisible",insets.isVisible(WindowInsets.Type.ime())).put("imeBottomInset",insets.getInsets(WindowInsets.Type.ime()).bottom);if(android.os.Build.VERSION.SDK_INT>=35){JSONArray boxes=new JSONArray();for(android.graphics.Rect rect:insets.getBoundingRects(WindowInsets.Type.ime()))boxes.put(rect.toShortString());value.put("imeBoundingRectsLocal",boxes);}}
        JSONArray windows=new JSONArray();for(android.view.accessibility.AccessibilityWindowInfo window:test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getWindows())if(window.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD){android.graphics.Rect rect=new android.graphics.Rect();window.getBoundsInScreen(rect);windows.put(rect.toShortString());}value.put("imeWindowBoundsScreen",windows);
        JSONArray observations=report.optJSONArray("editorEnvironments");if(observations==null){observations=new JSONArray();report.put("editorEnvironments",observations);}observations.put(value);
    }catch(Exception e){throw new RuntimeException(e);}});}
    private void editorTargets(){recordEditorEnvironment();main(()->{for(View v:new View[]{editor(),dialog().getButton(AlertDialog.BUTTON_POSITIVE),dialog().getButton(AlertDialog.BUTTON_NEGATIVE)}){android.graphics.Rect r=new android.graphics.Rect();check(v.getLocalVisibleRect(r),"Editor/action hidden");int[] p=new int[2];v.getLocationOnScreen(p);r.offset(p[0],p[1]);check(r.height()>=Ui.dp(host,48)&&r.width()>=Ui.dp(host,48)&&r.bottom<=keyboardTop(),"Editor/action clipped or covered by keyboard: "+v.getClass().getSimpleName()+" "+r.toShortString()+" / ime "+keyboardTop()+" / expected "+Ui.dp(host,48));}View error=tag(dialog().getWindow().getDecorView(),"catalogEditorError");if(error!=null&&error.getVisibility()==View.VISIBLE){android.graphics.Rect r=new android.graphics.Rect();check(error.getLocalVisibleRect(r)&&r.height()>=error.getHeight()-2,"Inline error clipped");}});}
    private boolean keyboardVisible(){for(android.view.accessibility.AccessibilityWindowInfo w:test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getWindows())if(w.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD){android.graphics.Rect r=new android.graphics.Rect();w.getBoundsInScreen(r);if(!r.isEmpty())return true;}return false;}
    private boolean insetsKeyboard(){boolean[] shown={false};main(()->{View root=dialog()==null?host.getWindow().getDecorView():dialog().getWindow().getDecorView();WindowInsets insets=root.getRootWindowInsets();shown[0]=insets!=null&&insets.isVisible(WindowInsets.Type.ime());});return shown[0];}
    private boolean settledKeyboard()throws Exception{
        long stable=0;Boolean previous=null;for(int n=0;n<160;n++){boolean window=keyboardVisible(),insets=insetsKeyboard();if(window==insets){if(previous==null||previous!=window){previous=window;stable=android.os.SystemClock.uptimeMillis();}if(android.os.SystemClock.uptimeMillis()-stable>=300)return window;}else{previous=null;stable=0;}Thread.sleep(50);}throw new AssertionError("Keyboard window and insets never settled");
    }
    private void keyboard(boolean expected)throws Exception{long until=android.os.SystemClock.uptimeMillis()+8000;do{if(settledKeyboard()==expected)return;Thread.sleep(80);}while(android.os.SystemClock.uptimeMillis()<until);throw new AssertionError("Keyboard visibility differs from expected "+expected);}
    private boolean invalid(EditText input){return input.createAccessibilityNodeInfo().getError()!=null;}
    private void openKeyboard()throws Exception{
        long started=android.os.SystemClock.uptimeMillis();
        for(int n=0;n<100;n++){boolean[] focused={false};main(()->focused[0]=dialog()!=null&&dialog().getWindow().getDecorView().hasWindowFocus());if(focused[0])break;Thread.sleep(50);}
        main(()->{check(dialog()!=null&&dialog().getWindow().getDecorView().hasWindowFocus(),"Editor window did not gain focus");editor().requestFocus();host.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(editor(),0);});
        try{keyboard(true);}catch(AssertionError error){recordEditorEnvironment();capture("keyboard-not-shown");throw error;}
        JSONArray waits=report.optJSONArray("keyboardOpenWaitMs");if(waits==null){waits=new JSONArray();report.put("keyboardOpenWaitMs",waits);}waits.put(android.os.SystemClock.uptimeMillis()-started);
    }
    private void inputState(String value,int start,int end,boolean error){main(()->{EditText e=editor();check(e!=null&&value.contentEquals(e.getText()),"Editor draft changed");check(e.getSelectionStart()==start&&e.getSelectionEnd()==end,"Selection changed");check((invalid(e))==error,"Inline error changed");});}
    private android.graphics.Rect screen(View view){int[] xy=new int[2];view.getLocationOnScreen(xy);return new android.graphics.Rect(xy[0],xy[1],xy[0]+view.getWidth(),xy[1]+view.getHeight());}
    private void fingerTap(float x,float y)throws Exception{
        long now=android.os.SystemClock.uptimeMillis();
        MotionEvent.PointerProperties pointer=new MotionEvent.PointerProperties();pointer.id=0;pointer.toolType=MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords coordinates=new MotionEvent.PointerCoords();coordinates.x=x;coordinates.y=y;coordinates.pressure=1;coordinates.size=1;
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent event=MotionEvent.obtain(now,android.os.SystemClock.uptimeMillis(),action,1,new MotionEvent.PointerProperties[]{pointer},new MotionEvent.PointerCoords[]{coordinates},0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
            check(test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).injectInputEvent(event,true),"Finger event was rejected");event.recycle();Thread.sleep(70);
        }
    }
    private void tapEditor()throws Exception{android.graphics.Rect[] bounds={null};main(()->bounds[0]=screen(editor()));fingerTap(bounds[0].centerX(),bounds[0].centerY());keyboard(true);}
    private void stylusEditor()throws Exception{
        android.graphics.Rect[] bounds={null};main(()->{bounds[0]=screen(editor());try{report.put("stylusHandwritingAvailable",host.getSystemService(android.view.inputmethod.InputMethodManager.class).isStylusHandwritingAvailable());}catch(JSONException e){throw new RuntimeException(e);}});
        MotionEvent.PointerProperties pointer=new MotionEvent.PointerProperties();pointer.id=0;pointer.toolType=MotionEvent.TOOL_TYPE_STYLUS;
        MotionEvent.PointerCoords coordinates=new MotionEvent.PointerCoords();coordinates.x=bounds[0].centerX();coordinates.y=bounds[0].centerY();coordinates.pressure=1;coordinates.size=1;long start=android.os.SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent event=MotionEvent.obtain(start,android.os.SystemClock.uptimeMillis(),action,1,new MotionEvent.PointerProperties[]{pointer},new MotionEvent.PointerCoords[]{coordinates},0,0,1,1,0,0,android.view.InputDevice.SOURCE_STYLUS,0);check(test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).injectInputEvent(event,true),"Stylus event rejected");event.recycle();
            if(action==MotionEvent.ACTION_DOWN){main(()->host.getSystemService(android.view.inputmethod.InputMethodManager.class).startStylusHandwriting(editor()));Thread.sleep(200);}
        }
        Thread.sleep(900);main(()->editor().setText("Art"));report.put("stylusEventsAndNativeHandwritingRequestSent",true);
    }
    private void filterGeometrySettled()throws Exception{
        String previous="";long stable=0;
        for(int n=0;n<120;n++){
            String[] geometry={""};main(()->{ListView list=dialog().getListView();geometry[0]=screen(dialog().getWindow().getDecorView())+"/"+screen(editor())+"/"+editor().getPaddingStart()+"/"+screen(list);for(int r=0;r<list.getChildCount();r++){View row=list.getChildAt(r);geometry[0]+="/"+screen(row)+"/"+row.getPaddingStart();}});
            for(android.view.accessibility.AccessibilityWindowInfo window:test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getWindows()){android.graphics.Rect bounds=new android.graphics.Rect();window.getBoundsInScreen(bounds);geometry[0]+="/"+window.getType()+":"+bounds;}
            if(!geometry[0].equals(previous)){previous=geometry[0];stable=android.os.SystemClock.uptimeMillis();}
            else if(android.os.SystemClock.uptimeMillis()-stable>=650)return;
            Thread.sleep(75);
        }
        throw new AssertionError("Filter geometry did not stabilize with the IME");
    }
    private void filterLayout(String stage)throws Exception{
        filterGeometrySettled();
        recordEditorEnvironment();main(()->{try{
            ListView list=dialog().getListView();android.graphics.Rect available=new android.graphics.Rect();editor().getWindowVisibleDisplayFrame(available);JSONObject value=new JSONObject().put("stage",stage).put("query",editor().getText()).put("editor",screen(editor()).toShortString()).put("dialogRoot",screen(dialog().getWindow().getDecorView()).toShortString()).put("availableFrame",available.toShortString()).put("dialogHeightAttribute",dialog().getWindow().getAttributes().height).put("list",screen(list).toShortString()).put("adapterCount",list.getAdapter().getCount()).put("attachedRows",list.getChildCount());
            JSONArray rows=new JSONArray();for(int n=0;n<list.getChildCount();n++){View row=list.getChildAt(n);android.graphics.Rect visible=new android.graphics.Rect();boolean shown=row.getGlobalVisibleRect(visible);JSONObject item=new JSONObject().put("text",row instanceof TextView t?t.getText():row.getClass().getSimpleName()).put("textColor",row instanceof TextView t?Integer.toHexString(t.getCurrentTextColor()):"n/a").put("alpha",row.getAlpha()).put("bounds",screen(row).toShortString()).put("shown",shown).put("visible",visible.toShortString());if(row instanceof TextView text){android.graphics.Rect ink=new android.graphics.Rect();text.getPaint().getTextBounds(text.getText().toString(),0,text.length(),ink);android.graphics.Rect bounds=screen(row);ink.offset(bounds.left+text.getCompoundPaddingLeft(),bounds.top+text.getBaseline());item.put("textInk",ink.toShortString());}rows.put(item);}value.put("rows",rows);
            JSONArray observations=report.optJSONArray("filterLayouts");if(observations==null){observations=new JSONArray();report.put("filterLayouts",observations);}observations.put(value);
            View root=dialog().getWindow().getDecorView();Bitmap bitmap=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);root.draw(new android.graphics.Canvas(bitmap));try(FileOutputStream out=new FileOutputStream(new File(output,stage+"-native-window.png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}
        }catch(Exception e){throw new RuntimeException(e);}});
        Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"Filter screenshot unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,stage+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}
    }
    private void filterProbe()throws Exception{
        filter(true);main(()->editor().setText("Art"));openKeyboard();if("true".equals(args.getString("stylusProbe")))stylusEditor();filterLayout("programmatic-keyboard");
        test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);keyboard(false);main(()->check(dialog()!=null,"First Back closed category"));filterLayout("keyboard-hidden");
        main(()->editor().setText(""));tapEditor();filterGeometrySettled();
        // Commit through the IME protocol; physical Latin key events can remain in
        // a Chinese/Russian keyboard's composition buffer instead of the editor.
        main(()->{check(editor().hasFocus(),"Finger tap did not focus the editor");android.view.inputmethod.InputConnection connection=editor().onCreateInputConnection(new android.view.inputmethod.EditorInfo());check(connection!=null&&connection.commitText("Art",1),"IME text commit was rejected");});test.waitForIdleSync();filterLayout("finger-keyboard");
        main(()->check("Art".contentEquals(editor().getText()),"Finger-focused editor lost typed text"));
        report.put("fingerFocusedTextInputVerified",true);
        report.put("fingerEntryMethod","finger focus then InputConnection.commitText; soft key tapping is not covered");
        if("true".equals(args.getString("requireFilterSelection"))){
            android.graphics.Rect[] target={null};String[] selected={null};main(()->{ListView list=dialog().getListView();check(list.getAdapter().getCount()==1,"Typed category did not filter to one result");TextView row=(TextView)list.getChildAt(0);android.graphics.Rect bounds=screen(row);int left=bounds.left+row.getCompoundPaddingLeft();target[0]=new android.graphics.Rect(left,bounds.top,left+Math.round(row.getPaint().measureText(row.getText().toString())),bounds.bottom);selected[0]=CatalogRoutes.query(((EditText)tag("catalogSearch")).getText().toString(),"https://magazinelib.com/art/","");});
            fingerTap(target[0].centerX(),target[0].centerY());route(selected[0]);keyboard(false);report.put("fingerTapOnVisibleCategoryLabelNavigates",true);capture("selected-category");
        }
    }
    private void filterCloseProbe()throws Exception{
        filter(true);openKeyboard();filterGeometrySettled();android.graphics.Rect[] bounds={null};
        main(()->{View close=tag(dialog().getWindow().getDecorView(),"catalogFilterClose");check(close!=null&&close.isShown(),"Compact Close is not visible");bounds[0]=screen(close);check(bounds[0].width()>=Ui.dp(host,48)&&bounds[0].height()>=Ui.dp(host,48)&&bounds[0].bottom<=keyboardTop(),"Compact Close is clipped or too small");});
        capture("compact-close-before");fingerTap(bounds[0].centerX(),bounds[0].centerY());keyboard(false);main(()->check(dialog()==null,"Compact Close did not dismiss the picker"));recreate();route(MainActivity.HOME);main(()->check(dialog()==null,"Closed picker reopened after recreation"));
        report.put("compactCloseFingerTargetAtLeast48dp",true);report.put("compactCloseDismissesKeyboardAndPicker",true);report.put("compactCloseStaysClosedAfterRecreation",true);capture("compact-close-after");
    }
    private void remainingEditors()throws Exception{
        inputState("0",0,1,true);keyboard(report.optBoolean("savedEditorKeyboard"));editorTargets();capture("page-invalid-restored-keyboard");
        main(()->{editor().setText("2");editor().requestFocus();host.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(editor(),0);});keyboard(true);main(()->editor().onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO));route("https://magazinelib.com/page/2/");keyboard(false);
        report.put("restoredPageImeGoNavigatesAndDismissesKeyboard",true);
        click("catalogPage");main(()->dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick());Thread.sleep(120);recreate();route("https://magazinelib.com/page/2/");main(()->check(dialog()==null,"Cancelled page editor reopened"));report.put("cancelledEditorStaysClosedAndSelectedResponseRouteRestores",true);report.put("originalSharedIntentDoesNotOverrideRestoredPage",true);
        manualMonth();keyboard(true);capture("month-fresh-keyboard");editorTargets();
        if("true".equals(args.getString("typeMonthDigits"))){
            main(()->{check((editor().getInputType()&android.text.InputType.TYPE_MASK_CLASS)==android.text.InputType.TYPE_CLASS_DATETIME,"Month input does not advertise date entry");editor().setText("");});
            test.sendStringSync("2026/13");test.waitForIdleSync();main(()->check("2026/13".contentEquals(editor().getText()),"Typed digits/slash did not reach the date editor"));report.put("monthDigitsAndSlashTypedThroughKeyEvents",true);
        }else main(()->editor().setText("2026/13"));
        main(()->{dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();editor().setSelection(5,7);check(invalid(editor()),"Invalid month dismissed instead of validating");});boolean monthKeyboard=settledKeyboard();recreate();inputState("2026/13",5,7,true);keyboard(monthKeyboard);editorTargets();capture("month-invalid-restored");
        main(()->{editor().setText("2026/10");editor().onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);});String query=CatalogRoutes.query("Unsubmitted search draft",MainActivity.HOME,"2026/10");route(query);keyboard(false);report.put("monthDraftSelectionErrorAndImeApplySurviveRecreation",true);
        filter(true);main(()->{editor().setText("Art");editor().setSelection(1,3);});openKeyboard();recreate();inputState("Art",1,3,false);keyboard(true);main(()->check(dialog().getListView().getAdapter().getCount()==1,"Category results no longer match the restored query"));capture("category-filter-restored");recordEditorEnvironment();test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);keyboard(false);main(()->{try{report.put("categoryDialogPresentAfterBack",dialog()!=null);if(dialog()!=null){report.put("categoryEditorFocusedAfterBack",editor().hasFocus());report.put("categoryQueryAfterBack",editor().getText().toString());View focus=dialog().getWindow().getDecorView().findFocus();report.put("categoryFocusClassAfterBack",focus==null?"none":focus.getClass().getSimpleName());}}catch(JSONException e){throw new RuntimeException(e);}check(dialog()!=null&&editor().hasFocus(),"Back did not dismiss only the keyboard");});recreate();inputState("Art",1,3,false);keyboard(false);report.put("backDismissedKeyboardDoesNotReopenAfterRecreation",true);
        main(()->dialog().getListView().performItemClick(null,0,0));String art=CatalogRoutes.query("Unsubmitted search draft","https://magazinelib.com/art/","2026/10");route(art);keyboard(false);report.put("categoryQuerySelectionAndFilteredResultsSurviveRecreation",true);
        filter(false);main(()->{editor().setText("October");editor().setSelection(2,4);editor().onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);});keyboard(false);recreate();inputState("October",2,4,false);keyboard(false);main(()->check(dialog().getListView().getAdapter().getCount()==1,"Month results no longer match restored query"));capture("month-filter-restored-hidden-keyboard");test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);main(()->check(dialog()==null,"Back with hidden keyboard did not close the filter"));recreate();main(()->check(dialog()==null,"Back-closed filter reopened after recreation"));report.put("hiddenKeyboardBackClosesFilterWithoutReopening",true);report.put("monthSearchAndDismissedKeyboardStateSurviveRecreation",true);
        boolean[] compact={false};main(()->compact[0]=!tag("catalogSort").isShown());if(compact[0]){click("catalogFilters");recreate();main(()->check(tag(dialog().getWindow().getDecorView(),"catalogResetFilters")!=null,"Filter panel did not restore"));capture("filter-panel-restored");main(()->tag(dialog().getWindow().getDecorView(),"catalogSort").performClick());Thread.sleep(180);}else click("catalogSort");
        recreate();main(()->check(dialog()!=null&&dialog().getListView().getCheckedItemPosition()==0,"Sorting picker/current choice did not restore"));main(()->dialog().getListView().performItemClick(null,2,2));Thread.sleep(200);
        main(()->check("title".equals(field(host.testCatalog(),"sort")),"Sorting did not apply"));report.put("sortAndCompactFilterPanelRestoreWithCurrentChoice",true);
        check(requests.keySet().stream().noneMatch(u->u.contains("/page/3/")),"Recovery traversed an unselected page");report.put("noUnselectedPageRequests",true);
        main(()->{host.showBrowser(true);host.testWeb().loadUrl("https://example.com/catalog-owned/");});Thread.sleep(600);recreate();main(()->{check("https://example.com/catalog-owned/".equals(host.testWeb().getUrl()),"Visible website was replaced by the native catalog");check(!(host.testCatalog().view.isShown()),"Visible website was replaced by native results");tag("returnNative").performClick();check(host.testCatalog().view.isShown(),"Native return failed");});report.put("visibleBrowserDocumentAndNativeReturnSurviveRecreation",true);
        Store store=Store.get(host);check(!DownloadService.isAlive,"A real transfer is active");Store.Item task=store.add("https://example.com/catalog-owned/",MainActivity.HOME,"UX Recovery owned browser step","","");owned.add(task.id);android.content.ContentValues values=new android.content.ContentValues();values.put("status",Store.WAITING);values.put("verification","https://example.com/catalog-owned/");store.update(task.id,values);main(()->{try{Field binding=MainActivity.class.getDeclaredField("verifyingId");binding.setAccessible(true);binding.setLong(host,task.id);}catch(Exception e){throw new RuntimeException(e);}});recreate();main(()->{check("https://example.com/catalog-owned/".equals(host.testWeb().getUrl()),"Background website step was replaced by native route");check(host.testCatalog().view.isShown(),"Background website step forced visible verification");check(Store.WAITING.equals(store.item(task.id).status),"Normal website waiting became authentication");});report.put("backgroundWebsiteStepAndWaitingStateSurviveRecreation",true);
    }
    private String rows(Store store)throws Exception{StringBuilder text=new StringBuilder();try(android.database.Cursor c=store.getReadableDatabase().query("items",null,null,null,null,null,"id")){while(c.moveToNext())for(int n=0;n<c.getColumnCount();n++)text.append(c.getColumnName(n)).append('=').append(c.isNull(n)?"<null>":c.getString(n)).append('\n');}return text.toString();}
    void run()throws Exception{
        UiAutomation automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);android.accessibilityservice.AccessibilityServiceInfo service=automation.getServiceInfo();service.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;automation.setServiceInfo(service);
        SharedPreferences prefs=host.getSharedPreferences("settings",0);Map<String,?> before=prefs.getAll();Store store=Store.get(host);String original=rows(store);
        Application app=(Application)host.getApplication();Application.ActivityLifecycleCallbacks callbacks=new Application.ActivityLifecycleCallbacks(){
            public void onActivityCreated(Activity a,Bundle b){if(a instanceof MainActivity&&b!=null){try{Bundle e=b.getBundle("catalogEditor");report.put("restoredEditorKind",e==null?"none":e.getString("kind"));}catch(Exception ex){throw new RuntimeException(ex);}}}
            public void onActivityPostCreated(Activity a,Bundle b){if(a instanceof MainActivity m&&!clients.containsKey(m))install(m,false);}
            public void onActivityStarted(Activity a){}
            public void onActivityResumed(Activity a){if(a instanceof MainActivity m){if(!clients.containsKey(m))install(m,false);resumed.set(m);}}
            public void onActivityPaused(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}public void onActivityDestroyed(Activity a){}
        };
        main(()->{app.registerActivityLifecycleCallbacks(callbacks);install(host,true);host.showTab("discover");host.showBrowser(false);host.testCatalog().load(MainActivity.HOME);});
        try{
            if(!args.getString("phase","").startsWith("baseline"))host=(MainActivity)test.startActivitySync(new android.content.Intent(host,MainActivity.class).setAction(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_TEXT,MainActivity.HOME).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
            route(MainActivity.HOME);
            if("true".equals(args.getString("filterCloseProbe"))){filterCloseProbe();return;}
            if("true".equals(args.getString("filterProbe"))){filterProbe();return;}
            main(()->{EditText search=(EditText)tag("catalogSearch");search.setText("Unsubmitted search draft");search.setSelection(2,8);host.getWindow().getDecorView().requestFocus();((ScrollView)field(host.testCatalog(),"scroll")).scrollTo(0,640);});Thread.sleep(150);
            int[] oldY={0};main(()->{oldY[0]=((ScrollView)field(host.testCatalog(),"scroll")).getScrollY();tag("catalogPage").performClick();});Thread.sleep(180);if(!args.getString("phase","").startsWith("baseline")){keyboard(true);editorTargets();}main(()->{editor().setText("0");dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();editor().setSelection(0,1);check(invalid(editor()),"Inline validation was not reached");});settledKeyboard();capture("page-invalid-before");main(()->{Bundle probe=new Bundle();host.testCatalog().save(probe);Bundle e=probe.getBundle("catalogEditor");try{report.put("savedEditorKind",e==null?"none":e.getString("kind"));if(e!=null)report.put("savedEditorKeyboard",e.getBoolean("keyboard"));}catch(Exception ex){throw new RuntimeException(ex);}});recreate();
            boolean[] kept={false};int[] newY={0};main(()->{kept[0]=dialog()!=null&&editor()!=null&&"0".contentEquals(editor().getText())&&invalid(editor());newY[0]=((ScrollView)field(host.testCatalog(),"scroll")).getScrollY();});
            main(()->{try{Bundle pending=args.getString("phase","").startsWith("baseline")?null:(Bundle)field(host.testCatalog(),"pendingEditor");report.put("pendingEditorKind",pending==null?"none":pending.getString("kind"));report.put("catalogShown",host.testCatalog().view.isShown());}catch(Exception e){throw new RuntimeException(e);}});report.put("pageDraftAndErrorAfterRecreation",kept[0]);report.put("scrollBefore",oldY[0]);report.put("scrollAfter",newY[0]);capture("page-invalid-after");
            if(args.getString("phase","").startsWith("baseline")){check(!kept[0],"Baseline editor loss did not reproduce");report.put("baselineDefectReproduced",true);return;}
            check(kept[0],"Page draft/error did not survive recreation");check(Math.abs(oldY[0]-newY[0])<=2,"Catalog scroll position was lost");
            main(()->check("Unsubmitted search draft".contentEquals(((EditText)tag("catalogSearch")).getText()),"Unsubmitted search draft was lost"));report.put("unsubmittedSearchAndScrollSurviveRecreation",true);
            if(!args.getString("phase","").contains("smoke"))remainingEditors();
        }finally{
            main(()->{app.unregisterActivityLifecycleCallbacks(callbacks);AlertDialog dialog=dialog();if(dialog!=null)dialog.dismiss();host.testCatalog().close();host.testWeb().stopLoading();WebViewClient client=clients.get(host);if(client!=null)host.testWeb().setWebViewClient(client);host.showTab("settings");});
            for(long id:owned)store.remove(id);report.put("ownedTaskRemoved",owned.stream().noneMatch(id->store.item(id)!=null));SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogCategory","catalogCategoryTitle","catalogMonth","catalogTerm","catalogSort"}){Object value=before.get(key);if(value==null)edit.remove(key);else if(value instanceof String s)edit.putString(key,s);}edit.commit();check(original.equals(rows(store)),"Library records changed");report.put("libraryRecordsUnchanged",true);
        }
    }
}
