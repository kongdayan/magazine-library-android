package com.magazinelibrary.app;

import android.os.Handler;
import android.webkit.WebView;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.Objects;

/** One user-selected HTML response, fetched in the existing browser session. */
final class CatalogRequests {
    interface Result {
        void ready(JSONObject page);
        void navigate();
        void failed();
    }

    private final WebView web;
    private final Handler handler;
    private final String requestScript, extractor;
    private int sequence;

    CatalogRequests(WebView web, Handler handler, String requestScript, String extractor) {
        this.web = web;
        this.handler = handler;
        this.requestScript = requestScript;
        this.extractor = extractor;
    }

    void fetch(String url, Result result) {
        int id = ++sequence;
        String documentUrl = web.getUrl();
        web.evaluateJavascript("(" + requestScript + ")(" + id + ","
                + JSONObject.quote(url) + "," + extractor + ")", started -> {
            if (id != sequence) return;
            if (!"true".equals(started)) result.navigate();
            else poll(id, documentUrl, result, 0);
        });
    }

    private void poll(int id, String documentUrl, Result result, int attempt) {
        if (id != sequence) return;
        if (!Objects.equals(documentUrl, web.getUrl())) { cancel(); result.navigate(); return; }
        web.evaluateJavascript("JSON.stringify((()=>{let j=window.__mlCatalogFetch;"
                + "return j?.id===" + id + "?{state:j.state,data:j.data}:{};})())", raw -> {
            if (id != sequence) return;
            if (!Objects.equals(documentUrl, web.getUrl())) { cancel(); result.navigate(); return; }
            try {
                JSONObject response = new JSONObject((String)new JSONTokener(raw).nextValue());
                switch (response.optString("state")) {
                    case "ready" -> { result.ready(response.getJSONObject("data")); return; }
                    case "navigate" -> { result.navigate(); return; }
                    case "error" -> { result.failed(); return; }
                }
            } catch (Exception ignored) {
                result.navigate();
                return;
            }
            if (attempt < 100) handler.postDelayed(() -> poll(id, documentUrl, result, attempt + 1), 250);
            else { cancel(); result.failed(); }
        });
    }

    void cancel() {
        sequence++;
        web.evaluateJavascript("window.__mlCatalogFetch?.controller.abort()", null);
    }
}
