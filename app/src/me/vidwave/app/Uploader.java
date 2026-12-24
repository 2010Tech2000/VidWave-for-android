package me.vidwave.app;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;

/**
 * Resumable video upload for the VidWave Data API.
 * Step 1 posts the video details and gets a secret upload address over HTTPS.
 * Step 2 sends the file in pieces with Content-Range and can continue after a
 * lost connection. Works on old Android versions (no java.net.HttpURLConnection
 * features newer than API 3).
 */
public class Uploader {
    public static final long MAX_SIZE = 200L * 1024L * 1024L;
    private static final String UPLOAD_START =
            "https://gdata.vidwave.me/resumable/feeds/api/users/default/uploads";
    private static final int CHUNK = 512 * 1024;
    private static final int CONNECT_TIMEOUT = 15000;
    private static final int READ_TIMEOUT = 45000;

    public static class Input {
        public String filePath = "";
        public String fileName = "";
        public long size;
        public String mime = "video/mp4";
        public String title = "";
        public String description = "";
        public String keywords = "";
        public String category = "Entertainment";
        public boolean isPrivate;
        public boolean unlisted;
    }

    public static class Result {
        public boolean ok;
        public boolean cancelled;
        public String error = "";
        public int status;
        public String videoId = "";
    }

    public interface Listener {
        void onStatus(String text);

        void onProgress(long sent, long total);
    }

    private static class Status {
        int code;
        long rangeNext = 0;
        String body = "";
    }

    private final Context ctx;
    private final Input in;
    private final Listener listener;
    private volatile boolean cancelled;
    private volatile HttpURLConnection active;

    public Uploader(Context context, Input input, Listener listener) {
        this.ctx = context.getApplicationContext();
        this.in = input;
        this.listener = listener;
    }

