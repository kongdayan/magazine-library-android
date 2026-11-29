package com.magazinelibrary.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.SystemClock;
import android.os.Trace;
import android.util.Base64;
import android.util.LruCache;
import android.webkit.WebView;
import org.json.*;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;

/** Bounded browser-session cover requests; native image decoding stays off the UI thread. */
final class CatalogImages {
    private final WebView web;private final Handler handler;private final String script;
    private final String scope = UUID.randomUUID().toString();
    private final Map<String,List<WeakReference<CatalogCover>>> pending = new LinkedHashMap<>();
    private final Map<String,Long> active = new LinkedHashMap<>();
    private final Set<String> decoding = new HashSet<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> new Thread(r, "magazine-covers"));
    private final LruCache<String,Bitmap> cache = new LruCache<>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) {return bitmap.getAllocationByteCount();}
    };
    private volatile int generation;private volatile boolean closed;
    private boolean documentReady, pumpPosted, pollPosted;

    CatalogImages(WebView web, Handler handler) {
        this.web = web;this.handler = handler;String source;
        try (InputStream in = web.getContext().getAssets().open("catalog-images.js");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[4096];int count;while ((count = in.read(bytes)) != -1) out.write(bytes, 0, count);
            source = out.toString("UTF-8");
        } catch (IOException error) {source = "(()=>false)";}
        script = source;
    }
    private String token() {return scope + ":" + generation;}
    void load(String url, CatalogCover cover) {
        if (closed) return;
        cover.bind(url, () -> load(url, cover));
        if (!CatalogRoutes.site(url)) {cover.unavailable();return;}
        Bitmap bitmap = cache.get(url);
        if (bitmap != null) {cover.ready(bitmap);return;}
        cover.loading(active.containsKey(url));pending.computeIfAbsent(url, key -> new ArrayList<>()).add(new WeakReference<>(cover));
        schedulePump();
    }
    private void schedulePump() {
        if (closed || !documentReady || pumpPosted || pending.isEmpty()) return;
        pumpPosted = true;int version = generation;
        handler.post(() -> {if (version != generation || closed) return;pumpPosted = false;pump();});
    }
    private void pump() {
        if (closed || !documentReady) return;
        JSONArray urls = new JSONArray();
        for (String url : new ArrayList<>(pending.keySet())) {
            List<WeakReference<CatalogCover>> views = pending.get(url);
            views.removeIf(ref -> {CatalogCover cover = ref.get();return cover == null || !url.equals(cover.getTag());});
            if (views.isEmpty()) {pending.remove(url);continue;}
            if (active.size() >= 4) break;
            if (!active.containsKey(url)) {
                active.put(url, SystemClock.uptimeMillis());urls.put(url);
                for (WeakReference<CatalogCover> ref : views) {CatalogCover cover = ref.get();if (cover != null) cover.loading(true);}
            }
        }
        int version = generation;
        if (urls.length() > 0) web.evaluateJavascript("(" + script + ")(" + JSONObject.quote(token()) + "," + urls + ")", result -> {
            if (closed || version != generation) return;
            if (!"true".equals(result)) for (int n = 0; n < urls.length(); n++) finish(urls.optString(n), null);
        });
        schedulePoll();
    }
    private void schedulePoll() {
        if (closed || !documentReady || pollPosted || active.isEmpty()) return;
        pollPosted = true;int version = generation;
        handler.postDelayed(() -> {if (version != generation || closed) return;pollPosted = false;poll();}, 150);
    }
    private void poll() {
        int version = generation;String batch = JSONObject.quote(token());
        for (String url : new ArrayList<>(active.keySet())) if (!decoding.contains(url)
                && SystemClock.uptimeMillis() - active.get(url) > 25000) {
            web.evaluateJavascript("(()=>{let b=window.__mlCoverBatch;if(b?.token===" + batch
                    + "){b.jobs[" + JSONObject.quote(url) + "]?.controller.abort();delete b.jobs[" + JSONObject.quote(url) + "];}})()", null);
            finish(url, null);
        }
        JSONArray urls = new JSONArray(active.keySet());
        web.evaluateJavascript("JSON.stringify((()=>{let b=window.__mlCoverBatch;if(b?.token!==" + batch
                + ")return [];return " + urls + ".map(url=>({url,...b.jobs[url]}))"
                + ".filter(j=>j.state&&j.state!=='loading').map(j=>({url:j.url,state:j.state,data:j.data||''}));})())", raw -> {
            if (closed || version != generation) return;
            JSONArray consumed = new JSONArray();
            try {
                JSONArray results = new JSONArray((String)new JSONTokener(raw).nextValue());
                for (int n = 0; n < results.length(); n++) {
                    JSONObject result = results.getJSONObject(n);String url = result.optString("url");
                    if (!active.containsKey(url) || decoding.contains(url)) continue;
                    consumed.put(url);String data = result.optString("data");
                    if (!"ready".equals(result.optString("state")) || data.isEmpty() || data.length() > 180000) {finish(url, null);continue;}
                    decoding.add(url);worker.execute(() -> decode(version, url, data));
                }
            } catch (JSONException ignored) { }
            web.evaluateJavascript("(()=>{let b=window.__mlCoverBatch;if(b?.token===" + batch
                    + ")for(let url of " + consumed + ")delete b.jobs[url];})()", null);
            schedulePoll();schedulePump();
        });
    }
    private void decode(int version, String url, String data) {
        if (closed || version != generation) return;
        Bitmap bitmap = null;
        Trace.beginSection("MagazineCover.decode");
        try {byte[] bytes = Base64.decode(data, Base64.DEFAULT);bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);}
        catch (IllegalArgumentException ignored) { }
        finally {Trace.endSection();}
        Bitmap decoded = bitmap;
        handler.post(() -> {
            if (closed || version != generation) {if (decoded != null) decoded.recycle();return;}
            if (decoded != null) cache.put(url, decoded);
            finish(url, decoded);schedulePump();
        });
    }
    private void finish(String url, Bitmap bitmap) {
        active.remove(url);decoding.remove(url);List<WeakReference<CatalogCover>> views = pending.remove(url);
        if (views != null) for (WeakReference<CatalogCover> ref : views) {
            CatalogCover cover = ref.get();if (cover == null || !url.equals(cover.getTag())) continue;
            if (bitmap == null) cover.failed();else cover.ready(bitmap);
        }
        schedulePump();
    }
    void documentStarted() {
        documentReady=false;
        cancel(false);
    }
    void documentReady() {
        if (closed) return;
        documentReady=true;
        schedulePump();
    }
    private void cancel(boolean forgetBindings) {
        String previous=token();generation++;pumpPosted=pollPosted=false;
        for (Map.Entry<String,List<WeakReference<CatalogCover>>> entry:pending.entrySet()) {
            for (WeakReference<CatalogCover> ref:entry.getValue()) {
                CatalogCover cover=ref.get();
                if(cover!=null&&entry.getKey().equals(cover.getTag()))cover.loading(false);
            }
        }
        if(forgetBindings)pending.clear();
        active.clear();decoding.clear();
        // An old navigation callback must never abort a newer document's batch.
        web.evaluateJavascript("(()=>{let b=window.__mlCoverBatch;if(b?.token!=="+JSONObject.quote(previous)
                +")return;for(let j of Object.values(b.jobs))j.controller.abort();delete window.__mlCoverBatch;})()", null);
    }
    void reset() {cancel(true);}
    void close() {closed=true;documentReady=false;reset();worker.shutdownNow();cache.evictAll();}
}
