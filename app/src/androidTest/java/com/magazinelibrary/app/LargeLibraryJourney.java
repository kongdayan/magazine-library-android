package com.magazinelibrary.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Emulator-only owned library; real views, StrictMode disk reads and visible-result latency. */
final class LargeLibraryJourney {
    private final Instrumentation test;private MainActivity host;private final Bundle args;private final JSONObject report;
    private final ArrayList<Long> owned=new ArrayList<>();private final File output;private File pdf;private ReaderActivity reader;
    private int total;private StrictMode.ThreadPolicy savedPolicy;
    private final ArrayList<Long> frames=new ArrayList<>();private boolean collecting;
    LargeLibraryJourney(Instrumentation test,MainActivity host,Bundle args,JSONObject report){this.test=test;this.host=host;this.args=args;this.report=report;output=new File(host.getExternalFilesDir(null),"library-large-"+args.getString("phase","baseline"));output.mkdirs();}
    MainActivity activity(){return host;}
    private void main(Runnable action){test.runOnMainSync(action);}
    private void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private Object field(Object obj,String name){try{Field f=obj.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(obj);}catch(Exception e){throw new RuntimeException(e);}}
    private View tag(View v,String key){if(key.equals(v.getTag()))return v;if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){View found=tag(g.getChildAt(n),key);if(found!=null)return found;}return null;}
    private View tag(String key){return tag(host.getWindow().getDecorView(),key);}
    private int cards(View v){int count=v.getTag() instanceof String&&v.getTag().toString().startsWith("book:")?1:0;if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++)count+=cards(g.getChildAt(n));return count;}
    private boolean nativeList(){try{field(host,"libraryPane");return true;}catch(RuntimeException e){return false;}}
    private ListView list(){return (ListView)field(field(host,"libraryPane"),"view");}
    private void await(int count)throws Exception{
        for(int n=0;n<180;n++){boolean[] ready={false};main(()->{TextView label=(TextView)tag("libraryResultCount");boolean loading=nativeList()&&(boolean)field(field(host,"libraryPane"),"loading");String query=((EditText)tag("librarySearch")).getText().toString().trim();String expected=query.isEmpty()?host.getString(R.string.library_count,count):host.getString(R.string.library_results_count,count,total);ready[0]=nativeList()? !loading&&((java.util.List<?>)field(field(host,"libraryPane"),"items")).size()==count&&query.equals(field(field(host,"libraryPane"),"query"))&&(count==0||cards(host.getWindow().getDecorView())>0):label!=null&&expected.contentEquals(label.getText())&&(count==0||cards(host.getWindow().getDecorView())>0);});if(ready[0]){test.waitForIdleSync();CountDownLatch drawn=new CountDownLatch(1);main(()->Choreographer.getInstance().postFrameCallback(t->Choreographer.getInstance().postFrameCallback(t2->drawn.countDown())));check(drawn.await(5,TimeUnit.SECONDS),"Library frame did not arrive");return;}Thread.sleep(40);}throw new AssertionError("Library did not show result count "+count);
    }
    private void capture(String name)throws Exception{Thread.sleep(180);Bitmap bitmap=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();check(bitmap!=null,"Capture unavailable");try(FileOutputStream out=new FileOutputStream(new File(output,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}}
    private long searchDraw(EditText input,String term,int count,int index)throws Exception{
        CountDownLatch drawn=new CountDownLatch(1);long[] times=new long[2];View root=host.getWindow().getDecorView();
        ViewTreeObserver.OnDrawListener listener=()->{
            Object pane=field(host,"libraryPane");TextView label=(TextView)tag("libraryResultCount");
            String expected=term.isEmpty()?host.getString(R.string.library_count,count):host.getString(R.string.library_results_count,count,total);
            if(times[1]==0&&!(boolean)field(pane,"loading")&&term.equals(field(pane,"query"))
                    &&((List<?>)field(pane,"items")).size()==count&&label!=null&&expected.contentEquals(label.getText())
                    &&(count==0||cards(root)>0)){
                times[1]=SystemClock.elapsedRealtimeNanos();Trace.endAsyncSection("ML.library.inputToDraw",index);drawn.countDown();
            }
        };
        main(()->{root.getViewTreeObserver().addOnDrawListener(listener);times[0]=SystemClock.elapsedRealtimeNanos();
            Trace.beginAsyncSection("ML.library.inputToDraw",index);Trace.beginSection("ML.library.input."+index);
            try{input.setText(term);}finally{Trace.endSection();}});
        try{check(drawn.await(8,TimeUnit.SECONDS),"Search did not draw latest results: "+term);return times[1]-times[0];}
        finally{main(()->{root.getViewTreeObserver().removeOnDrawListener(listener);if(times[1]==0)Trace.endAsyncSection("ML.library.inputToDraw",index);});}
    }
    private String digest(Store store)throws Exception{StringBuilder text=new StringBuilder();try(android.database.Cursor c=store.getReadableDatabase().query("items",null,null,null,null,null,"id")){while(c.moveToNext())for(int n=0;n<c.getColumnCount();n++)text.append(c.getColumnName(n)).append('=').append(c.isNull(n)?"<null>":c.getString(n)).append('\n');}return android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP);}
    private int fixtureColor(int n){return Color.rgb(20+(n%11)*20,20+((n/11)%11)*20,20+((n/121)%11)*20);}
    private void lateSearch(Store original,EditText input,String phase)throws Exception{
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);boolean[] armed={false},obsoleteDraw={false};
        String database="ux-search-obsolete-"+System.nanoTime()+".db";
        Store delayed=new Store(host,database){
            @Override public synchronized List<Item> all(){
                if(armed[0]){armed[0]=false;entered.countDown();try{if(!release.await(4,TimeUnit.SECONDS))throw new AssertionError("Query probe not released");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}}
                return original.all();
            }
        };
        Field storeField=MainActivity.class.getDeclaredField("store");storeField.setAccessible(true);View root=host.getWindow().getDecorView();
        ViewTreeObserver.OnDrawListener observer=()->{
            Object pane=field(host,"libraryPane");
            if(input.getText().toString().equals("UX Library 0051")&&!(boolean)field(pane,"loading")&&tag("book:"+owned.get(172))!=null)obsoleteDraw[0]=true;
        };
        try{
            main(()->{try{storeField.set(host,delayed);host.showTab("library");}catch(Exception e){throw new RuntimeException(e);}});await(total);
            main(()->input.setText("no-such-magazine"));await(0);
            // Hold the previous query in its worker while a different issue is typed.
            main(()->{armed[0]=true;input.setText("UX Library 0172");});check(entered.await(3,TimeUnit.SECONDS),"Previous query did not enter the worker");
            main(()->{root.getViewTreeObserver().addOnDrawListener(observer);input.setText("UX Library 0051");});release.countDown();await(1);
            main(()->check(tag("book:"+owned.get(51))!=null,"Latest query did not show its own issue"));
            report.put("lateObsoleteResultDrawn",obsoleteDraw[0]);report.put("latestQueryFinalBookCorrect",true);
            if(phase.contains("candidate"))check(!obsoleteDraw[0],"A superseded issue was drawn as a settled search result");
        }finally{
            release.countDown();main(()->{root.getViewTreeObserver().removeOnDrawListener(observer);try{storeField.set(host,original);}catch(Exception e){throw new RuntimeException(e);}input.setText("");host.showTab("library");});await(total);delayed.close();host.deleteDatabase(database);check(!host.getDatabasePath(database).exists(),"Query probe database remains");report.put("delayedQueryDatabaseRemoved",true);
        }
    }
    private ImageView coverView(View v){if(v instanceof ImageView image)return image;if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){ImageView found=coverView(g.getChildAt(n));if(found!=null)return found;}return null;}
    private void verifyVisibleCovers()throws Exception{
        for(int attempt=0;attempt<100;attempt++){
            boolean[] ready={true};int[] checked={0};
            main(()->{for(long id:owned){View card=tag("book:"+id);Rect bounds=new Rect();if(card==null||!card.getGlobalVisibleRect(bounds))continue;ImageView image=coverView(card);
                if(image==null||!(image.getDrawable() instanceof BitmapDrawable drawn)){ready[0]=false;continue;}
                int actual=drawn.getBitmap().getPixel(8,8),expected=fixtureColor(owned.indexOf(id));
                if(Math.abs(Color.red(actual)-Color.red(expected))>10||Math.abs(Color.green(actual)-Color.green(expected))>10||Math.abs(Color.blue(actual)-Color.blue(expected))>10)ready[0]=false;
                checked[0]++;
            }});
            if(ready[0]&&checked[0]>0)return;Thread.sleep(50);
        }throw new AssertionError("Recycled book displays a missing or different book's cover");
    }
    private void seed(Store store,int count)throws Exception{
        pdf=new File(host.getCacheDir(),"library-bench-owned-"+System.nanoTime()+".pdf");PdfDocument doc=new PdfDocument();try{for(int n=1;n<=8;n++){PdfDocument.Page p=doc.startPage(new PdfDocument.PageInfo.Builder(600,840,n).create());Canvas c=p.getCanvas();c.drawColor(Ui.BG);Paint paint=new Paint(3);paint.setColor(Ui.GREEN);paint.setTextSize(44);c.drawText("FIELD JOURNAL",40,110,paint);paint.setTextSize(22);c.drawText("A personal reading collection",40,175,paint);c.drawText("Page "+n,40,780,paint);doc.finishPage(p);}try(FileOutputStream out=new FileOutputStream(pdf)){doc.writeTo(out);}}finally{doc.close();}
        Bitmap cover=Bitmap.createBitmap(240,336,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(cover);c.drawColor(Ui.GREEN);Paint paint=new Paint(3);paint.setColor(Ui.BG);paint.setTextSize(27);c.drawText("FIELD",20,55,paint);c.drawText("JOURNAL",20,90,paint);paint.setColor(0xffc3a36d);c.drawCircle(150,209,75,paint);paint.setColor(0xff5b8775);c.drawRect(20,145,130,290,paint);paint.setColor(Ui.BG);paint.setTextSize(16);c.drawText("OCTOBER 2026",20,320,paint);ByteArrayOutputStream bytes=new ByteArrayOutputStream();cover.compress(Bitmap.CompressFormat.JPEG,90,bytes);byte[] image=bytes.toByteArray();boolean distinct="true".equals(args.getString("distinctCovers","false"));
        store.getWritableDatabase().beginTransaction();try{for(int n=0;n<count;n++){Store.Item item=store.add("","",String.format(Locale.ROOT,"UX Library %04d — October 2026",n),"","");owned.add(item.id);ContentValues v=new ContentValues();v.put("series",String.format(Locale.ROOT,"Field Journal %02d",n/12));v.put("status",Store.READY);v.put("uri",Uri.fromFile(pdf).toString());v.put("pages",8);v.put("done",pdf.length());v.put("total",pdf.length());v.put("created",1700000000000L+n);store.update(item.id,v);if(distinct){paint.setColor(fixtureColor(n));c.drawRect(0,0,32,32,paint);ByteArrayOutputStream unique=new ByteArrayOutputStream();cover.compress(Bitmap.CompressFormat.JPEG,90,unique);image=unique.toByteArray();}try(FileOutputStream out=new FileOutputStream(Files.cover(host,item.id))){out.write(image);}}store.getWritableDatabase().setTransactionSuccessful();}finally{store.getWritableDatabase().endTransaction();cover.recycle();}
    }
    void run()throws Exception{
        check("ranchu".equals(Build.HARDWARE)||"goldfish".equals(Build.HARDWARE),"Large fixture is emulator-only");Store store=Store.get(host);
        for(Store.Item stale:store.all())if(stale.uri.startsWith("file:")&&stale.title.startsWith("UX Library ")){File f=new File(Uri.parse(stale.uri).getPath());if(host.getCacheDir().equals(f.getParentFile())&&f.getName().startsWith("library-bench-owned-")){store.remove(stale.id);Files.cover(host,stale.id).delete();f.delete();}}
        check(store.all().isEmpty(),"Large-library benchmark requires this dedicated empty SDK library");String before=digest(store);Map<String,?> settings=host.getSharedPreferences("settings",0).getAll();android.content.SharedPreferences prefs=host.getSharedPreferences("settings",0);int count=Integer.parseInt(args.getString("count","240"));total=count;String phase=args.getString("phase","baseline");
        HandlerThread metrics=new HandlerThread("library-bench-metrics");metrics.start();Window.OnFrameMetricsAvailableListener listener=(window,frame,dropped)->{if(collecting)synchronized(frames){frames.add(frame.getMetric(FrameMetrics.TOTAL_DURATION));}};
        main(()->host.getWindow().addOnFrameMetricsAvailableListener(listener,new Handler(metrics.getLooper())));
        try{
            main(()->{host.testWeb().stopLoading();host.testCatalog().close();});prefs.edit().putString("libraryLayout","grid").putString("librarySort","recent").putBoolean("libraryGrouped",false).putBoolean("showCovers",true).putBoolean("compactLibrary",true).putInt("gridColumns",2).commit();seed(store,count);
            try(FileWriter writer=new FileWriter(new File(output,"ready"))){writer.write("ready");}
            if(args.getString("trace","false").equals("true")){for(int n=0;n<300&&!new File(output,"go").exists();n++)Thread.sleep(50);check(new File(output,"go").exists(),"Profiler did not release ready fixture");}
            AtomicInteger disk=new AtomicInteger(),covers=new AtomicInteger();StrictMode.ThreadPolicy[] previous={null};main(()->{previous[0]=StrictMode.getThreadPolicy();savedPolicy=previous[0];StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectDiskReads().penaltyListener(Runnable::run,violation->{disk.incrementAndGet();for(StackTraceElement frame:violation.getStackTrace())if(frame.getClassName().equals("android.graphics.BitmapFactory")){covers.incrementAndGet();break;}}).build());});
            long start=SystemClock.uptimeMillis();collecting=true;long[] direct={0};main(()->{long time=SystemClock.uptimeMillis();Trace.beginSection("ML.library.open");try{host.showTab("library");}finally{Trace.endSection();direct[0]=SystemClock.uptimeMillis()-time;}});await(count);long visible=SystemClock.uptimeMillis()-start;main(()->StrictMode.setThreadPolicy(previous[0]));report.put("openVisibleMs",visible);report.put("openMainCallMs",direct[0]);report.put("mainDiskReadViolationsDuringOpen",disk.get());report.put("mainCoverReadViolationsDuringOpen",covers.get());int[] bound={0};main(()->bound[0]=cards(host.getWindow().getDecorView()));report.put("initialBoundBookViews",bound[0]);
            EditText input=(EditText)tag("librarySearch");start=SystemClock.uptimeMillis();main(()->{input.requestFocus();input.setText("UX Library 0");input.setText("UX Library 017");input.setText("UX Library 0172");});await(1);report.put("searchVisibleMsIncludingDebounce",SystemClock.uptimeMillis()-start);main(()->check(tag("book:"+owned.get(172))!=null,"Latest query did not win"));report.put("rapidSearchShowsLatestOnly",true);main(()->{input.setText("");input.clearFocus();});await(count);collecting=false;
            if("true".equals(args.getString("searchTiming","false"))){
                JSONArray samples=new JSONArray();String[] terms={"UX Library 01","UX Library 0172","no-such-magazine","Field Journal 05",""};int[] counts={100,1,0,12,count};
                for(int pass=0;pass<3;pass++)for(int n=0;n<terms.length;n++){
                    long ns=searchDraw(input,terms[n],counts[n],pass*terms.length+n+1);
                    samples.put(new JSONObject().put("pass",pass).put("term",terms[n]).put("results",counts[n]).put("inputToDrawMs",ns/1e6));
                    if(pass==2&&n==1){main(()->check(tag("book:"+owned.get(172))!=null,"Draw shows the wrong issue"));capture("search-result");}
                    if(pass==2&&n==2)capture("search-empty");
                }
                report.put("searchDrawSamples",samples);report.put("searchTimingScope",count+" owned library records sharing one test PDF, with distinct covers; text mutation to matching native OnDraw, not SurfaceFlinger presentation; 3 passes, 5 queries per pass");
            }
            if("true".equals(args.getString("staleProbe","false")))lateSearch(store,input,phase);
            if(phase.contains("candidate")){check(nativeList(),"Library is not a native recycled list");check(bound[0]<40,"All library cards are still eagerly bound");check(covers.get()==0,"Cover disk decoding remains on the UI thread");}
            boolean distinct="true".equals(args.getString("distinctCovers","false"));
            if(distinct){verifyVisibleCovers();for(int n=0;n<12;n++){int position=(n*83)%list().getCount();main(()->list().setSelection(position));Thread.sleep(45);}verifyVisibleCovers();main(()->list().setSelection(0));Thread.sleep(200);verifyVisibleCovers();report.put("rapidRecyclingKeepsCorrectCoverImages",true);}
            capture("grid");main(()->{if(nativeList())list().setSelection(list().getCount()-1);else ((ScrollView)field(host,"scroll")).fullScroll(View.FOCUS_DOWN);});Thread.sleep(350);long id=owned.get(0);int[] location=new int[2];main(()->{View book=tag("book:"+id);check(book!=null&&book.isShown(),"End of library is unreachable");book.getLocationOnScreen(location);});
            Instrumentation.ActivityMonitor monitor=test.addMonitor(ReaderActivity.class.getName(),null,false);main(()->tag("book:"+id).performClick());reader=(ReaderActivity)monitor.waitForActivityWithTimeout(7000);test.removeMonitor(monitor);check(reader!=null,"Last visible book failed to open");for(int n=0;n<100&&(int)field(reader,"pages")==0;n++)Thread.sleep(50);main(()->reader.goToPage(2));Thread.sleep(150);main(reader::finish);reader=null;Thread.sleep(350);await(count);main(()->{View book=tag("book:"+id);check(book!=null,"Reader return lost the visible book");int[] after=new int[2];book.getLocationOnScreen(after);check(Math.abs(after[1]-location[1])<=2,"Reader return lost library anchor");});check(store.item(id).page==2,"Reader progress missing");report.put("lastBookReachableAndReaderReturnKeepsAnchor",true);
            prefs.edit().putString("libraryLayout","list").putBoolean("libraryGrouped",true).commit();main(()->host.showTab("library"));await(count);if(distinct)verifyVisibleCovers();capture("list");int[] finalBound={0};main(()->finalBound[0]=cards(host.getWindow().getDecorView()));report.put("groupedListBoundBookViews",finalBound[0]);if(phase.contains("candidate"))check(finalBound[0]<40,"Grouped list is not recycled");
            report.put("ownedBooks",count);report.put("nativeRecycledList",nativeList());report.put("traceEnabled",Trace.isEnabled());synchronized(frames){Collections.sort(frames);report.put("frameCount",frames.size());if(!frames.isEmpty()){report.put("frameP50Ms",frames.get(frames.size()/2)/1e6);report.put("frameP95Ms",frames.get(Math.min(frames.size()-1,(int)(frames.size()*.95)))/1e6);}}report.put("frameScope","Owned-library open and query only, emulator; screenshots excluded");
        }finally{
            collecting=false;if(savedPolicy!=null)main(()->StrictMode.setThreadPolicy(savedPolicy));if(reader!=null)main(reader::finish);main(()->host.getWindow().removeOnFrameMetricsAvailableListener(listener));metrics.quitSafely();for(long id:owned){store.remove(id);host.getSharedPreferences("settings",0).edit().remove("readerViewport."+id).apply();Files.cover(host,id).delete();}if(pdf!=null)pdf.delete();
            SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"tab","lastUrl","catalogUrl","catalogList","catalogTerm","catalogCategory","catalogCategoryTitle","catalogMonth","catalogSort","libraryLayout","librarySort","libraryGrouped","showCovers","compactLibrary","gridColumns"}){Object value=settings.get(key);if(value==null)edit.remove(key);else if(value instanceof String)edit.putString(key,(String)value);else if(value instanceof Integer)edit.putInt(key,(Integer)value);else if(value instanceof Boolean)edit.putBoolean(key,(Boolean)value);}edit.commit();
            check(before.equals(digest(store)),"Existing records changed");report.put("existingRecordsPreserved",true);report.put("ownedRowsAndPdfRemoved",owned.stream().noneMatch(id->store.item(id)!=null)&&(pdf==null||!pdf.exists()));
        }
    }
}
