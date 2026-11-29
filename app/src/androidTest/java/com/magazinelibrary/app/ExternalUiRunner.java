package com.magazinelibrary.app;

import android.app.*;
import android.os.*;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Rect;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import org.json.JSONArray;
import org.json.JSONObject;

/** Test-only accessibility driver hosted by the sidecar, never by the app under test. */
public final class ExternalUiRunner extends Instrumentation {
    private Bundle args;
    @Override public void onCreate(Bundle args){super.onCreate(args);this.args=args;start();}
    private void collect(AccessibilityNodeInfo node,JSONArray nodes,int depth)throws Exception {
        if(node==null||depth>24||nodes.length()>=1000)return;node.refresh();
        if(!node.isVisibleToUser()||"android.webkit.WebView".contentEquals(node.getClassName()))return;
        if("com.magazinelibrary.app".contentEquals(node.getPackageName())){
            Rect rect=new Rect();node.getBoundsInScreen(rect);
            nodes.put(new JSONObject().put("package",String.valueOf(node.getPackageName()))
                .put("class",String.valueOf(node.getClassName())).put("text",node.getText()==null?"":node.getText().toString())
                .put("content-desc",node.getContentDescription()==null?"":node.getContentDescription().toString())
                .put("bounds","["+rect.left+","+rect.top+"]["+rect.right+","+rect.bottom+"]")
                .put("focused",String.valueOf(node.isFocused())).put("clickable",String.valueOf(node.isClickable()))
                .put("selection-start",String.valueOf(node.getTextSelectionStart())).put("selection-end",String.valueOf(node.getTextSelectionEnd()))
                .put("content-invalid",String.valueOf(node.isContentInvalid())).put("error",node.getError()==null?"":node.getError().toString())
                .put("scrollable",String.valueOf(node.isScrollable())));
        }
        for(int n=0;n<node.getChildCount();n++)collect(node.getChild(n),nodes,depth+1);
    }
    private void finger(UiAutomation automation,int action,long down,float x,float y)throws Exception{
        MotionEvent.PointerProperties pointer=new MotionEvent.PointerProperties();pointer.id=0;pointer.toolType=MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords point=new MotionEvent.PointerCoords();point.x=x;point.y=y;point.pressure=1;point.size=1;
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,1,new MotionEvent.PointerProperties[]{pointer},new MotionEvent.PointerCoords[]{point},0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try{if(!automation.injectInputEvent(event,true))throw new IllegalStateException("Finger event rejected");}finally{event.recycle();}
    }
    private AccessibilityNodeInfo editor(AccessibilityNodeInfo node){
        if(node==null)return null;
        if(!node.isVisibleToUser()||"android.webkit.WebView".contentEquals(node.getClassName()))return null;
        if("com.magazinelibrary.app".contentEquals(node.getPackageName())&&node.isEditable()
                &&"android.widget.EditText".contentEquals(node.getClassName()))return node;
        for(int n=0;n<node.getChildCount();n++){
            AccessibilityNodeInfo found=editor(node.getChild(n));if(found!=null)return found;
        }
        return null;
    }
    @Override public void onStart(){new Thread(()->{
        Bundle output=new Bundle();boolean success=false;
        try{
            if(!"com.magazinelibrary.app.test".equals(getTargetContext().getPackageName())
                    &&!"com.magazinelibrary.app.observer".equals(getTargetContext().getPackageName()))
                throw new IllegalStateException("External driver must run inside an owned test observer");
            String value=args.getString("text","");
            if(value.length()>200)throw new IllegalArgumentException("Test input too long");
            UiAutomation automation=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            AccessibilityServiceInfo info=automation.getServiceInfo();
            info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;automation.setServiceInfo(info);
            if(Build.VERSION.SDK_INT>=34)automation.clearCache();
            if("gesture".equals(args.getString("mode"))){
                float x=Float.parseFloat(args.getString("x")),y=Float.parseFloat(args.getString("y"));String gesture=args.getString("gesture","tap");
                if(x<0||y<0||!Float.isFinite(x)||!Float.isFinite(y))throw new IllegalArgumentException("Invalid gesture coordinates");
                if("drag".equals(gesture)){
                    float endX=Float.parseFloat(args.getString("endX")),endY=Float.parseFloat(args.getString("endY"));long down=SystemClock.uptimeMillis();
                    for(int n=0;n<=12;n++){float f=n/12f;finger(automation,n==0?MotionEvent.ACTION_DOWN:n==12?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE,down,x+(endX-x)*f,y+(endY-y)*f);Thread.sleep(45);}
                }else{
                    if(!"tap".equals(gesture)&&!"doubleTap".equals(gesture))throw new IllegalArgumentException("Unknown gesture");
                    for(int n=0;n<("doubleTap".equals(gesture)?2:1);n++){long down=SystemClock.uptimeMillis();finger(automation,MotionEvent.ACTION_DOWN,down,x,y);Thread.sleep(40);finger(automation,MotionEvent.ACTION_UP,down,x,y);Thread.sleep(70);}
                }
                output.putString("report",new JSONObject().put("success",true).put("separateProcess",true).put("driverPid",android.os.Process.myPid()).put("gesture",gesture).put("noActivityLaunched",true).toString());finish(Activity.RESULT_OK,output);return;
            }
            if("snapshot".equals(args.getString("mode"))){
                JSONArray nodes=new JSONArray();
                for(int attempt=0;attempt<40&&nodes.length()==0;attempt++){
                    if(Build.VERSION.SDK_INT>=34)automation.clearCache();
                    collect(automation.getRootInActiveWindow(),nodes,0);
                    if(nodes.length()==0)for(AccessibilityWindowInfo window:automation.getWindows())collect(window.getRoot(),nodes,0);
                    if(nodes.length()==0)Thread.sleep(100);
                }
                JSONArray ime=new JSONArray();for(AccessibilityWindowInfo window:automation.getWindows())if(window.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD){Rect rect=new Rect();window.getBoundsInScreen(rect);if(!rect.isEmpty())ime.put("["+rect.left+","+rect.top+"]["+rect.right+","+rect.bottom+"]");}
                output.putString("report",new JSONObject().put("success",true).put("nodes",nodes).put("imeWindowBounds",ime)
                    .put("driverPid",android.os.Process.myPid()).put("separateProcess",true).toString());
                finish(Activity.RESULT_OK,output);return;
            }
            AccessibilityNodeInfo input=null;
            for(int n=0;n<40&&input==null;n++){input=editor(automation.getRootInActiveWindow());if(input==null)for(AccessibilityWindowInfo window:automation.getWindows()){input=editor(window.getRoot());if(input!=null)break;}if(input==null)Thread.sleep(100);}
            if(input==null)throw new IllegalStateException("Native app editor absent");
            if("selection".equals(args.getString("mode"))){
                int start=Integer.parseInt(args.getString("start")),end=Integer.parseInt(args.getString("end"));Bundle range=new Bundle();range.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,start);range.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,end);
                if(!input.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,range))throw new IllegalStateException("Selection was rejected");
                output.putString("report",new JSONObject().put("success",true).put("separateProcess",true).put("driverPid",android.os.Process.myPid()).put("noActivityLaunched",true).toString());finish(Activity.RESULT_OK,output);return;
            }
            Bundle action=new Bundle();action.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
            if(!input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,action))throw new IllegalStateException("Set text was rejected");
            // A fresh external UI dump asserts the exact value after this driver exits;
            // the accessibility cache can still hold the pre-action text here.
            output.putString("report",new JSONObject().put("success",true).put("separateProcess",true)
                    .put("actionAccepted",true).put("inputLength",value.length()).put("driverPid",android.os.Process.myPid()).put("noActivityLaunched",true).toString());success=true;
        }catch(Throwable failure){output.putString("error",android.util.Log.getStackTraceString(failure));}
        finish(success?Activity.RESULT_OK:Activity.RESULT_CANCELED,output);
    },"external-ui-driver").start();}
}
