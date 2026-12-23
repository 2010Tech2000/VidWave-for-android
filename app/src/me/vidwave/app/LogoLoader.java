package me.vidwave.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Loads the VidWave website logo (it changes through the year) and keeps it in
 * a small disk cache. When the site cannot be reached the bundled normal logo
 * stays in place.
 */
public class LogoLoader {
    private static final String TAG = "VidWaveLogo";
    private static final String HOME_URL = "https://vidwave.me/";
    private static final String CACHE_FILE = "logo_seasonal.png";
    private static final long RETRY_MS = 60L * 60L * 1000L;
    private static final int MAX_HTML = 500 * 1024;
    private static final int MAX_LOGO = 600 * 1024;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final List<WeakReference<ImageView>> views = new ArrayList<WeakReference<ImageView>>();
    private static Bitmap memBitmap;
    private static boolean fetching;
    private static Context appCtx;
    private static SSLSocketFactory customFactory;
    private static boolean customTried;

    private LogoLoader() {
    }

    public static void load(Activity a) {
        if (a == null) return;
        ImageView v = (ImageView) a.findViewById(R.id.headerLogo);
        if (v != null) load(v);
    }

    public static void load(ImageView view) {
        if (view == null) return;
        if (appCtx == null) appCtx = view.getContext().getApplicationContext();
        synchronized (views) {
            views.add(new WeakReference<ImageView>(view));
            if (views.size() > 24) views.remove(0);
        }
        if (memBitmap != null) {
            view.setImageBitmap(memBitmap);
            return;
        }
        File f = new File(appCtx.getFilesDir(), CACHE_FILE);
        if (f.exists()) {
            Bitmap b = decode(f);
            if (b != null) {
                memBitmap = b;
                view.setImageBitmap(b);
            }
        }
        long now = System.currentTimeMillis();
        SharedPreferences sp = appCtx.getSharedPreferences("vidwave_logo_v2", Context.MODE_PRIVATE);
        long last = sp.getLong("last_try", 0);
        if (!fetching && (last == 0 || now - last > RETRY_MS)) {
            fetching = true;
            sp.edit().putLong("last_try", now).commit();
            Thread t = new Thread(new Runnable() {
                public void run() {
                    Bitmap b = fetchLogo();
                    fetching = false;
                    if (b == null) return;
                    memBitmap = b;
                    saveCache(b);
                    main.post(new Runnable() {
                        public void run() {
                            applyToViews();
                        }
                    });
                }
            });
            t.setDaemon(true);
            t.start();
        }
    }

    private static void applyToViews() {
        final Bitmap b = memBitmap;
        if (b == null) return;
        synchronized (views) {
            for (int i = views.size() - 1; i >= 0; i--) {
                ImageView v = views.get(i).get();
                if (v == null) {
                    views.remove(i);
                } else {
                    v.setImageBitmap(b);
                }
            }
        }
    }

    private static Bitmap decode(File f) {
        try {
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Throwable t) {
            return null;
        }
    }

    private static void saveCache(Bitmap b) {
        if (appCtx == null) return;
        FileOutputStream fos = null;
        try {
            File tmp = new File(appCtx.getFilesDir(), CACHE_FILE + ".tmp");
            fos = new FileOutputStream(tmp);
            b.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
            fos = null;
            File f = new File(appCtx.getFilesDir(), CACHE_FILE);
            if (!tmp.renameTo(f)) {
                f.delete();
                tmp.renameTo(f);
            }
        } catch (Throwable ignored) {
            if (fos != null) {
                try {
                    fos.close();
                } catch (Exception e) {
                    // ignore
                }
            }
        }
    }

    private static Bitmap fetchLogo() {
        try {
            String html = fetchText(HOME_URL);
            if (html == null) return null;
            String logoUrl = findLogoUrl(html);
            if (logoUrl == null) return null;
            byte[] data = fetchBytes(logoUrl);
            if (data == null || data.length == 0) return null;
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (b != null) {
                Log.i(TAG, "seasonal logo loaded " + b.getWidth() + "x" + b.getHeight() + " from " + logoUrl);
            }
            return b;
        } catch (Throwable t) {
            Log.i(TAG, "logo fetch failed: " + t);
            return null;
        }
    }

