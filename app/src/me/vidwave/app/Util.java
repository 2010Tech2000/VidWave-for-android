package me.vidwave.app;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class Util {
    private Util() {
    }

    public static int dp(Context c, int value) {
        return (int) (value * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Escapes text for an XML element body. */
    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '&') sb.append("&amp;");
            else if (ch == '<') sb.append("&lt;");
            else if (ch == '>') sb.append("&gt;");
            else if (ch == '"') sb.append("&quot;");
            else if (ch == '\'') sb.append("&apos;");
            else sb.append(ch);
        }
        return sb.toString();
    }

    public static String formatCount(long n) {
        String s = Long.toString(n);
        StringBuilder sb = new StringBuilder();
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) sb.append(',');
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    public static String formatViews(long views) {
        return formatCount(views) + (views == 1 ? " view" : " views");
    }

    public static String formatRating(double rating) {
        int x = (int) (rating * 10 + 0.5);
        return (x / 10) + "." + (x % 10);
    }

    public static String formatDuration(int seconds) {
        if (seconds <= 0) return "";
        int h = seconds / 3600;
        int m = (seconds % 3600) / 60;
        int s = seconds % 60;
        if (h > 0) return h + ":" + two(m) + ":" + two(s);
        return m + ":" + two(s);
    }

    private static String two(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    public static String formatDate(String iso) {
        if (iso == null || iso.length() < 10) return "";
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            String cut = iso.length() > 19 ? iso.substring(0, 19) : iso;
            Date d = in.parse(cut);
            SimpleDateFormat out = new SimpleDateFormat("MMM d, yyyy", Locale.US);
            return out.format(d);
        } catch (Exception e) {
            return iso.length() >= 10 ? iso.substring(0, 10) : iso;
        }
    }
}
