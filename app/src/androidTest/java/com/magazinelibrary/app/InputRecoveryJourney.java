package com.magazinelibrary.app;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityWindowInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/** Checks the real IME window, rather than treating one inset flag as visual completion. */
final class InputRecoveryJourney {
    private final Instrumentation test;
    private final MainActivity host;
    private final JSONObject report;
    private final File output;
    private final UiAutomation automation;

    InputRecoveryJourney(Instrumentation test, MainActivity host, Bundle args, JSONObject report) {
        this.test = test; this.host = host; this.report = report;
        output = new File(host.getExternalFilesDir(null), "input-recovery-" + args.getString("phase", "baseline"));
        output.mkdirs();
        automation = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        AccessibilityServiceInfo info = automation.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(info);
    }

    private void main(Runnable action) { test.runOnMainSync(action); }
    private View tag(View root, String tag) {
        if (tag.equals(root.getTag())) return root;
        if (root instanceof ViewGroup group) for (int n=0;n<group.getChildCount();n++) {
            View found=tag(group.getChildAt(n),tag); if(found!=null)return found;
        }
        return null;
    }
    private boolean insetsVisible() {
        boolean[] visible={false};
        main(()->{WindowInsets insets=host.getWindow().getDecorView().getRootWindowInsets();visible[0]=insets!=null&&insets.isVisible(WindowInsets.Type.ime());});
        return visible[0];
    }
    private boolean imeWindowVisible() {
        for(AccessibilityWindowInfo window:automation.getWindows())if(window.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD){
            Rect bounds=new Rect();window.getBoundsInScreen(bounds);if(!bounds.isEmpty())return true;
        }
        return false;
    }
    private void capture(String name)throws Exception {
        Bitmap bitmap=automation.takeScreenshot();
        if(bitmap==null)throw new AssertionError("Screenshot unavailable");
        try(FileOutputStream stream=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}finally{bitmap.recycle();}
    }
    void run()throws Exception {
        String originalTab=host.getSharedPreferences("settings",0).getString("tab","discover");
        try {
            main(()->{host.testWeb().stopLoading();host.testCatalog().close();host.showTab("library");});
            for(int n=0;n<80&&!host.hasWindowFocus();n++)Thread.sleep(60);
            if(!host.hasWindowFocus())throw new AssertionError("App window did not gain focus");
            EditText input=(EditText)tag(host.getWindow().getDecorView(),"librarySearch");
            main(()->{input.setText("__ux_ime_probe_91");input.requestFocus();input.post(()->host.getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT));});
            boolean shown=false;
            for(int n=0;n<80;n++){if(insetsVisible()&&imeWindowVisible()){shown=true;break;}Thread.sleep(75);}
            if(!shown)throw new AssertionError("Real software keyboard did not appear; check emulator configuration");
            report.put("keyboardInsetsAndWindowShown",true);
            capture("keyboard-visible");
            main(()->input.onEditorAction(EditorInfo.IME_ACTION_SEARCH));
            long start=android.os.SystemClock.uptimeMillis(),stableSince=0;
            boolean settled=false;
            while(android.os.SystemClock.uptimeMillis()-start<5000){
                if(!insetsVisible()&&!imeWindowVisible()){
                    if(stableSince==0)stableSince=android.os.SystemClock.uptimeMillis();
                    if(android.os.SystemClock.uptimeMillis()-stableSince>=400){settled=true;break;}
                }else stableSince=0;
                Thread.sleep(75);
            }
            report.put("keyboardWindowAndInsetsSettledHidden",settled);
            report.put("dismissObservationMs",android.os.SystemClock.uptimeMillis()-start);
            capture("keyboard-settled");
            if(!settled)throw new AssertionError("IME window remained visible after Search");
            report.put("searchFocusReleased",!input.hasFocus());
            report.put("screenshots",output.getAbsolutePath());
        }finally{
            main(()->host.showTab("settings"));
            host.getSharedPreferences("settings",0).edit().putString("tab",originalTab).commit();
        }
    }
}
