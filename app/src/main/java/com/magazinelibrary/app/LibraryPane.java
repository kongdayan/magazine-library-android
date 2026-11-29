package com.magazinelibrary.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Trace;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SectionIndexer;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;

/** Local-library data and thumbnails load off the UI thread; native rows are recycled. */
final class LibraryPane {
    interface Actions {
        void open(Store.Item item);
        void manage(Store.Item item);
        void layout();
        void recover(boolean searching);
        void ready(Set<Long> ids);
    }
    final ListView view;
    private final Context context;
    private final SharedPreferences prefs;
    private final Actions actions;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledThreadPoolExecutor queries = new ScheduledThreadPoolExecutor(1);
    private final Covers covers = new Covers();
    private final Rows adapter = new Rows();
    private final Map<String, Long> groupIds = new HashMap<>();
    private List<Row> rows = new ArrayList<>();
    private List<Store.Item> items = new ArrayList<>();
    private Options options;
    private Store source;
    private Future<?> pending;
    private Anchor restore;
    private int sequence, total;
    private String query = "";
    private boolean loading, failed, closed, resetPosition;

    LibraryPane(Context context, SharedPreferences prefs, Actions actions, Bundle saved) {
        this.context = context;this.prefs = prefs;this.actions = actions;
        queries.setRemoveOnCancelPolicy(true);
        queries.setThreadFactory(task -> new Thread(task, "library-query"));
        view = new ListView(context);
        view.setTag("libraryList");view.setBackgroundColor(Ui.BG);
        view.setDivider(null);view.setDividerHeight(Ui.dp(context, 8));
        view.setSelector(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        view.setPadding(Ui.dp(context, 12), Ui.dp(context, 4), Ui.dp(context, 12), Ui.dp(context, 16));
        view.setClipToPadding(false);view.setItemsCanFocus(true);
        view.setVerticalScrollBarEnabled(false);
        view.setFastScrollEnabled(true);
        view.setRecyclerListener(covers::unbindTree);
        view.setAdapter(adapter);
        if (saved != null && saved.containsKey("libraryAnchor"))
            restore = new Anchor(saved.getString("libraryAnchor"), saved.getInt("libraryAnchorTop"));
    }

    void refresh(Store store, String term, boolean reset) {
        if (closed) return;
        if (pending != null) pending.cancel(false);
        if (!rows.isEmpty() && !resetPosition) remember();
        if (reset || source != null && source != store) restore = null;
        resetPosition |= reset;
        source = store;query = term;loading = true;failed = false;
        Options selected = new Options(context, prefs);
        int token = ++sequence;
        if (rows.isEmpty()) {
            options = selected;rows = new ArrayList<>(List.of(Row.header()));
            adapter.notifyDataSetChanged();
        }
        pending = queries.submit(() -> {
            Trace.beginSection("ML.library.query");
            try {
                List<Store.Item> ready = new ArrayList<>();Set<Long> ids = new HashSet<>();
                String needle = term.toLowerCase(Locale.ROOT);
                for (Store.Item item : store.all()) if (Store.READY.equals(item.status) && item.replaces == 0) {
                    ids.add(item.id);
                    if (needle.isEmpty() || (item.title + " " + item.series).toLowerCase(Locale.ROOT).contains(needle))
                        ready.add(item);
                }
                if (selected.titleSort) ready.sort(Comparator.comparing(i -> i.title, String.CASE_INSENSITIVE_ORDER));
                List<Row> result = plan(ready, selected);
                main.post(() -> {
                    if (closed || token != sequence) return;
                    Trace.beginSection("ML.library.apply");
                    try {
                        if (!resetPosition) remember();
                        items = ready;rows = result;options = selected;total = ids.size();loading = false;
                        actions.ready(ids);adapter.notifyDataSetChanged();
                        if (resetPosition) view.setSelection(0);
                        else restoreAnchor();
                        resetPosition = false;
                    } finally {Trace.endSection();}
                });
            } catch (Exception error) {
                main.post(() -> {
                    if (closed || token != sequence) return;
                    loading = false;failed = true;adapter.notifyDataSetChanged();
                });
            } finally {Trace.endSection();}
        });
    }

    private List<Row> plan(List<Store.Item> ready, Options selected) {
        List<Row> result = new ArrayList<>();result.add(Row.header());
        if (ready.isEmpty()) {result.add(Row.empty());return result;}
        Map<String,List<Store.Item>> groups = new LinkedHashMap<>();
        for (Store.Item item : ready) groups.computeIfAbsent(selected.grouped ? item.series : "", key -> new ArrayList<>()).add(item);
        for (Map.Entry<String,List<Store.Item>> entry : groups.entrySet()) {
            if (!entry.getKey().isEmpty()) result.add(Row.group(entry.getKey(), entry.getValue().size()));
            int step = selected.grid ? selected.columns : 1;
            for (int n = 0; n < entry.getValue().size(); n += step)
                result.add(Row.books(new ArrayList<>(entry.getValue().subList(n, Math.min(n + step, entry.getValue().size())))));
        }
        return result;
    }

    private Anchor anchor() {
        int first = view.getFirstVisiblePosition();
        if (first < 0 || first >= rows.size() || view.getChildCount() == 0) return restore;
        Row row = rows.get(first);
        // A loading-only header must not replace the saved position during recreation.
        if (loading && items.isEmpty()) return restore;
        return new Anchor(row.key, view.getChildAt(0).getTop() - view.getPaddingTop());
    }
    private void remember() {Anchor current = anchor();if (current != null) restore = current;}
    private void restoreAnchor() {
        if (restore == null) return;
        int position = 0;
        for (int n = 0; n < rows.size(); n++) {
            Row row = rows.get(n);
            boolean found = row.key.equals(restore.key);
            if (!found && restore.key.startsWith("b:"))
                for (Store.Item item : row.books) if (restore.key.equals("b:" + item.id)) {found = true;break;}
            if (found) {position = n;break;}
        }
        view.setSelectionFromTop(position, restore.top);
    }
    void save(Bundle out) {
        remember();
        if (restore != null) {out.putString("libraryAnchor", restore.key);out.putInt("libraryAnchorTop", restore.top);}
    }
    void invalidateCover(long id) {covers.invalidate(id);}
    void close() {
        closed = true;++sequence;
        if (pending != null) pending.cancel(false);
        queries.shutdownNow();covers.close();main.removeCallbacksAndMessages(null);
    }

    private final class Rows extends BaseAdapter implements SectionIndexer {
        public int getCount() {return rows.size();}
        public Row getItem(int position) {return rows.get(position);}
        public long getItemId(int position) {
            Row row = rows.get(position);
            if (!row.books.isEmpty()) return row.books.get(0).id;
            if (row.key.equals("header")) return Long.MIN_VALUE;
            if (row.key.equals("empty")) return Long.MIN_VALUE + 1;
            return groupIds.computeIfAbsent(row.key, key -> -(long)groupIds.size() - 1);
        }
        public boolean hasStableIds() {return true;}
        public int getViewTypeCount() {return 8;}
        public int getItemViewType(int position) {
            Row row = rows.get(position);
            if (row.key.equals("header")) return 0;
            if (row.key.equals("empty")) return 1;
            if (row.books.isEmpty()) return 2;
            return options.grid ? 3 + options.columns : 3;
        }
        public View getView(int position, View convert, ViewGroup parent) {
            Trace.beginSection("ML.library.bind");
            try {
                Row row = rows.get(position);
                if (row.key.equals("header")) return header();
                if (row.key.equals("empty")) return empty();
                if (row.books.isEmpty()) return group(row);
                BookRow holder;
                if (convert != null && convert.getTag() instanceof BookRow recycled
                        && recycled.grid == options.grid && recycled.cards.size() == (options.grid ? options.columns : 1)) holder = recycled;
                else holder = new BookRow(options.grid, options.grid ? options.columns : 1);
                for (int n = 0; n < holder.cards.size(); n++) {
                    Card card = holder.cards.get(n);
                    if (n >= row.books.size()) {covers.unbind(card.cover);card.root.setVisibility(View.INVISIBLE);card.root.setTag(null);continue;}
                    card.bind(row.books.get(n));
                }
                return holder.root;
            } finally {Trace.endSection();}
        }
        public Object[] getSections() {return rows.stream().filter(r -> r.key.startsWith("g:")).map(r -> r.name).toArray();}
        public int getPositionForSection(int section) {
            int index = 0;for (int n = 0; n < rows.size(); n++) if (rows.get(n).key.startsWith("g:")) {if (index++ == section) return n;}
            return 0;
        }
        public int getSectionForPosition(int position) {
            int section = -1;for (int n = 0; n <= Math.min(position, rows.size() - 1); n++) if (rows.get(n).key.startsWith("g:")) section++;
            return Math.max(0, section);
        }
    }

    private View header() {
        LinearLayout row = Ui.row(context);
        TextView count = Ui.text(context, failed ? context.getString(R.string.catalog_load_failed)
                : loading && items.isEmpty() ? context.getString(R.string.catalog_loading)
                : query.isEmpty() ? context.getString(R.string.library_count, items.size())
                : context.getString(R.string.library_results_count, items.size(), total), 12, Ui.MUTED);
        count.setTag("libraryResultCount");count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        row.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        if (failed) row.addView(Ui.button(context, context.getString(R.string.action_retry), () -> refresh(source, query, false)));
        Button layout = Ui.chip(context, context.getString(options.grid ? R.string.library_layout_value_grid : R.string.library_layout_value_list) + " ▾", actions::layout);
        layout.setTag("libraryLayout");
        layout.setTextColor(Ui.TEXT);
        layout.setBackground(Ui.insetSurface(context, Ui.CARD_ALT, 999, 0, 6));
        layout.setPadding(Ui.dp(context, 12), 0, Ui.dp(context, 12), 0);
        row.addView(layout);return row;
    }
    private View group(Row data) {
        LinearLayout row = Ui.row(context);
        Ui.pad(row, 4, 6, 4, 2);
        TextView name = Ui.heading(context, data.name, 13.5f);name.setTextColor(Ui.ACCENT);name.setMaxLines(2);name.setAccessibilityHeading(true);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(Ui.badge(context, context.getString(R.string.library_count, data.count), Ui.MUTED));
        return row;
    }
    private View empty() {
        LinearLayout box = Ui.col(context);Ui.pad(box, 12, 24);
        boolean searching = !query.isEmpty();
        box.addView(Ui.heading(context, context.getString(searching ? R.string.catalog_empty_title : R.string.library_empty_title), 18));
        Ui.space(box, 6);
        box.addView(Ui.text(context, context.getString(searching ? R.string.library_no_results : R.string.library_empty_desc), 13.5f, Ui.MUTED));
        Ui.space(box, 14);
        Button recovery = Ui.primaryButton(context, context.getString(searching ? R.string.library_clear_search : R.string.library_go_discover), () -> actions.recover(searching));
        recovery.setTag(searching ? "libraryClearEmptySearch" : "libraryFindMagazines");box.addView(recovery, new LinearLayout.LayoutParams(-2, -2));return box;
    }

    private final class BookRow {
        final LinearLayout root = Ui.row(context);
        final List<Card> cards = new ArrayList<>();
        final boolean grid;
        BookRow(boolean grid, int columns) {
            this.grid = grid;root.setGravity(Gravity.TOP);root.setTag(this);
            for (int n = 0; n < columns; n++) {
                Card card = new Card(grid);cards.add(card);
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
                cell.setMargins(0, 0, n + 1 < columns ? Ui.dp(context, 8) : 0, 0);
                root.addView(card.root, cell);
            }
        }
    }
    private final class Card {
        final LinearLayout root;
        final ImageView cover = new ImageView(context);
        final TextView title, meta;
        final Button menu;
        final FrameLayout art;
        final boolean grid;
        Store.Item item;
        Card(boolean grid) {
            this.grid = grid;root = grid ? Ui.col(context) : Ui.row(context);
            root.setBackground(Ui.surface(Ui.CARD, Ui.dp(context, 14)));
            Ui.clipRounded(root, 14);
            if (!grid) Ui.pad(root, 10, 8, 4, 8);
            cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cover.setBackgroundColor(Ui.CARD_ALT);
            menu = Ui.button(context, "⋮", () -> actions.manage(item));
            menu.setTextColor(Ui.TEXT);
            menu.setMinWidth(Ui.dp(context, 48));menu.setMinimumWidth(Ui.dp(context, 48));menu.setPadding(0,0,0,0);
            menu.setBackground(Ui.insetSurface(context, grid ? Ui.SCRIM : android.graphics.Color.TRANSPARENT, 999, 8, 8));
            title = Ui.heading(context, "", grid ? 12.5f : 14f);title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            meta = Ui.text(context, "", grid ? 10.5f : 11.5f, Ui.MUTED);meta.setSingleLine(true);
            meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (grid) {
                art = new FrameLayout(context);
                art.setBackgroundColor(Ui.CARD_ALT);
                art.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                art.addView(menu, new FrameLayout.LayoutParams(Ui.dp(context, 48), Ui.dp(context, 48), Gravity.END | Gravity.TOP));
                root.addView(art);
                LinearLayout info = Ui.col(context);
                Ui.pad(info, 9, 7, 9, 9);
                title.setLines(2);
                info.addView(title);
                Ui.pad(meta, 0, 2, 0, 0);
                info.addView(meta);
                root.addView(info);
            } else {
                art = null;
                Ui.clipRounded(cover, 8);
                root.addView(cover);
                LinearLayout info = Ui.col(context);Ui.pad(info, 12, 0, 4, 0);
                info.addView(title);
                Ui.pad(meta, 0, 3, 0, 0);
                info.addView(meta);
                root.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
                root.addView(menu, new LinearLayout.LayoutParams(Ui.dp(context, 48), Ui.dp(context, 48)));
            }
            root.setOnClickListener(v -> actions.open(item));
            root.setOnLongClickListener(v -> {actions.manage(item);return true;});
        }
        void bind(Store.Item current) {
            item = current;root.setVisibility(View.VISIBLE);root.setTag("book:" + item.id);
            root.setContentDescription(item.title);menu.setContentDescription(context.getString(R.string.library_manage, item.title));
            String name = item.title;
            if (options.grouped && name.startsWith(item.series)) {
                String suffix = name.substring(item.series.length()).replaceFirst("^[\\s–—:-]+", "").trim();
                if (!suffix.isEmpty()) name = suffix;
            }
            title.setText(name);
            String detail = context.getString(R.string.library_meta_pages, item.pages)
                    + (grid ? "" : " · " + Ui.size(item.done))
                    + (item.page > 0 ? " · " + context.getString(R.string.library_meta_page, item.page + 1) : "");
            meta.setText(detail);cover.setContentDescription(context.getString(R.string.library_cover_desc, item.title));
            cover.setVisibility(options.covers ? View.VISIBLE : View.GONE);
            int gridWidth = Math.max(90,
                    (context.getResources().getConfiguration().screenWidthDp
                            - 24 - 6 * (options.columns - 1)) / Math.max(1, options.columns));
            int coverHeight = Math.max(120, Math.min(300,
                    Math.round((gridWidth - 18) * 1.34f)));
            int height = grid ? (options.compact ? Math.min(coverHeight, 190) : coverHeight)
                    : (options.compact ? 54 : 76);
            if (grid) art.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(context, options.covers ? height : 48)));
            else cover.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(context, height * 3 / 4), Ui.dp(context, height)));
            if (options.covers) covers.bind(cover, item.id, grid ? 512 : 192);
            else covers.unbind(cover);
        }
    }

    private final class Covers {
        private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(2);
        private final LruCache<String,Bitmap> cache = new LruCache<>(8 * 1024 * 1024) {
            protected int sizeOf(String key, Bitmap bitmap) {return bitmap.getAllocationByteCount();}
        };
        private volatile boolean stopped;
        Covers() {worker.setRemoveOnCancelPolicy(true);worker.setThreadFactory(task -> new Thread(task, "library-cover"));}
        final class Binding {final String key;Future<?> future;Binding(String key) {this.key = key;}}
        void bind(ImageView image, long id, int size) {
            String key = id + ":" + size;
            if (image.getTag() instanceof Binding binding && key.equals(binding.key)) return;
            unbind(image);Binding binding = new Binding(key);image.setTag(binding);
            Bitmap cached = cache.get(key);
            if (cached != null) {image.setImageBitmap(cached);return;}
            image.setImageResource(R.drawable.ic_library);
            binding.future = worker.submit(() -> {
                Trace.beginSection("ML.library.cover.decode");
                try {
                    String path = Files.cover(context, id).getPath();
                    BitmapFactory.Options config = new BitmapFactory.Options();config.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(path, config);config.inJustDecodeBounds = false;config.inSampleSize = 1;
                    while (config.outWidth / (config.inSampleSize * 2) >= size
                            && config.outHeight / (config.inSampleSize * 2) >= size) config.inSampleSize *= 2;
                    Bitmap bitmap = BitmapFactory.decodeFile(path, config);
                    if (bitmap == null) return;
                    if (stopped) {bitmap.recycle();return;}
                    cache.put(key, bitmap);
                    main.post(() -> {if (!closed && image.getTag() == binding) image.setImageBitmap(bitmap);});
                } catch (Exception | OutOfMemoryError ignored) {
                    // The labelled placeholder stays available when a local thumbnail is missing.
                } finally {Trace.endSection();}
            });
        }
        void unbind(ImageView image) {
            if (image.getTag() instanceof Binding old && old.future != null) old.future.cancel(false);
            image.setTag(null);image.setImageDrawable(null);
        }
        void unbindTree(View root) {
            if (root instanceof ImageView image) unbind(image);
            if (root instanceof ViewGroup group) for (int n = 0; n < group.getChildCount(); n++) unbindTree(group.getChildAt(n));
        }
        void invalidate(long id) {
            for (String key : cache.snapshot().keySet()) if (id < 0 || key.startsWith(id + ":")) cache.remove(key);
            invalidateTree(view, id);
        }
        void invalidateTree(View root, long id) {
            if (root instanceof ImageView image && image.getTag() instanceof Binding binding
                    && (id < 0 || binding.key.startsWith(id + ":"))) unbind(image);
            if (root instanceof ViewGroup group) for (int n = 0; n < group.getChildCount(); n++) invalidateTree(group.getChildAt(n), id);
        }
        void close() {stopped = true;worker.shutdownNow();cache.evictAll();}
    }
    private static final class Anchor {
        final String key;final int top;
        Anchor(String key, int top) {this.key = key;this.top = top;}
    }
    private static final class Row {
        final String key, name;final int count;final List<Store.Item> books;
        Row(String key, String name, int count, List<Store.Item> books) {this.key=key;this.name=name;this.count=count;this.books=books;}
        static Row header() {return new Row("header", "", 0, List.of());}
        static Row empty() {return new Row("empty", "", 0, List.of());}
        static Row group(String name,int count) {return new Row("g:"+name,name,count,List.of());}
        static Row books(List<Store.Item> books) {return new Row("b:"+books.get(0).id,"",0,books);}
    }
    private static final class Options {
        final boolean grid, grouped, covers, compact, titleSort;final int columns;
        Options(Context context, SharedPreferences prefs) {
            grid = prefs.getString("libraryLayout", "grid").equals("grid");grouped = prefs.getBoolean("libraryGrouped", true);
            covers = prefs.getBoolean("showCovers", true);compact = prefs.getBoolean("compactLibrary", true);
            titleSort = prefs.getString("librarySort", "recent").equals("title");
            float scale = context.getResources().getConfiguration().fontScale;
            int minimum = scale >= 1.5f ? 180 : scale >= 1.2f ? 150 : 120;
            columns = Math.max(1, Math.min(4, Math.min(prefs.getInt("gridColumns", 2),
                    Math.max(1, (context.getResources().getConfiguration().screenWidthDp - 24) / minimum))));
        }
    }
}
