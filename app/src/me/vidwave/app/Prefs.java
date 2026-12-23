package me.vidwave.app;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    private static final String NAME = "vidwave";

    private Prefs() {
    }

    /** Loads the saved token into the API client. */
    public static void init(Context c) {
        Api.setToken(token(c));
    }

    public static String token(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("token", null);
    }

    public static String username(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("username", null);
    }

    public static boolean signedIn(Context c) {
        return token(c) != null;
    }

    public static void saveLogin(Context c, String username, String token) {
        SharedPreferences.Editor e = c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit();
        e.putString("username", username);
        e.putString("token", token);
        e.commit();
        Api.setToken(token);
    }

    public static void clearLogin(Context c) {
        SharedPreferences.Editor e = c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit();
        e.remove("username");
        e.remove("token");
        e.commit();
        Api.setToken(null);
    }

    /** The star rating (0-5) the user gave a video on this device. */
    public static int getVideoRating(Context c, String videoId) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getInt("vr_" + videoId, 0);
    }

    public static void setVideoRating(Context c, String videoId, int value) {
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
                .putInt("vr_" + videoId, value).commit();
    }

    /** Local like (1) or dislike (-1) of a comment; 0 means no vote. */
    public static int getCommentVote(Context c, String key) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getInt("cv_" + key, 0);
    }

    public static void setCommentVote(Context c, String key, int value) {
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
                .putInt("cv_" + key, value).commit();
    }

    /** Adds the "-From VidWave for android" tag to new comments. On by default. */
    public static boolean signatureEnabled(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean("sig", true);
    }

    public static void setSignatureEnabled(Context c, boolean enabled) {
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
                .putBoolean("sig", enabled).commit();
    }
}
