package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;

/** Real stream preparation, reader recreation and native loading feedback in each layout. */
final class ReaderLoadingJourney {
    private final Instrumentation test;private final MainActivity host;private final Bundle args;private final JSONObject report;
    private ReaderActivity reader;private final File output;
    ReaderLoadingJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){this.test=test;this.host=host;this.args=args;this.report=report;output=new File(host.getExternalFilesDir(null),"reader-loading-"+args.getString("phase","normal"));output.mkdirs();}
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private Object field(Object object,String key){try{Field f=object.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(object);}catch(Exception e){throw new RuntimeException(e);}}
    private JSONObject provider(String name)throws Exception{Bundle b=host.getContentResolver().call(StorageFixtureControl.URI,name,null,null);check(b!=null&&!b.containsKey("error"),"Provider command failed");return new JSONObject(b.getString("report"));}
    private void capture(String name)throws Exception{test.waitForIdleSync();Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"Loading capture unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    private void loading()throws Exception{
        for(int n=0;n<100;n++){boolean[] ready={false};main(()->{TextView progress=(TextView)field(reader,"copyProgressText");ready[0]=progress.isShown()&&progress.length()>0;});if(ready[0])return;Thread.sleep(30);}throw new AssertionError("Copy progress did not appear");
    }
    private void checkLoading(boolean unknown)throws Exception{
        loading();Thread.sleep(250);test.waitForIdleSync();
        main(()->{
            TextView phase=(TextView)field(reader,"pageStateText"),progress=(TextView)field(reader,"copyProgressText");
            check(reader.getString(R.string.reader_preparing).contentEquals(phase.getText()),"Generic opening feedback remained during copy");
            check(progress.getText().toString().contains(" / ")!=unknown,"Unknown size was displayed as a false total");
            check(phase.getAccessibilityLiveRegion()==View.ACCESSIBILITY_LIVE_REGION_POLITE&&progress.getAccessibilityLiveRegion()==View.ACCESSIBILITY_LIVE_REGION_NONE,"Byte updates flood the live region");
            check(((View)field(reader,"controls")).getVisibility()==View.GONE&&!((View)field(reader,"modeButton")).isEnabled()&&!((View)field(reader,"modeButton")).isShown(),"Unavailable reading controls are active or misleading during preparation");
            ViewGroup top=(ViewGroup)((View)field(reader,"modeButton")).getParent();View back=top.getChildAt(0);Rect bounds=new Rect();check(back.isEnabled()&&back.getGlobalVisibleRect(bounds)&&bounds.width()>=Ui.dp(reader,48)&&bounds.height()>=Ui.dp(reader,48),"Back is unavailable while preparing");
            for(TextView label:new TextView[]{phase,progress}){check(label.getLayout()!=null&&label.getLayout().getHeight()+label.getPaddingTop()+label.getPaddingBottom()<=label.getHeight(),"Loading text is vertically clipped");for(int line=0;line<label.getLayout().getLineCount();line++)check(label.getLayout().getEllipsisCount(line)==0,"Loading text is shortened");Rect visible=new Rect();check(label.getGlobalVisibleRect(visible)&&visible.height()==label.getHeight(),"Loading text lies outside viewport");}
        });
    }
    void run()throws Exception{
        String phase=args.getString("phase","normal"),fixture="r22-layout-"+phase;Bundle config=new Bundle();config.putString("fixtureId",fixture);config.putString("mode","readerLoadingCreate");
        Object prior=host.getSharedPreferences("settings",0).getAll().get("readerMode");boolean created=false;long book=-1;
        try{
            main(()->{host.testCatalog().close();host.testWeb().stopLoading();});host.getSharedPreferences("settings",0).edit().putString("readerMode","single").commit();
            JSONObject owner=ReaderLoadingFixture.run(host,config);created=true;book=owner.getLong("id");boolean unknown="true".equals(args.getString("unknownSize","false"));if(unknown)provider("fixtureUnknownReadSize");
            reader=(ReaderActivity)test.startActivitySync(new Intent(host,ReaderActivity.class).putExtra("id",book).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));checkLoading(unknown);String[] first={""};main(()->first[0]=((TextView)field(reader,"copyProgressText")).getText().toString());Thread.sleep(350);main(()->check(!first[0].contentEquals(((TextView)field(reader,"copyProgressText")).getText()),"Preparation progress did not advance"));capture("preparing");report.put("preparationProgressAdvancesAndFits",true);report.put("unknownSizeUsesBytesWithoutFalseTotal",unknown);report.put("backAvailableAndReadingControlsDeferred",true);report.put("byteUpdatesDoNotUseLiveRegion",true);
            Instrumentation.ActivityMonitor monitor=test.addMonitor(ReaderActivity.class.getName(),null,false);ReaderActivity old=reader;main(old::recreate);reader=(ReaderActivity)monitor.waitForActivityWithTimeout(7000);test.removeMonitor(monitor);check(reader!=null&&reader!=old,"Reader recreation did not complete");checkLoading(unknown);capture("preparing-recreated");provider("fixtureFastRead");
            for(int n=0;n<180&&(int)field(reader,"pages")!=3;n++)Thread.sleep(40);check((int)field(reader,"pages")==3&&reader.currentPage()==1,"Recreated loading reader lost the original page");Thread.sleep(250);main(()->check(((View)field(reader,"controls")).isShown()&&((View)field(reader,"modeButton")).isEnabled()&&!((View)field(reader,"copyProgressText")).isShown(),"Ready reader did not replace preparation controls"));capture("ready-page-two");report.put("loadingRecreationKeepsPageAndCompletes",true);
        }finally{
            if(reader!=null){ReaderActivity active=reader;main(active::finish);for(int n=0;n<150&&!active.isDestroyed();n++)Thread.sleep(30);}
            for(int n=0;n<100&&provider("fixtureSnapshot").getInt("activeReaders")>0;n++)Thread.sleep(30);
            if(created){config.putString("mode","readerLoadingInspect");JSONObject inspect=ReaderLoadingFixture.run(host,config);check(inspect.getJSONArray("copyFiles").length()==0,"Reader copies remain after closing");config.putString("mode","readerLoadingCleanup");JSONObject cleanup=ReaderLoadingFixture.run(host,config);check(cleanup.getBoolean("ownedBookCopiesAndGrantRemoved"),"Owned loading fixture retained");report.put("ownedBookCopySourceAndGrantRemoved",true);report.put("originalRowsAndSourceBytesPreserved",cleanup.getBoolean("originalRowsAndSourceBytesPreserved"));}
            SharedPreferences.Editor edit=host.getSharedPreferences("settings",0).edit();if(prior instanceof String value)edit.putString("readerMode",value);else edit.remove("readerMode");edit.commit();
        }
    }
}