    public void cancel() {
        cancelled = true;
        HttpURLConnection c = active;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    public Result upload() {
        Result r = new Result();
        if (in == null) {
            r.error = "No video file selected.";
            return r;
        }
        String token = Prefs.token(ctx);
        if (token == null || token.length() == 0) {
            r.status = 401;
            r.error = "Sign in to upload a video.";
            return r;
        }
        File file = new File(in.filePath);
        long total = file.length();
        if (!file.isFile() || total <= 0) {
            r.error = "The video file could not be read.";
            return r;
        }
        if (total > MAX_SIZE) {
            r.status = 413;
            r.error = "The video is too large. The limit is 200 MB.";
            return r;
        }

        String uploadUrl;
        try {
            notifyStatus("Starting upload...");
            uploadUrl = startUpload(token, total);
        } catch (ApiException e) {
            r.status = e.status;
            r.error = e.getMessage();
            return r;
        }

        long offset = 0;
        int failures = 0;
        int stuck = 0;
        try {
            notifyStatus("Uploading...");
            while (true) {
                if (cancelled) {
                    r.cancelled = true;
                    return r;
                }
                if (offset >= total) {
                    notifyStatus("Finishing upload...");
                    Status s;
                    try {
                        s = queryStatus(token, uploadUrl, total);
                    } catch (IOException e) {
                        failures++;
                        if (failures > 3) {
                            r.error = "Network error while finishing the upload. Check My uploads before you try again.";
                            return r;
                        }
                        sleep(1200);
                        continue;
                    }
                    if (s.code == 200 || s.code == 201) {
                        r.ok = true;
                        r.status = s.code;
                        r.videoId = parseVideoId(s.body);
                        return r;
                    }
                    if (s.code == 308) {
                        long next = s.rangeNext;
                        if (next < 0) next = 0;
                        if (next > total) next = total;
                        if (next < total) {
                            offset = next;
                            failures = 0;
                            continue;
                        }
                        stuck++;
                        if (stuck > 2) {
                            r.status = s.code;
                            r.error = "VidWave did not confirm the upload. Check My uploads before you try again.";
                            return r;
                        }
                        sleep(1200);
                        continue;
                    }
                    r.status = s.code;
                    r.error = messageFor(s.code, s.body);
                    return r;
                }

                long end = Math.min(total, offset + CHUNK) - 1;
                int len = (int) (end - offset + 1);
                HttpURLConnection c = null;
                try {
                    c = open(uploadUrl, "PUT");
                    active = c;
                    addAuth(c, token);
                    c.setRequestProperty("Content-Type", in.mime);
                    c.setRequestProperty("Content-Range", "bytes " + offset + "-" + end + "/" + total);
                    c.setDoOutput(true);
                    c.setFixedLengthStreamingMode(len);

                    OutputStream os = c.getOutputStream();
                    InputStream is = openSource(in.filePath, offset);
                    byte[] buf = new byte[32768];
                    long copied = 0;
                    long lastReport = 0;
                    try {
                        while (copied < len) {
                            if (cancelled) {
                                r.cancelled = true;
                                return r;
                            }
                            int want = (int) Math.min(buf.length, len - copied);
                            int n = is.read(buf, 0, want);
                            if (n < 0) throw new IOException("The video file ended early.");
                            os.write(buf, 0, n);
                            copied += n;
                            long now = System.currentTimeMillis();
                            if (lastReport == 0 || now - lastReport >= 150 || copied == len) {
                                notifyProgress(offset + copied, total);
                                lastReport = now;
                            }
                        }
                        os.flush();
                    } finally {
                        closeQuietly(is);
                        closeQuietly(os);
                    }

                    int code = c.getResponseCode();
                    if (code == 308) {
                        long next = parseNextOffset(c.getHeaderField("Range"));
                        if (next < 0) next = 0;
                        if (next > total) next = total;
                        if (next <= offset) {
                            stuck++;
                            if (stuck >= 4) {
                                r.status = code;
                                r.error = "The upload did not move forward. Check My uploads and try again.";
                                return r;
                            }
                        } else {
                            stuck = 0;
                            failures = 0;
                        }
                        offset = next;
                        continue;
                    }
                    if (code == 200 || code == 201) {
                        String body = readAll(c.getInputStream());
                        r.ok = true;
                        r.status = code;
                        r.videoId = parseVideoId(body);
                        return r;
                    }
                    String errBody = readAll(c.getErrorStream());
                    r.status = code;
                    r.error = messageFor(code, errBody);
                    return r;
                } catch (IOException e) {
                    if (cancelled) {
                        r.cancelled = true;
                        return r;
                    }
                    failures++;
                    if (failures > 3) {
                        r.error = "Network error during upload. Check your connection and try again.";
                        return r;
                    }
                    notifyStatus("Connection lost. Checking upload...");
                    sleep(1200);
                    try {
                        Status s = queryStatus(token, uploadUrl, total);
                        if (s.code == 200 || s.code == 201) {
                            r.ok = true;
                            r.status = s.code;
                            r.videoId = parseVideoId(s.body);
                            return r;
                        }
                        if (s.code == 308) {
                            long next = s.rangeNext;
                            if (next < 0) next = 0;
                            if (next > total) next = total;
                            offset = next;
                            notifyStatus("Resuming upload...");
                            continue;
                        }
                        if (s.code >= 400 && s.code != 503) {
                            r.status = s.code;
                            r.error = messageFor(s.code, s.body);
                            return r;
                        }
                    } catch (IOException e2) {
                        // Try the file piece again from the last known offset.
                    }
                } finally {
                    if (c != null) {
                        active = null;
                        try {
                            c.disconnect();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        } catch (Throwable t) {
            if (cancelled) {
                r.cancelled = true;
            } else {
                r.error = "Upload failed. Try again.";
            }
            return r;
        }
    }

    private String startUpload(String token, long total) throws ApiException {
        HttpURLConnection c = null;
        try {
            c = open(UPLOAD_START, "POST");
            active = c;
            addAuth(c, token);
            c.setRequestProperty("Content-Type", "application/atom+xml; charset=UTF-8");
            c.setRequestProperty("X-Upload-Content-Type", in.mime);
            c.setRequestProperty("X-Upload-Content-Length", String.valueOf(total));
            byte[] body = buildEntry().getBytes("UTF-8");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(body.length);
            OutputStream os = c.getOutputStream();
            try {
                os.write(body);
                os.flush();
            } finally {
                closeQuietly(os);
            }
            int code = c.getResponseCode();
            if (code == 200 || code == 201) {
                String location = c.getHeaderField("Location");
                if (location != null && location.length() > 0) {
                    return resolveLocation(c.getURL().toString(), location);
                }
                throw new ApiException(code, "VidWave did not return an upload address.");
            }
            String err = readAll(c.getErrorStream());
            throw new ApiException(code, messageFor(code, err));
        } catch (IOException e) {
            throw new ApiException(0, "Network error. Check your connection and try again.");
        } finally {
            if (c != null) {
                active = null;
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private Status queryStatus(String token, String uploadUrl, long total) throws IOException {
        HttpURLConnection c = null;
        try {
            c = open(uploadUrl, "PUT");
            active = c;
            addAuth(c, token);
            c.setRequestProperty("Content-Type", in.mime);
            c.setRequestProperty("Content-Range", "bytes */" + total);
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(0);
            OutputStream os = c.getOutputStream();
            closeQuietly(os);
            int code = c.getResponseCode();
            Status s = new Status();
            s.code = code;
            if (code == 200 || code == 201) {
                s.body = readAll(c.getInputStream());
            } else if (code == 308) {
                s.rangeNext = parseNextOffset(c.getHeaderField("Range"));
            } else {
                s.body = readAll(c.getErrorStream());
            }
            return s;
        } finally {
            if (c != null) {
                active = null;
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private HttpURLConnection open(String urlStr, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setConnectTimeout(CONNECT_TIMEOUT);
        c.setReadTimeout(READ_TIMEOUT);
        c.setRequestMethod(method);
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "VidWave-Android/1.0");
        if (c instanceof HttpsURLConnection) {
            LogoLoader.configureHttps((HttpsURLConnection) c, ctx);
        }
        return c;
    }

    private static void addAuth(HttpURLConnection c, String token) {
        c.setRequestProperty("Authorization", "GoogleLogin auth=" + token);
    }

    private static InputStream openSource(String path, long offset) throws IOException {
        InputStream is = new FileInputStream(path);
        long left = offset;
        try {
            while (left > 0) {
                long n = is.skip(left);
                if (n > 0) {
                    left -= n;
                } else if (is.read() >= 0) {
                    left--;
                } else {
                    throw new IOException("The video file ended early.");
                }
            }
            return is;
        } catch (IOException e) {
            closeQuietly(is);
            throw e;
        }
    }

    private String buildEntry() {
        StringBuilder sb = new StringBuilder();
        sb.append("<entry xmlns=\"http://www.w3.org/2005/Atom\"")
                .append(" xmlns:media=\"http://search.yahoo.com/mrss/\"")
                .append(" xmlns:yt=\"http://gdata.youtube.com/schemas/2007\">");
        sb.append("<media:group>");
        sb.append("<media:title>").append(esc(limit(in.title, 100))).append("</media:title>");
        sb.append("<media:description>").append(esc(limit(in.description, 500))).append("</media:description>");
        String kw = in.keywords == null ? "" : in.keywords.trim();
        if (kw.length() > 0) {
            sb.append("<media:keywords>").append(esc(limit(kw, 128))).append("</media:keywords>");
        }
        String cat = in.category == null || in.category.length() == 0 ? "Entertainment" : in.category;
        sb.append("<media:category scheme=\"http://gdata.youtube.com/schemas/2007/categories.cat\">")
                .append(esc(cat)).append("</media:category>");
        if (in.isPrivate) sb.append("<yt:private/>");
        sb.append("</media:group>");
        if (in.unlisted) {
            sb.append("<yt:accessControl action=\"list\" permission=\"denied\"/>");
        }
        sb.append("</entry>");
        return sb.toString();
    }

    private static String limit(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, max);
    }

    private static String esc(String s) {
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

    private static String resolveLocation(String base, String location) {
        try {
            return new URL(new URL(base), location).toString();
        } catch (Exception e) {
            return location;
        }
    }

    private static long parseNextOffset(String range) {
        if (range == null) return 0;
        String s = range.trim();
        int eq = s.indexOf('=');
        if (eq >= 0) s = s.substring(eq + 1).trim();
        int comma = s.indexOf(',');
        if (comma >= 0) s = s.substring(0, comma).trim();
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash).trim();
        int dash = s.indexOf('-');
        if (dash < 0 || dash + 1 >= s.length()) return -1;
        try {
            return Long.parseLong(s.substring(dash + 1).trim()) + 1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static String parseVideoId(String body) {
        try {
            XmlNode root = XmlNode.parse(body);
            if (root != null) {
                String id = root.childText("id");
                if (id != null) {
                    int idx = id.indexOf("video:");
                    if (idx >= 0) return id.substring(idx + 6);
                    int slash = id.lastIndexOf('/');
                    if (slash >= 0 && slash + 1 < id.length()) return id.substring(slash + 1);
                }
                XmlNode group = root.child("group");
                if (group != null) {
                    String vid = group.childText("videoid");
                    if (vid != null && vid.length() > 0) return vid;
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static String messageFor(int code, String body) {
        String reason = extractReason(body);
        switch (code) {
            case 400:
                return reason.length() > 0 ? reason : "VidWave did not accept the upload details.";
            case 401:
                return "Your sign-in expired. Sign in again.";
            case 403:
                return reason.length() > 0 ? reason
                        : "VidWave does not allow this upload. Check your account and upload limits.";
            case 404:
                return "The upload address is no longer valid. Start the upload again.";
            case 409:
                return reason.length() > 0 ? reason : "VidWave cannot accept the upload right now. Try again.";
            case 413:
                return "The video is too large. The limit is 200 MB.";
            case 422:
                return reason.length() > 0 ? reason
                        : "VidWave did not accept this video. Use an MP4 or MOV file under 30 minutes.";
            case 429:
                return "Upload limit reached. Try again later.";
            case 503:
                return "VidWave is busy. Try again in a moment.";
            default:
                if (reason.length() > 0) return reason;
                return "VidWave returned an error (" + code + ").";
        }
    }

    /** Reads a short error reason from a GData error document. */
    private static String extractReason(String body) {
        if (body == null || body.length() == 0) return "";
        try {
            XmlNode root = XmlNode.parse(body);
            if (root == null) return "";
            String reason = findText(root, "internalReason");
            if (reason.length() == 0) reason = findText(root, "reason");
            if (reason.length() == 0) reason = findText(root, "message");
            return reason.trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String findText(XmlNode node, String name) {
        if (node == null) return "";
        if (name.equals(node.name) && node.text != null) return node.text;
        int n = node.children.size();
        for (int i = 0; i < n; i++) {
            String t = findText(node.children.get(i), name);
            if (t.length() > 0) return t;
        }
        return "";
    }

    private void notifyStatus(String text) {
        if (listener != null && !cancelled) listener.onStatus(text);
    }

    private void notifyProgress(long sent, long total) {
        if (listener != null && !cancelled) listener.onProgress(sent, total);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private static String readAll(InputStream is) throws IOException {
        if (is == null) return "";
        try {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            closeQuietly(is);
        }
    }

    private static void closeQuietly(InputStream is) {
        if (is != null) {
            try {
                is.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static void closeQuietly(OutputStream os) {
        if (os != null) {
            try {
                os.close();
            } catch (Exception ignored) {
            }
        }
    }
}
