package com.mytv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Caricamento poster in background, con cache in memoria e su disco. */
public class ImageLoader {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static final LruCache<String, Bitmap> CACHE =
        new LruCache<String, Bitmap>(16 * 1024 * 1024) {
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount();
            }
        };

    public static void load(final Context ctx, final String uriString,
                            final ImageView target, final int reqWidth) {
        if (uriString == null || uriString.length() == 0 || target == null) return;
        target.setTag(uriString);

        Bitmap cached = CACHE.get(uriString);
        if (cached != null) {
            target.setImageBitmap(cached);
            target.setVisibility(ImageView.VISIBLE);
            return;
        }

        final Context app = ctx.getApplicationContext();
        POOL.execute(new Runnable() {
            public void run() {
                final Bitmap bmp = fetch(app, uriString, reqWidth);
                if (bmp == null) return;
                CACHE.put(uriString, bmp);
                UI.post(new Runnable() {
                    public void run() {
                        if (uriString.equals(target.getTag())) {
                            target.setImageBitmap(bmp);
                            target.setVisibility(ImageView.VISIBLE);
                        }
                    }
                });
            }
        });
    }

    private static Bitmap fetch(Context ctx, String uriString, int reqWidth) {
        try {
            File cacheFile = new File(ctx.getCacheDir(),
                "img_" + Integer.toHexString(uriString.hashCode()));
            if (!cacheFile.exists()) download(ctx, uriString, cacheFile);
            if (!cacheFile.exists()) return null;

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(cacheFile.getAbsolutePath(), bounds);

            int sample = 1;
            while (reqWidth > 0 && bounds.outWidth / (sample * 2) >= reqWidth && sample < 16) {
                sample *= 2;
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            return BitmapFactory.decodeFile(cacheFile.getAbsolutePath(), o);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void download(Context ctx, String uriString, File dest) {
        InputStream in = null;
        FileOutputStream out = null;
        try {
            if (uriString.startsWith("http")) {
                HttpURLConnection conn = (HttpURLConnection) new URL(uriString).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setInstanceFollowRedirects(true);
                in = new BufferedInputStream(conn.getInputStream());
            } else {
                in = ctx.getContentResolver().openInputStream(Uri.parse(uriString));
            }
            if (in == null) return;

            File tmp = new File(dest.getAbsolutePath() + ".tmp");
            out = new FileOutputStream(tmp);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            out.close();
            out = null;
            if (!tmp.renameTo(dest)) tmp.delete();
        } catch (Throwable ignored) {
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
            try { if (out != null) out.close(); } catch (Throwable ignored) { }
        }
    }
}
