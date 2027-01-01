package com.td.tappytv;

import android.content.Context;
import com.bumptech.glide.Glide;
import com.bumptech.glide.Priority;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.Options;
import com.bumptech.glide.load.data.DataFetcher;
import com.bumptech.glide.load.model.ModelLoader;
import com.bumptech.glide.load.model.ModelLoaderFactory;
import com.bumptech.glide.load.model.MultiModelLoaderFactory;
import com.bumptech.glide.signature.ObjectKey;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;

/** Fetches channel logos for Glide through {@link Web}, so a logo address follows the same rules as the rest of its list. */
final class Logos implements ModelLoader<Logos.Logo, InputStream> {
    private static final long LOGO_MAX = 8L << 20;
    private static boolean ready;

    static final class Logo {
        final String url;
        final boolean home;
        Logo(String url, boolean home) { this.url = url; this.home = home; }
        @Override public boolean equals(Object o) { return o instanceof Logo && ((Logo) o).url.equals(url) && ((Logo) o).home == home; }
        @Override public int hashCode() { return url.hashCode(); }
    }

    static void register(Context context) {
        if (ready) return;
        ready = true;
        Glide.get(context).getRegistry().append(Logo.class, InputStream.class, new ModelLoaderFactory<Logo, InputStream>() {
            @Override public ModelLoader<Logo, InputStream> build(MultiModelLoaderFactory all) { return new Logos(); }
            @Override public void teardown() {}
        });
    }

    @Override public boolean handles(Logo logo) { return true; }

    @Override public LoadData<InputStream> buildLoadData(Logo logo, int width, int height, Options options) {
        return new LoadData<>(new ObjectKey(logo.home + logo.url), new DataFetcher<InputStream>() {
            private volatile HttpURLConnection http;
            private volatile boolean cancelled;

            @Override public void loadData(Priority priority, DataCallback<? super InputStream> done) {
                try {
                    if (cancelled) throw new IOException("Not needed any more");
                    http = Web.open(logo.url, logo.home, 8_000);
                    done.onDataReady(new Capped(http.getInputStream(), LOGO_MAX, 30));
                } catch (IOException | RuntimeException e) {
                    done.onLoadFailed(new IOException("No logo"));      // Glide writes this to the log, and an address can hold a password
                }
            }

            @Override public void cleanup() { if (http != null) http.disconnect(); }
            @Override public void cancel() { cancelled = true; }
            @Override public Class<InputStream> getDataClass() { return InputStream.class; }
            @Override public DataSource getDataSource() { return DataSource.REMOTE; }
        });
    }
}
