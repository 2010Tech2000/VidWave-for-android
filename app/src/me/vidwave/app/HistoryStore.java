package me.vidwave.app;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Watched videos kept on the device. The VidWave API does not keep a watch
 * history for apps, so the app remembers the last videos watched locally.
 */
public class HistoryStore {
    private static final String FILE = "history.dat";
    private static final int MAX = 50;
    private static final String SEP = "\t";

    private HistoryStore() {
    }

    public static synchronized void add(Context c, Video v) {
        if (v == null || v.id == null || v.id.length() == 0) return;
        List<Video> list = load(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (v.id.equals(list.get(i).id)) list.remove(i);
        }
        Video copy = new Video();
        copy.id = v.id;
        copy.title = v.title;
        copy.uploader = v.uploader;
        copy.thumbSmall = v.thumbSmall;
        copy.duration = v.duration;
        copy.views = v.views;
        list.add(0, copy);
        while (list.size() > MAX) list.remove(list.size() - 1);
        save(c, list);
    }

    public static synchronized List<Video> load(Context c) {
        List<Video> out = new ArrayList<Video>();
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return out;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split(SEP);
                if (p.length < 5) continue;
                Video v = new Video();
                v.id = dec(p[0]);
                v.title = dec(p[1]);
                v.uploader = dec(p[2]);
                v.thumbSmall = dec(p[3]);
                try {
                    v.duration = Integer.parseInt(p[4]);
                } catch (Exception e) {
                    v.duration = 0;
                }
                if (p.length > 5) {
                    try {
                        v.views = Long.parseLong(p[5]);
                    } catch (Exception e) {
                        v.views = 0;
                    }
                }
                if (v.id.length() > 0) out.add(v);
            }
        } catch (Exception e) {
            // ignore broken file
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Exception e) {
                    // ignore
                }
            }
        }
        return out;
    }

    public static synchronized void clear(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (f.exists()) f.delete();
    }

    private static void save(Context c, List<Video> list) {
        OutputStreamWriter w = null;
        try {
            File tmp = new File(c.getFilesDir(), FILE + ".tmp");
            w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8");
            for (int i = 0; i < list.size(); i++) {
                Video v = list.get(i);
                w.write(enc(v.id));
                w.write(SEP);
                w.write(enc(v.title));
                w.write(SEP);
                w.write(enc(v.uploader));
                w.write(SEP);
                w.write(enc(v.thumbSmall));
                w.write(SEP);
                w.write(Integer.toString(v.duration));
                w.write(SEP);
                w.write(Long.toString(v.views));
                w.write("\n");
            }
            w.close();
            w = null;
            File f = new File(c.getFilesDir(), FILE);
            if (!tmp.renameTo(f)) {
                f.delete();
                tmp.renameTo(f);
            }
        } catch (Exception e) {
            if (w != null) {
                try {
                    w.close();
                } catch (Exception ex) {
                    // ignore
                }
            }
        }
    }

    private static String enc(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static String dec(String s) {
        if (s == null || s.length() == 0) return "";
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
