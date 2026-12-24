package me.vidwave.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Loads thumbnails off the UI thread, with a small memory cache and a disk cache.
 */
public class ThumbLoader {
    private static final int MAX_MEM = 24;

    private static final Map<String, Bitmap> memCache =
            new LinkedHashMap<String, Bitmap>(MAX_MEM, 0.75f, true) {
                private static final long serialVersionUID = 1L;

                protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
                    return size() > MAX_MEM;
                }
            };

    private static final ExecutorService pool = Executors.newFixedThreadPool(2);
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context appCtx;

    private ThumbLoader() {
    }

    public static void init(Context c) {
        if (appCtx == null) appCtx = c.getApplicationContext();
    }

    public static void load(final ImageView view, final String url, final int reqW, final int reqH) {
        load(view, url, reqW, reqH, 0);
    }

    /** Same as load(), but shows fallbackRes when the image cannot be loaded. */
    public static void load(final ImageView view, final String url, final int reqW, final int reqH, final int fallbackRes) {
        if (url == null || url.length() == 0) {
            view.setTag(null);
            if (fallbackRes != 0) view.setImageResource(fallbackRes);
            else view.setImageDrawable(null);
            return;
        }
        Object oldTag = view.getTag();
        if (url.equals(oldTag) && view.getDrawable() != null) return;
        view.setTag(url);
        Bitmap cached;
        synchronized (memCache) {
            cached = memCache.get(url);
        }
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        // Clear the old image so a recycled row does not show the wrong thumbnail.
        if (fallbackRes != 0) view.setImageResource(fallbackRes);
        else view.setImageDrawable(null);
        pool.execute(new Runnable() {
            public void run() {
                final Bitmap bmp = fetch(url, reqW, reqH);
                if (bmp == null) {
                    if (fallbackRes != 0) {
                        main.post(new Runnable() {
                            public void run() {
                                if (url.equals(view.getTag())) view.setImageResource(fallbackRes);
                            }
                        });
                    }
                    return;
                }
                synchronized (memCache) {
                    memCache.put(url, bmp);
                }
                main.post(new Runnable() {
                    public void run() {
                        Object tag = view.getTag();
                        if (url.equals(tag)) view.setImageBitmap(bmp);
                    }
                });
            }
        });
    }

    /** Drops the in-memory thumbnails and deletes the disk cache. */
    public static void clearCache(Context c) {
        synchronized (memCache) {
            memCache.clear();
        }
        try {
            File dir = new File(c.getApplicationContext().getCacheDir(), "thumbs");
            File[] files = dir.listFiles();
            if (files != null) {
                for (int i = 0; i < files.length; i++) files[i].delete();
            }
            dir.delete();
        } catch (Exception e) {
            // ignore
        }
    }

    private static Bitmap fetch(String url, int reqW, int reqH) {
        if (appCtx == null) return null;
        try {
            File cacheDir = new File(appCtx.getCacheDir(), "thumbs");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            File f = new File(cacheDir, safeName(url));
            if (!f.exists()) {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                try {
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(15000);
                    c.setRequestProperty("User-Agent", "VidWave-Android/1.0");
                    if (c.getResponseCode() != 200) return null;
                    InputStream is = c.getInputStream();
                    File tmp = new File(cacheDir, safeName(url) + ".tmp");
                    FileOutputStream fos = new FileOutputStream(tmp);
                    try {
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
                    } finally {
                        fos.close();
                        is.close();
                    }
                    if (!tmp.renameTo(f)) tmp.delete();
                } finally {
                    c.disconnect();
                }
            }
            if (!f.exists()) return null;
            return decode(f, reqW, reqH);
        } catch (Exception e) {
            return null;
        } catch (OutOfMemoryError e) {
            synchronized (memCache) {
                memCache.clear();
            }
            return null;
        }
    }

    private static Bitmap decode(File f, int reqW, int reqH) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int sample = 1;
        while (o.outWidth / (sample * 2) >= reqW && o.outHeight / (sample * 2) >= reqH) {
            sample *= 2;
        }
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        // RGB_565 halves the memory and speeds up drawing on old devices.
        o2.inPreferredConfig = Bitmap.Config.RGB_565;
        o2.inDither = false;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
    }

    private static String safeName(String url) {
        long h = 1125899906842597L;
        for (int i = 0; i < url.length(); i++) h = 31 * h + url.charAt(i);
        return Long.toHexString(h) + ".img";
    }
}
