package me.vidwave.app;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Client for the VidWave Data API (GData 2, Atom XML over plain HTTP).
 */
public class Api {
    public static final String BASE = "http://gdata.vidwave.me";
    public static final String SOURCE = "VidWaveAndroid";
    private static final String UA = "VidWave-Android/1.0";

    private static String sToken;

    private Api() {
    }

    public static void setToken(String token) {
        sToken = token;
    }

    public static String token() {
        return sToken;
    }

    /** Builds path + query. Pass name, value pairs; null values are skipped. */
    public static String url(String path, String... kv) {
        StringBuilder sb = new StringBuilder(path);
        boolean first = path.indexOf('?') < 0;
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i + 1] == null) continue;
            sb.append(first ? '?' : '&');
            first = false;
            sb.append(enc(kv[i])).append('=').append(enc(kv[i + 1]));
        }
        return sb.toString();
    }

    /** Encodes one URL path segment. */
    public static String seg(String s) {
        return enc(s == null ? "" : s).replace("+", "%20");
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    /** Signs in with an app password. Returns the auth token. */
    public static String login(String email, String password) throws ApiException {
        HttpURLConnection c = null;
        try {
            c = open(BASE + "/accounts/ClientLogin", "POST", "application/x-www-form-urlencoded");
            String body = "Email=" + enc(email) + "&Passwd=" + enc(password)
                    + "&service=youtube&source=" + SOURCE;
            write(c, body);
            int code = c.getResponseCode();
            String text = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            if (code == 200) {
                String[] lines = text.split("\n");
                for (int i = 0; i < lines.length; i++) {
                    String line = lines[i].trim();
                    if (line.startsWith("Auth=")) return line.substring(5);
                }
                throw new ApiException(code, "Sign-in failed. Try again.");
            }
            throw new ApiException(code, loginMessage(text, code));
        } catch (IOException e) {
            throw new ApiException(0, "Network error. Check your connection and try again.");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Reads a feed or entry. Sends the token when one is set. */
    public static String get(String path) throws ApiException {
        HttpURLConnection c = null;
        try {
            c = open(BASE + path, "GET", null);
            if (sToken != null) c.setRequestProperty("Authorization", "GoogleLogin auth=" + sToken);
            c.setRequestProperty("Accept", "application/atom+xml, text/xml, */*");
            int code = c.getResponseCode();
            String text = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            if (code == 200) return text;
            throw new ApiException(code, httpMessage(code));
        } catch (IOException e) {
            throw new ApiException(0, "Network error. Check your connection and try again.");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Posts an Atom entry. Returns the response body. */
    public static String post(String path, String atomXml) throws ApiException {
        HttpURLConnection c = null;
        try {
            c = open(BASE + path, "POST", "application/atom+xml; charset=UTF-8");
            if (sToken != null) c.setRequestProperty("Authorization", "GoogleLogin auth=" + sToken);
            write(c, atomXml);
            int code = c.getResponseCode();
            String text = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            if (code == 200 || code == 201) return text;
            throw new ApiException(code, httpMessage(code));
        } catch (IOException e) {
            throw new ApiException(0, "Network error. Check your connection and try again.");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /**
     * Deletes a resource. Uses POST with X-HTTP-Method-Override so that it
     * also works on very old Android versions without DELETE support.
     */
    public static String delete(String path) throws ApiException {
        HttpURLConnection c = null;
        try {
            c = open(BASE + path, "POST", null);
            if (sToken != null) c.setRequestProperty("Authorization", "GoogleLogin auth=" + sToken);
            c.setRequestProperty("X-HTTP-Method-Override", "DELETE");
            write(c, "");
            int code = c.getResponseCode();
            String text = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            if (code == 200 || code == 204) return text;
            throw new ApiException(code, httpMessage(code));
        } catch (IOException e) {
            throw new ApiException(0, "Network error. Check your connection and try again.");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static HttpURLConnection open(String fullUrl, String method, String contentType) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(fullUrl).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestMethod(method);
        c.setRequestProperty("User-Agent", UA);
        if (contentType != null) c.setRequestProperty("Content-Type", contentType);
        return c;
    }

    private static void write(HttpURLConnection c, String body) throws IOException {
        byte[] data = body.getBytes("UTF-8");
        c.setDoOutput(true);
        c.setFixedLengthStreamingMode(data.length);
        OutputStream os = c.getOutputStream();
        try {
            os.write(data);
            os.flush();
        } finally {
            os.close();
        }
    }

    private static String readAll(InputStream is) throws IOException {
        if (is == null) return "";
        BufferedReader r = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[2048];
        int n;
        while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        r.close();
        return sb.toString();
    }

    private static String loginMessage(String body, int code) {
        boolean bad = body != null && body.indexOf("BadAuthentication") >= 0;
        boolean many = body != null && body.indexOf("TooManyAttempts") >= 0;
        if (bad && many) return "Too many wrong attempts. Wait and try again.";
        if (bad) return "Wrong user name or app password.";
        if (many || code == 429) return "Too many attempts. Wait and try again.";
        if (code == 503) return "VidWave is busy. Try again in a moment.";
        if (code == 403) return "Sign-in failed. Check your user name and app password.";
        return httpMessage(code);
    }

    public static String httpMessage(int code) {
        switch (code) {
            case 400: return "VidWave did not accept the request.";
            case 401: return "Your sign-in expired. Sign in again.";
            case 403: return "VidWave does not allow that action.";
            case 404: return "Not found, or not visible to you.";
            case 405: return "That action is not supported.";
            case 409: return "VidWave cannot do that.";
            case 429: return "Too many actions. Wait a minute and try again.";
            case 503: return "VidWave is busy. Try again in a moment.";
            default: return "VidWave returned an error (" + code + ").";
        }
    }
}