    private static String findLogoUrl(String html) {
        String path = null;
        int i = html.indexOf("/u/site/logo");
        if (i >= 0) {
            int end = i;
            while (end < html.length()) {
                char ch = html.charAt(end);
                if (ch == '"' || ch == '\'' || ch == ')' || ch == '>' || ch == '<' || ch == ' ' || ch == '?') {
                    break;
                }
                end++;
            }
            if (end > i + 4) path = html.substring(i, end);
        }
        if (path == null) {
            int idx = html.indexOf("nwb-site-logo");
            if (idx < 0) idx = html.indexOf("alt=\"VidWave\"");
            if (idx >= 0) {
                int s = html.indexOf("src=\"", idx);
                if (s < 0 && idx > 400) s = html.indexOf("src=\"", idx - 400);
                if (s >= 0) {
                    int end = html.indexOf('"', s + 5);
                    if (end > s + 5) path = html.substring(s + 5, end);
                }
            }
        }
        if (path == null || path.length() == 0) return null;
        if (path.startsWith("//")) return "https:" + path;
        if (path.startsWith("/")) return "https://vidwave.me" + path;
        if (path.startsWith("http://") || path.startsWith("https://")) return path;
        return "https://vidwave.me/" + path;
    }

    private static String fetchText(String urlStr) throws Exception {
        String current = urlStr;
        for (int hop = 0; hop < 4; hop++) {
            HttpURLConnection c = open(current);
            try {
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null) return null;
                    current = new URL(new URL(current), loc).toString();
                    continue;
                }
                if (code != 200) return null;
                InputStream is = c.getInputStream();
                try {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = is.read(buf)) > 0 && bos.size() < MAX_HTML) bos.write(buf, 0, n);
                    return new String(bos.toByteArray(), "UTF-8");
                } finally {
                    is.close();
                }
            } finally {
                c.disconnect();
            }
        }
        return null;
    }

    private static byte[] fetchBytes(String urlStr) throws Exception {
        String current = urlStr;
        for (int hop = 0; hop < 4; hop++) {
            HttpURLConnection c = open(current);
            try {
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null) return null;
                    current = new URL(new URL(current), loc).toString();
                    continue;
                }
                if (code != 200) return null;
                InputStream is = c.getInputStream();
                try {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = is.read(buf)) > 0 && bos.size() < MAX_LOGO) bos.write(buf, 0, n);
                    return bos.toByteArray();
                } finally {
                    is.close();
                }
            } finally {
                c.disconnect();
            }
        }
        return null;
    }

    private static HttpURLConnection open(String urlStr) throws Exception {
        URL url = new URL(urlStr);
        URLConnection raw = url.openConnection();
        HttpURLConnection c = (HttpURLConnection) raw;
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) VidWave-Android/2.1");
        if (c instanceof HttpsURLConnection) {
            try {
                if (!customTried) {
                    customTried = true;
                    customFactory = buildSocketFactory(appCtx);
                }
                SSLSocketFactory base = customFactory;
                if (base == null) base = ((HttpsURLConnection) c).getSSLSocketFactory();
                if (base == null) base = (SSLSocketFactory) SSLSocketFactory.getDefault();
                ((HttpsURLConnection) c).setSSLSocketFactory(new Tls12Factory(base));
            } catch (Throwable ignored) {
                // old devices without TLS 1.2: the bundled logo stays
            }
        }
        return c;
    }

    /**
     * Trust store that also trusts the public ISRG Root X1 certificate (the
     * Let's Encrypt root). Old Android versions do not ship that root, so the
     * website logo could not be loaded there otherwise.
     */
    private static SSLSocketFactory buildSocketFactory(Context ctx) {
        if (ctx == null) return null;
        try {
            TrustManagerFactory sysTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            sysTmf.init((KeyStore) null);
            X509TrustManager sys = firstX509(sysTmf.getTrustManagers());
            X509TrustManager extra = null;
            InputStream is = ctx.getResources().openRawResource(R.raw.isrg_root_x1);
            try {
                CertificateFactory cf = CertificateFactory.getInstance("X.509");
                X509Certificate cert = (X509Certificate) cf.generateCertificate(is);
                KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
                ks.load(null, null);
                ks.setCertificateEntry("isrg_root_x1", cert);
                TrustManagerFactory extraTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                extraTmf.init(ks);
                extra = firstX509(extraTmf.getTrustManagers());
            } finally {
                is.close();
            }
            if (sys == null && extra == null) return null;
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, new TrustManager[]{new ExtraTrust(sys, extra)}, null);
            return sc.getSocketFactory();
        } catch (Throwable t) {
            Log.i(TAG, "custom trust store unavailable: " + t);
            return null;
        }
    }

    private static X509TrustManager firstX509(TrustManager[] list) {
        if (list == null) return null;
        for (int i = 0; i < list.length; i++) {
            if (list[i] instanceof X509TrustManager) return (X509TrustManager) list[i];
        }
        return null;
    }

    private static class ExtraTrust implements X509TrustManager {
        private final X509TrustManager sys;
        private final X509TrustManager extra;

        ExtraTrust(X509TrustManager sys, X509TrustManager extra) {
            this.sys = sys;
            this.extra = extra;
        }

        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            throw new CertificateException("Client certificates are not accepted.");
        }

        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            CertificateException first = null;
            if (sys != null) {
                try {
                    sys.checkServerTrusted(chain, authType);
                    return;
                } catch (CertificateException e) {
                    first = e;
                }
            }
            if (extra != null) {
                try {
                    extra.checkServerTrusted(chain, authType);
                    return;
                } catch (CertificateException e) {
                    if (first == null) first = e;
                }
            }
            if (first != null) throw first;
            throw new CertificateException("No trust manager available.");
        }

        public X509Certificate[] getAcceptedIssuers() {
            X509Certificate[] a = sys != null ? sys.getAcceptedIssuers() : new X509Certificate[0];
            X509Certificate[] b = extra != null ? extra.getAcceptedIssuers() : new X509Certificate[0];
            X509Certificate[] all = new X509Certificate[a.length + b.length];
            System.arraycopy(a, 0, all, 0, a.length);
            System.arraycopy(b, 0, all, a.length, b.length);
            return all;
        }
    }

    /** Lets TLS 1.2/1.1 be used on devices where it is supported but not on by default. */
    private static class Tls12Factory extends SSLSocketFactory {
        private final SSLSocketFactory base;

        Tls12Factory(SSLSocketFactory base) {
            this.base = base;
        }

        private Socket enable(Socket s) {
            if (s instanceof SSLSocket) {
                try {
                    SSLSocket ssl = (SSLSocket) s;
                    String[] sup = ssl.getSupportedProtocols();
                    if (sup != null) {
                        List<String> use = new ArrayList<String>();
                        boolean any = false;
                        for (int i = 0; i < sup.length; i++) {
                            String p = sup[i];
                            if ("TLSv1.2".equals(p) || "TLSv1.1".equals(p) || "TLSv1".equals(p) || "SSLv3".equals(p)) {
                                use.add(p);
                                if (!"TLSv1".equals(p) && !"SSLv3".equals(p)) any = true;
                            }
                        }
                        if (any && use.size() > 0) {
                            ssl.setEnabledProtocols(use.toArray(new String[use.size()]));
                        }
                    }
                } catch (Throwable ignored) {
                    // keep the default protocols
                }
            }
            return s;
        }

        public Socket createSocket() throws IOException {
            return enable(base.createSocket());
        }

        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return enable(base.createSocket(s, host, port, autoClose));
        }

        public Socket createSocket(String host, int port) throws IOException {
            return enable(base.createSocket(host, port));
        }

        public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
            return enable(base.createSocket(host, port, localHost, localPort));
        }

        public Socket createSocket(InetAddress host, int port) throws IOException {
            return enable(base.createSocket(host, port));
        }

        public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
            return enable(base.createSocket(address, port, localAddress, localPort));
        }

        public String[] getDefaultCipherSuites() {
            return base.getDefaultCipherSuites();
        }

        public String[] getSupportedCipherSuites() {
            return base.getSupportedCipherSuites();
        }
    }
}
