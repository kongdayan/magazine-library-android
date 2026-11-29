package com.magazinelibrary.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** UI journeys use owned PDFs and restore every preference they change. */
final class LibrarySettingsJourney {
    private final Instrumentation test;
    private MainActivity host;
    private final JSONObject report;
    private final File output;
    private final List<Long> owned = new ArrayList<>();
    private final List<File> files = new ArrayList<>();
    private final String[] keys = {"tab", "lastUrl", "catalogUrl", "catalogList",
            "catalogCategory", "catalogCategoryTitle", "catalogMonth", "catalogTerm",
            "catalogSort", "readerMode", "libraryLayout", "librarySort", "gridColumns",
            "downloadSizes", "showCompleted", "libraryGrouped", "showCovers", "compactLibrary",
            "webLoading", "restoreWebPage"};

    LibrarySettingsJourney(Instrumentation test, MainActivity host, Bundle args, JSONObject report) {
        this.test = test;
        this.host = host;
        this.report = report;
        output = new File(host.getExternalFilesDir(null), "library-settings-" + args.getString("phase", "normal"));
        output.mkdirs();
    }

    MainActivity activity() { return host; }

    private void main(Runnable action) { test.runOnMainSync(action); }
    private Object field(Object object, String name) {
        try { Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    private View tag(View root, String value) {
        if (value.equals(root.getTag())) return root;
        if (root instanceof ViewGroup group) for (int n = 0; n < group.getChildCount(); n++) {
            View found = tag(group.getChildAt(n), value);
            if (found != null) return found;
        }
        return null;
    }
    private View tag(String value) { return tag(host.getWindow().getDecorView(), value); }
    private int buttons(View view, String label) {
        int count = view instanceof android.widget.Button button && label.contentEquals(button.getText()) ? 1 : 0;
        if (view instanceof ViewGroup group) for (int n=0;n<group.getChildCount();n++) count += buttons(group.getChildAt(n),label);
        return count;
    }
    private void check(boolean success, String description) { if (!success) throw new AssertionError(description); }
    private void query(String value) throws Exception {
        main(() -> ((EditText)tag("librarySearch")).setText(value));
        awaitLibrary();
        test.waitForIdleSync();
    }
    private void awaitLibrary() throws Exception {
        for(int n=0;n<100;n++){
            boolean[] done={false};main(()->{Object pane=field(host,"libraryPane");done[0]=pane!=null&&!(boolean)field(pane,"loading")
                    && ((EditText)tag("librarySearch")).getText().toString().trim().equals(field(pane,"query"));});
            if(done[0]){Thread.sleep(120);return;}Thread.sleep(50);
        }throw new AssertionError("Local-library result did not settle");
    }
    private android.widget.ListView libraryList(){return (android.widget.ListView)field(field(host,"libraryPane"),"view");}
    private String libraryPosition(){
        android.widget.ListView list=libraryList();int first=list.getFirstVisiblePosition();
        return field(list.getAdapter().getItem(first),"key")+":"+list.getChildAt(0).getTop();
    }
    private void showBook(long id)throws Exception{
        main(()->{android.widget.ListView list=libraryList();for(int n=0;n<list.getAdapter().getCount();n++){
            java.util.List<Store.Item> books=(java.util.List<Store.Item>)field(list.getAdapter().getItem(n),"books");
            for(Store.Item book:books)if(book.id==id){list.setSelectionFromTop(n,0);return;}
        }throw new AssertionError("Book missing from the adapter");});Thread.sleep(200);
        main(()->{View book=tag("book:"+id);android.graphics.Rect r=new android.graphics.Rect();check(book!=null&&book.getGlobalVisibleRect(r)&&r.height()>=Ui.dp(host,48),"Book is not reachable before opening");});
    }
    private void capture(String name) throws Exception {
        Thread.sleep(200);
        test.waitForIdleSync();
        for (int n=0;n<30&&!host.hasWindowFocus();n++) Thread.sleep(60);
        check(host.hasWindowFocus(), "App lost focus before capture");
        Bitmap bitmap = test.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();
        check(bitmap != null, "Screen capture unavailable");
        try (FileOutputStream stream = new FileOutputStream(new File(output, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } finally { bitmap.recycle(); }
    }
    private String hash(Store store, long id) throws Exception {
        try (android.database.Cursor c = store.getReadableDatabase().query("items", null, "id=?",
                new String[]{"" + id}, null, null, null)) {
            if (!c.moveToFirst()) return "missing";
            StringBuilder data = new StringBuilder();
            for (int n = 0; n < c.getColumnCount(); n++) data.append(c.getColumnName(n)).append('=')
                    .append(c.isNull(n) ? "<null>" : c.getString(n)).append('\n');
            return android.util.Base64.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(data.toString().getBytes(StandardCharsets.UTF_8)), android.util.Base64.NO_WRAP);
        }
    }
    private Store.Item book(Store store, int number) throws Exception {
        String series = number < 4 ? "Field Notes" : "Design Journal";
        Store.Item item = store.add("", "", series + " – Issue " + (number + 1) + " 2026 · UX preview", "", "");
        owned.add(item.id);
        File file = new File(host.getCacheDir(), "ux-settings-owned-" + item.id + ".pdf"); files.add(file);
        PdfDocument doc = new PdfDocument();
        try {
            for (int n = 0; n < 4; n++) {
                PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(400, 560, n + 1).create());
                Canvas canvas = page.getCanvas(); canvas.drawColor(Ui.BG);
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); paint.setColor(Ui.GREEN); paint.setTextSize(27);
                canvas.drawText(series.toUpperCase(java.util.Locale.ROOT), 28, 75, paint);
                paint.setTextSize(17); canvas.drawText("ISSUE " + (number + 1) + " / OCTOBER 2026", 28, 110, paint);
                for (int line = 0; line < 12; line++) canvas.drawText("A personal space for discovery.", 28, 160 + line * 22, paint);
                doc.finishPage(page);
            }
            try (FileOutputStream stream = new FileOutputStream(file)) { doc.writeTo(stream); }
        } finally { doc.close(); }
        Files.makeCover(host, item.id, file);
        ContentValues values = new ContentValues(); values.put("series", series); values.put("status", Store.READY);
        values.put("uri", Uri.fromFile(file).toString()); values.put("pages", 4); values.put("done", file.length());
        values.put("total", file.length()); values.put("page", number == 0 ? 1 : 0); store.update(item.id, values);
        return store.item(item.id);
    }

    void run() throws Exception {
        Store store = Store.get(host);
        Map<Long, String> original = new HashMap<>();
        for (Store.Item item : store.all()) original.put(item.id, hash(store, item.id));
        SharedPreferences prefs = host.getSharedPreferences("settings", 0);
        Map<String, ?> before = prefs.getAll();
        ReaderActivity reader = null;
        try {
            main(() -> { host.testWeb().stopLoading(); host.testCatalog().close(); });
            prefs.edit().putString("libraryLayout", "grid").putString("librarySort", "recent")
                    .putInt("gridColumns", 3).putBoolean("libraryGrouped", true)
                    .putBoolean("showCovers", true).putBoolean("compactLibrary", true).commit();
            List<Store.Item> books = new ArrayList<>(); for (int n = 0; n < 8; n++) books.add(book(store, n));
            main(() -> host.showTab("library"));awaitLibrary();
            EditText input = (EditText)tag("librarySearch");
            main(() -> { input.requestFocus(); input.setText("UX "); input.setSelection(input.length());
                host.getSystemService(android.view.inputmethod.InputMethodManager.class)
                        .showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT); });
            boolean keyboardShown=false;
            if(android.os.Build.VERSION.SDK_INT>=30)for(int n=0;n<40;n++){
                boolean[] visible={false};main(()->{android.view.WindowInsets insets=host.getWindow().getDecorView().getRootWindowInsets();visible[0]=insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());});
                if(visible[0]){keyboardShown=true;break;}Thread.sleep(50);
            }
            report.put("softKeyboardShownDuringTyping",keyboardShown);
            Thread.sleep(250);
            main(() -> input.append("preview")); Thread.sleep(300);
            check(tag("librarySearch") == input && input.hasFocus() && input.getSelectionStart() == input.length(),
                    "Filtering replaced the search field, focus or cursor");
            report.put("typingPreservesFieldFocusAndCursor", true);
            main(() -> input.onEditorAction(EditorInfo.IME_ACTION_SEARCH));
            check(!input.hasFocus(), "Search action did not dismiss input focus");
            if(keyboardShown){
                boolean hidden=false;for(int n=0;n<40;n++){boolean[] visible={true};main(()->{android.view.WindowInsets insets=host.getWindow().getDecorView().getRootWindowInsets();visible[0]=insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());});if(!visible[0]){hidden=true;break;}Thread.sleep(50);}
                check(hidden,"Search action left the keyboard covering results");report.put("searchActionHidesSoftKeyboard",true);
            }
            capture("library-grid");
            showBook(books.get(0).id);
            String[] position = {""};main(() -> position[0] = libraryPosition());
            Instrumentation.ActivityMonitor monitor = test.addMonitor(ReaderActivity.class.getName(), null, false);
            main(() -> tag("book:" + books.get(0).id).performClick());
            reader = (ReaderActivity)monitor.waitForActivityWithTimeout(7000); test.removeMonitor(monitor);
            check(reader != null, "A library result did not open the PDF reader");
            ReaderActivity opened = reader;
            for (int n = 0; n < 100 && (int)field(opened, "pages") == 0; n++) Thread.sleep(60);
            main(() -> opened.goToPage(2)); Thread.sleep(120); main(opened::finish); reader = null;
            Thread.sleep(350);awaitLibrary();test.waitForIdleSync();
            check(((EditText)tag("librarySearch")).getText().toString().equals("UX preview")
                    && !tag("librarySearch").hasFocus(), "Reader return lost search or reopened input");
            check(store.item(books.get(0).id).page == 2, "Owned PDF reading progress not saved");
            String[] returned = {""};main(() -> returned[0] = libraryPosition());
            check(returned[0].equals(position[0]), "Reader return lost library anchor");
            report.put("readerReturnPreservesSearchScrollAndProgress", true);
            query("UX-no-matching-magazine-2357");
            check(tag("libraryClearEmptySearch") != null && tag("libraryFindMagazines") == null
                    && buttons(host.getWindow().getDecorView(), host.getString(R.string.library_go_discover)) == 0,
                    "No-results state was confused with an empty library");
            capture("library-no-results");
            main(() -> tag("libraryClearEmptySearch").performClick()); Thread.sleep(300);
            check(((EditText)tag("librarySearch")).getText().length() == 0, "Clear-search recovery failed");
            report.put("noResultsHasWorkingClearSearch", true);
            query("UX preview");
            main(() -> libraryList().scrollListBy(Ui.dp(host, 140)));
            Thread.sleep(100);main(() -> position[0] = libraryPosition());
            monitor = test.addMonitor(MainActivity.class.getName(), null, false);
            MainActivity old = host; main(old::recreate);
            MainActivity recreated = (MainActivity)monitor.waitForActivityWithTimeout(7000); test.removeMonitor(monitor);
            check(recreated != null && recreated != old, "Activity recreation missing"); host = recreated;
            Thread.sleep(350);awaitLibrary();test.waitForIdleSync();
            main(() -> returned[0] = libraryPosition());
            check(((EditText)tag("librarySearch")).getText().toString().equals("UX preview")
                    && returned[0].equals(position[0]), "Recreation lost query or anchor");
            report.put("recreationRestoresQueryAndScroll", true);
            main(() -> host.showTab("settings"));
            Object scroll = field(host, "scroll"); JSONArray switches = new JSONArray();
            for (String key : new String[]{"downloadSizes", "showCompleted", "libraryGrouped", "showCovers",
                    "compactLibrary", "webLoading", "restoreWebPage"}) {
                Switch control = (Switch)tag("settingSwitch:" + key); boolean checked = control.isChecked();
                int[] y = {0};
                main(() -> { ((ScrollView)scroll).scrollTo(0, control.getTop()); y[0] = ((ScrollView)scroll).getScrollY(); control.performClick(); });
                Thread.sleep(80);
                check(control.isChecked() != checked && prefs.getBoolean(key, checked) != checked,
                        "Toggle was not applied in one tap: " + key);
                check(scroll == field(host, "scroll") && control == tag("settingSwitch:" + key)
                        && ((ScrollView)scroll).getScrollY() == y[0], "Toggle rebuilt or scrolled settings");
                AccessibilityNodeInfo node = control.createAccessibilityNodeInfo();
                check(node.isCheckable() && node.isChecked() == control.isChecked() && control.isFocusable(),
                        "Switch semantics missing: " + key); node.recycle();
                check(control.getHeight() >= Ui.dp(host, 48) && control.getLayout() != null
                        && control.getLayout().getHeight() + control.getPaddingTop() + control.getPaddingBottom() <= control.getHeight(),
                        "Switch label clipped or target too small: " + key);
                switches.put(key);
            }
            report.put("oneTapNativeSwitchesPreserveScroll", switches);
            report.put("nativeSwitchSemanticsAndTextFit", true);
            LinearLayout root=(LinearLayout)field(host,"root");ViewGroup nav=(ViewGroup)root.getChildAt(root.getChildCount()-1);
            for(int selected=0;selected<nav.getChildCount();selected++){
                View destination=nav.getChildAt(selected);main(destination::performClick);Thread.sleep(180);test.waitForIdleSync();
                check(destination.isSelected(),"Destination did not become selected");
                for(int n=0;n<nav.getChildCount();n++){
                    TextView label=(TextView)nav.getChildAt(n);
                    check(label.getContentDescription()!=null&&label.getContentDescription().length()>0
                            &&label.isClickable()&&label.isFocusable()&&label.getWidth()>=Ui.dp(host,48)
                            &&label.getHeight()>=Ui.dp(host,48),"Navigation destination has no usable name or target");
                    if(label.length()==0){check(!label.isSelected(),"Selected destination has no label");continue;}
                    check(label.getLayout()!=null,"Navigation has no layout");
                    for(int line=0;line<label.getLayout().getLineCount();line++)check(label.getLayout().getEllipsisCount(line)==0,"Visible navigation label shortened");
                    check(label.getLayout().getLineEnd(label.getLayout().getLineCount()-1)==label.length(),"Visible navigation label truncated");
                }
            }
            report.put("visibleNavigationLabelsFitForEveryDestination",true);
            report.put("allNavigationDestinationsHaveNamesAndTargets",true);
            ScrollView currentSettings=(ScrollView)field(host,"scroll");
            main(() -> currentSettings.scrollTo(0, 0)); capture("settings-switches");
            prefs.edit().putString("libraryLayout", "list").commit(); main(() -> host.showTab("settings"));
            check(tag("setting:" + host.getString(R.string.settings_columns)) == null, "List mode exposes irrelevant grid columns");
            report.put("listLayoutHidesGridColumns", true);
            main(() -> host.showTab("library")); query("UX preview"); capture("library-list");
            String dbName = "ux-empty-library-" + System.nanoTime() + ".db";
            Store empty = new Store(host, dbName);
            Field f = MainActivity.class.getDeclaredField("store"); f.setAccessible(true);
            try {
                main(() -> { try { f.set(host, empty); host.showTab("library"); } catch (Exception e) { throw new RuntimeException(e); } });
                query("");
                check(tag("libraryFindMagazines") != null && tag("libraryClearEmptySearch") == null
                        && buttons(host.getWindow().getDecorView(), host.getString(R.string.library_go_discover)) == 1, "Empty library lacks a discovery action");
                capture("library-empty"); report.put("emptyLibraryHasDiscoveryAction", true);
                main(() -> { try { f.set(host, store); } catch (Exception e) { throw new RuntimeException(e); } });
            } finally {
                main(() -> { try { f.set(host, store); } catch (Exception e) { throw new RuntimeException(e); } });
                empty.close(); host.deleteDatabase(dbName);
            }
            report.put("fontScale", host.getResources().getConfiguration().fontScale);
            report.put("widthDp", host.getResources().getConfiguration().screenWidthDp);
            report.put("heightDp", host.getResources().getConfiguration().screenHeightDp);
            report.put("locale", host.getResources().getConfiguration().getLocales().toLanguageTags());
            report.put("originalRecords", original.size()); report.put("screenshots", output.getAbsolutePath());
        } finally {
            if (reader != null) { ReaderActivity opened = reader; main(opened::finish); }
            for (long id : owned) { store.remove(id);host.getSharedPreferences("settings",0).edit().remove("readerViewport."+id).apply(); Files.cover(host, id).delete(); Files.part(host, id).delete(); }
            for (File file : files) file.delete();
            main(() -> host.showTab("settings"));
            SharedPreferences.Editor edit = prefs.edit();
            for (String key : keys) {
                Object value = before.get(key);
                if (value == null) edit.remove(key);
                else if (value instanceof String text) edit.putString(key, text);
                else if (value instanceof Boolean checked) edit.putBoolean(key, checked);
                else if (value instanceof Integer integer) edit.putInt(key, integer);
            }
            edit.commit();
            for (long id : original.keySet()) check(original.get(id).equals(hash(store, id)), "User record changed");
            report.put("userRecordsPreserved", true);
            report.put("ownedRecordsRemoved", owned.stream().noneMatch(id -> store.item(id) != null));
        }
    }
}
