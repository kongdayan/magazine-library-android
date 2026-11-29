package com.magazinelibrary.app;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/** Worker-only temporary reading files; concurrent readers retain their live copies. */
final class ReaderCopies {
    private static final Set<String> active = new HashSet<>();
    private ReaderCopies() {}

    static synchronized void prune(Context context) {
        File[] files = context.getCacheDir().listFiles((dir, name) ->
                name.matches("reader-[1-9][0-9]*-[0-9]+\\.pdf"));
        if (files != null) for (File file : files)
            if (!active.contains(file.getAbsolutePath())) file.delete();
    }

    static synchronized File create(Context context, long book) throws IOException {
        if (book <= 0) throw new IOException("Invalid book identity");
        prune(context);
        File file = File.createTempFile("reader-" + book + "-", ".pdf", context.getCacheDir());
        active.add(file.getAbsolutePath());
        return file;
    }

    static synchronized void release(File file) {
        if (file == null) return;
        active.remove(file.getAbsolutePath());
        file.delete();
    }
}
