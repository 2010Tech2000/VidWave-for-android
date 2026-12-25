package me.vidwave.app;

import android.app.Activity;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Shared video player logic. It drives the controls in res/layout/player_ui.xml
 * and works inline (inside the watch page) and full screen.
 */
public class PlayerController {
    public static final int MODE_INLINE = 0;
    public static final int MODE_FULLSCREEN = 1;
    private static final String TAG = "VidWavePlayer";
    private static final int TICK = 250;
    private static final int HIDE_DELAY = 3500;
    private static final int SEEK_HOLD = 1300;
    private static final int FADE_MS = 180;
    /** How many times playback is resumed by itself before an error is shown. */
    private static final int MAX_RECOVER = 3;
    /** A stream that ends this much before its end was cut off by the network. */
    private static final int EARLY_END_MS = 5000;
    /** Show the loading circle, then reopen the video, when it stands still this long. */
    private static final int STALL_SHOW_MS = 1500;
    private static final int STALL_REOPEN_MS = 15000;
    // MediaPlayer error codes. The constants only exist since Android 4.2.
    private static final int ERR_MALFORMED = -1007;
    private static final int ERR_UNSUPPORTED = -1010;

    public interface Listener {
        void onFullscreenClick(int position, boolean playing);

        void onExitClick(int position, boolean playing);
    }

    private final Activity activity;
    private int mode;
    private final View root;
    private final VideoView vv;
    private final ProgressBar buffer;
    private final View top;
    private final View bottom;
    private final View center;
    private final View errorBox;
    private final ImageButton playBtn;
    private final ImageButton barPlayBtn;
    private final ImageButton fullBtn;
    private final ImageButton backBtn;
    private final SeekBar seek;
    private final TextView posView;
    private final TextView durView;
    private final TextView titleView;
    private final TextView errorText;
    private Listener listener;

    private String url;
    private MediaPlayer media;
    private int startPos;
    /** Last known position. The player itself forgets it when it is reopened. */
    private int lastPos;
    private int recoverCount;
    private int recoverPos;
    private boolean hostPaused;
    private int stallPos;
    private int stallBuffer;
    private long stallPosSince;
    private long stallSince;
    private boolean autoPlayOnPrepare = true;
    private boolean started;
    private boolean prepared;
    private boolean wantPlaying;
    private boolean userPaused;
    private boolean completed;
    private boolean seeking;
    private boolean destroyed;
    private boolean controlsVisible = true;
    private int fadeGen;
    private boolean wasPlaying;
    private int pausedSeek = -1;
    private int pendingSeek = -1;
    private long seekHoldUntil;
    private int videoW;
    private int videoH;
    private boolean localTried;
    private String localPath;

    private final Handler handler = new Handler();

    private final Runnable ticker = new Runnable() {
        public void run() {
            if (destroyed) return;
            updateProgress();
            checkStall();
            if (prepared) handler.postDelayed(this, TICK);
        }
    };

    private final Runnable hider = new Runnable() {
        public void run() {
            if (!destroyed && prepared && wantPlaying && !seeking) setControlsVisible(false);
        }
    };

    private final Runnable reloader = new Runnable() {
        public void run() {
            if (!destroyed) load();
        }
    };

    public PlayerController(Activity activity, View root, int mode) {
        this.activity = activity;
        this.root = root;
        this.mode = mode;
        vv = (VideoView) root.findViewById(R.id.playerVideo);
        buffer = (ProgressBar) root.findViewById(R.id.playerBuffer);
        top = root.findViewById(R.id.playerTop);
        bottom = root.findViewById(R.id.playerBottom);
        center = root.findViewById(R.id.playerCenter);
        errorBox = root.findViewById(R.id.playerError);
        playBtn = (ImageButton) root.findViewById(R.id.playerPlay);
        barPlayBtn = (ImageButton) root.findViewById(R.id.playerBarPlay);
        fullBtn = (ImageButton) root.findViewById(R.id.playerFull);
        backBtn = (ImageButton) root.findViewById(R.id.playerBack);
        seek = (SeekBar) root.findViewById(R.id.playerSeek);
        posView = (TextView) root.findViewById(R.id.playerPos);
        durView = (TextView) root.findViewById(R.id.playerDur);
        titleView = (TextView) root.findViewById(R.id.playerTitle);
        errorText = (TextView) root.findViewById(R.id.playerErrorText);
        Button retryButton = (Button) root.findViewById(R.id.playerRetry);

        fullBtn.setImageResource(mode == MODE_FULLSCREEN
                ? R.drawable.ic_fullscreen_exit : R.drawable.ic_fullscreen);
        if (mode == MODE_INLINE) {
            top.setVisibility(View.GONE);
        }

        root.findViewById(R.id.playerTap).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onScreenTap();
            }
        });
        backBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onExitClick(getPosition(), isPlaying());
            }
        });
        fullBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (listener == null) return;
                if (PlayerController.this.mode == MODE_FULLSCREEN) listener.onExitClick(getPosition(), isPlaying());
                else listener.onFullscreenClick(getPosition(), isPlaying());
            }
        });
        playBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                togglePlay();
            }
        });
        barPlayBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                togglePlay();
            }
        });
        retryButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                retry();
            }
        });
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && prepared) {
                    int dur = vv.getDuration();
                    if (dur > 0) posView.setText(formatTime((long) progress * dur / 1000));
                }
            }

            public void onStartTrackingTouch(SeekBar sb) {
                seeking = true;
                handler.removeCallbacks(hider);
            }

            public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                if (prepared) {
                    int dur = vv.getDuration();
                    if (dur > 0) {
                        int target = (int) ((long) sb.getProgress() * dur / 1000);
                        doSeek(target);
                        posView.setText(formatTime(target));
                    }
                    updatePlayIcon();
                    scheduleHide();
                }
            }
        });

        vv.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            public void onPrepared(MediaPlayer mp) {
                onVideoPrepared(mp);
            }
        });
        vv.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            public void onCompletion(MediaPlayer mp) {
                onVideoCompleted();
            }
        });
        vv.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            public boolean onError(MediaPlayer mp, int what, int extra) {
                onVideoError(what, extra);
                return true;
            }
        });
        // Android destroys the surface when another screen covers this one, and
        // VideoView then closes the video and opens it again from the start.
        vv.getHolder().addCallback(new SurfaceHolder.Callback() {
            public void surfaceCreated(SurfaceHolder holder) {
            }

            public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
            }

            public void surfaceDestroyed(SurfaceHolder holder) {
                onSurfaceLost();
            }
        });
        root.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    public void onGlobalLayout() {
                        refreshAspect();
                    }
                });
    }

    /** Switches the same player between the inline box and full screen. */
    public void setMode(int newMode) {
        mode = newMode;
        fullBtn.setImageResource(mode == MODE_FULLSCREEN
                ? R.drawable.ic_fullscreen_exit : R.drawable.ic_fullscreen);
        setControlsVisible(controlsVisible);
    }

    public void showControls() {
        setControlsVisible(true);
        scheduleHide();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setTitle(String title) {
        if (title != null && title.length() > 0) {
            titleView.setText(title);
            titleView.setVisibility(View.VISIBLE);
        } else {
            titleView.setVisibility(View.GONE);
        }
    }

    public boolean isStarted() {
        return started;
    }

    public boolean isPrepared() {
        return prepared;
    }

    public boolean isPlaying() {
        return prepared && wantPlaying && !completed;
    }

    public int getPosition() {
        if (prepared) {
            if (completed) return vv.getDuration();
            if (!wantPlaying && pausedSeek >= 0) return pausedSeek;
            return currentPosition();
        }
        return startPos;
    }

    /** True when the video is playing or will play as soon as it has loaded. */
    public boolean wantsToPlay() {
        return prepared ? isPlaying() : autoPlayOnPrepare;
    }

    /** VideoView reports 0 while it is not ready, so 0 never replaces a known position. */
    private int currentPosition() {
        int pos = vv.getCurrentPosition();
        if (pos > 0) lastPos = pos;
        return lastPos;
    }

    /** VideoView has closed the video. It opens it again when the surface is back. */
    private void onSurfaceLost() {
        if (destroyed || !prepared) return;
        startPos = completed ? 0 : (pausedSeek >= 0 ? pausedSeek : lastPos);
        autoPlayOnPrepare = wantPlaying && !completed;
        Log.i(TAG, "surface lost at " + startPos + ", play=" + autoPlayOnPrepare);
        showLoading();
    }

    /** Loads a video. startAt is in milliseconds. */
    public void setSource(String url, int startAt, boolean autoPlay) {
        deleteLocalFile();
        this.localTried = false;
        this.localPath = null;
        this.url = url;
        this.startPos = startAt < 0 ? 0 : startAt;
        this.autoPlayOnPrepare = autoPlay;
        this.recoverCount = 0;
        this.started = true;
        load();
    }

    private void load() {
        handler.removeCallbacks(reloader);
        showLoading();
        Uri source;
        if (localPath != null) source = Uri.fromFile(new File(localPath));
        else source = Uri.parse(url);
        vv.setVideoURI(source);
        vv.requestFocus();
    }

    /** Resets the controls while the video is being opened at startPos. */
    private void showLoading() {
        handler.removeCallbacks(ticker);
        lastPos = startPos;
        stallSince = 0;
        media = null;
        prepared = false;
        completed = false;
        seeking = false;
        userPaused = false;
        wantPlaying = false;
        pausedSeek = -1;
        pendingSeek = -1;
        buffer.setVisibility(View.VISIBLE);
        errorBox.setVisibility(View.GONE);
        center.setVisibility(View.GONE);
        seek.setEnabled(false);
        if (startPos <= 0) {
            seek.setProgress(0);
            seek.setSecondaryProgress(0);
            durView.setText("0:00");
        }
        posView.setText(formatTime(startPos));
        playBtn.setImageResource(R.drawable.ic_play);
        barPlayBtn.setImageResource(R.drawable.ic_play);
        setControlsVisible(true);
        handler.removeCallbacks(hider);
    }

    private void onVideoPrepared(MediaPlayer mp) {
        if (destroyed) return;
        media = mp;
        prepared = true;
        completed = false;
        userPaused = false;
        wantPlaying = autoPlayOnPrepare;
        pausedSeek = -1;
        pendingSeek = -1;
        buffer.setVisibility(View.GONE);
        errorBox.setVisibility(View.GONE);
        seek.setEnabled(true);
        videoW = mp.getVideoWidth();
        videoH = mp.getVideoHeight();
        refreshAspect();
        int dur = mp.getDuration();
        if (dur > 0) durView.setText(formatTime(dur));
        if (startPos > 0 && dur > 0 && startPos < dur) {
            pendingSeek = startPos;
            seekHoldUntil = System.currentTimeMillis() + SEEK_HOLD;
            seekPlayer(startPos);
            if (!wantPlaying) pausedSeek = startPos;
            lastPos = startPos;
            posView.setText(formatTime(startPos));
            seek.setProgress((int) ((long) startPos * 1000 / dur));
        } else {
            lastPos = 0;
        }
        startPos = 0;
        // While the screen is in the background, onHostResume() starts it later.
        if (hostPaused) wasPlaying = wantPlaying;
        else if (wantPlaying) vv.start();
        updatePlayIcon();
        setControlsVisible(true);
        startTicker();
        if (wantPlaying) scheduleHide();
    }

    private void onVideoCompleted() {
        int total = prepared ? vv.getDuration() : 0;
        // Old Android versions report a dropped connection as the end of the video.
        // If it ends at the same place again, the file really is that short.
        if (total > 0 && lastPos < total - EARLY_END_MS
                && (recoverCount == 0 || lastPos > recoverPos + 1000)
                && recover("ended early at " + lastPos + " of " + total)) {
            return;
        }
        completed = true;
        userPaused = false;
        wantPlaying = false;
        pausedSeek = -1;
        pendingSeek = -1;
        handler.removeCallbacks(hider);
        int dur = prepared ? vv.getDuration() : 0;
        if (dur > 0) {
            durView.setText(formatTime(dur));
            posView.setText(formatTime(dur));
            seek.setProgress(1000);
            seek.setSecondaryProgress(1000);
        }
        playBtn.setImageResource(R.drawable.ic_play);
        barPlayBtn.setImageResource(R.drawable.ic_play);
        setControlsVisible(true);
    }

    /** Opens the video again where it stopped. Returns false when it has tried enough. */
    private boolean recover(String reason) {
        if (recoverCount >= MAX_RECOVER) return false;
        recoverCount++;
        if (prepared) {
            startPos = pausedSeek >= 0 ? pausedSeek : lastPos;
            autoPlayOnPrepare = wantPlaying;
        }
        recoverPos = startPos;
        Log.w(TAG, reason + ", try " + recoverCount + " from " + startPos);
        showLoading();
        handler.removeCallbacks(reloader);
        handler.postDelayed(reloader, 1000L * recoverCount);
        return true;
    }

    /** Without a network the player can wait forever and never report an error. */
    private void checkStall() {
        if (!prepared) return;
        if (!wantPlaying || completed || hostPaused || seeking) {
            stallSince = 0;
            buffer.setVisibility(View.GONE);
            return;
        }
        long now = SystemClock.uptimeMillis();
        int pos = vv.getCurrentPosition();
        int loaded = vv.getBufferPercentage();
        if (stallSince == 0 || pos != stallPos) {
            stallPos = pos;
            stallPosSince = now;
            stallBuffer = loaded;
            stallSince = now;
            buffer.setVisibility(View.GONE);
            return;
        }
        if (now - stallPosSince > STALL_SHOW_MS) buffer.setVisibility(View.VISIBLE);
        if (loaded != stallBuffer) {
            // Slow, but the video is still loading.
            stallBuffer = loaded;
            stallSince = now;
        }
        if (now - stallSince < STALL_REOPEN_MS) return;
        stallSince = 0;
        int total = vv.getDuration();
        if (total > 0 && pos >= total - 1500) {
            onVideoCompleted();
        } else if (!recover("no progress")) {
            vv.stopPlayback();
            showPlaybackError("The video stopped loading.\nCheck your connection and try again.");
        }
    }

    private void onVideoError(int what, int extra) {
        if (destroyed) return;
        Log.w(TAG, "error " + what + ", " + extra + " at " + (prepared ? lastPos : startPos)
                + ", Android " + Build.VERSION.SDK_INT + ", " + url);
        int pos = prepared ? lastPos : startPos;
        // Old Android versions often fail on HTTP streams. Download the file
        // and try it from the cache once before showing an error.
        if (!localTried && Build.VERSION.SDK_INT <= 10
                && url != null && url.startsWith("http")) {
            localTried = true;
            downloadAndPlay(pos);
            return;
        }
        boolean badFile = extra == ERR_UNSUPPORTED || extra == ERR_MALFORMED;
        if (!badFile && recover("playback failed")) return;
        showPlaybackError(badFile
                ? "This device cannot play this video."
                : "Cannot play this video.\nCheck your connection and try again.\n"
                        + "If no video plays, restart your device. (" + what + ", " + extra + ")");
    }

    private void showPlaybackError(String message) {
        // Retry continues from the place where the video stopped.
        if (prepared) {
            startPos = pausedSeek >= 0 ? pausedSeek : lastPos;
        }
        prepared = false;
        wantPlaying = false;
        pausedSeek = -1;
        pendingSeek = -1;
        buffer.setVisibility(View.GONE);
        center.setVisibility(View.GONE);
        handler.removeCallbacks(hider);
        handler.removeCallbacks(ticker);
        errorText.setText(message);
        errorBox.setVisibility(View.VISIBLE);
        setControlsVisible(true);
    }

    private void downloadAndPlay(final int pos) {
        prepared = false;
        completed = false;
        wantPlaying = false;
        pausedSeek = -1;
        pendingSeek = -1;
        buffer.setVisibility(View.VISIBLE);
        center.setVisibility(View.GONE);
        errorBox.setVisibility(View.GONE);
        handler.removeCallbacks(hider);
        handler.removeCallbacks(ticker);
        setControlsVisible(true);

        new AsyncTask<Void, Void, String>() {
            protected String doInBackground(Void... params) {
                return downloadToCache();
            }

            protected void onPostExecute(String path) {
                if (destroyed) {
                    if (path != null) {
                        try {
                            new File(path).delete();
                        } catch (Throwable ignored) {
                        }
                    }
                    return;
                }
                if (path == null) {
                    startPos = pos < 0 ? 0 : pos;
                    showPlaybackError("Cannot play this video.\nCheck your connection and try again.");
                    return;
                }
                localPath = path;
                startPos = pos < 0 ? 0 : pos;
                autoPlayOnPrepare = true;
                load();
            }
        }.execute();
    }

    private String downloadToCache() {
        HttpURLConnection c = null;
        InputStream in = null;
        FileOutputStream out = null;
        File target = null;
        try {
            target = new File(activity.getCacheDir(),
                    "play_" + Math.abs(url.hashCode()) + ".mp4");
            if (target.exists()) target.delete();
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(40000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "VidWave-Android/1.0");
            int code = c.getResponseCode();
            if (code != 200 && code != 206) return null;
            long expected = c.getContentLength();
            in = c.getInputStream();
            out = new FileOutputStream(target);
            byte[] buf = new byte[16384];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                if (destroyed) {
                    target.delete();
                    return null;
                }
                out.write(buf, 0, n);
                total += n;
            }
            out.flush();
            if (expected > 0 && total != expected) {
                target.delete();
                return null;
            }
            return target.getAbsolutePath();
        } catch (Exception e) {
            if (target != null && target.exists()) target.delete();
            return null;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
            try {
                if (out != null) out.close();
            } catch (Exception ignored) {
            }
            if (c != null) c.disconnect();
        }
    }

    private void deleteLocalFile() {
        if (localPath != null) {
            try {
                new File(localPath).delete();
            } catch (Throwable ignored) {
            }
        }
    }

    private void retry() {
        errorBox.setVisibility(View.GONE);
        autoPlayOnPrepare = true;
        recoverCount = 0;
        load();
    }

    private void setControlsVisible(boolean visible) {
        controlsVisible = visible;
        final int gen = ++fadeGen;
        if (visible) {
            fadeIn(bottom);
            if (mode == MODE_FULLSCREEN) {
                fadeIn(top);
            } else {
                top.clearAnimation();
                top.setVisibility(View.GONE);
            }
            boolean showCenter = prepared && errorBox.getVisibility() != View.VISIBLE;
            if (showCenter) {
                fadeIn(center);
            } else {
                center.clearAnimation();
                center.setVisibility(View.GONE);
            }
        } else {
            handler.removeCallbacks(hider);
            fadeOut(bottom, gen);
            if (top.getVisibility() == View.VISIBLE) fadeOut(top, gen);
            if (center.getVisibility() == View.VISIBLE) fadeOut(center, gen);
        }
    }

    private void fadeIn(View v) {
        if (v == null) return;
        if (v.getVisibility() == View.VISIBLE && v.getAnimation() == null) return;
        v.clearAnimation();
        v.setVisibility(View.VISIBLE);
        AlphaAnimation a = new AlphaAnimation(0f, 1f);
        a.setDuration(FADE_MS);
        v.startAnimation(a);
    }

    private void fadeOut(final View v, final int gen) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        v.clearAnimation();
        AlphaAnimation a = new AlphaAnimation(1f, 0f);
        a.setDuration(FADE_MS);
        a.setAnimationListener(new Animation.AnimationListener() {
            public void onAnimationStart(Animation animation) {
            }

            public void onAnimationEnd(Animation animation) {
                if (gen == fadeGen && !controlsVisible) {
                    v.clearAnimation();
                    v.setVisibility(View.GONE);
                }
            }

            public void onAnimationRepeat(Animation animation) {
            }
        });
        v.startAnimation(a);
    }

    private void scheduleHide() {
        handler.removeCallbacks(hider);
        if (prepared && wantPlaying && !seeking) handler.postDelayed(hider, HIDE_DELAY);
    }

    private void onScreenTap() {
        if (errorBox.getVisibility() == View.VISIBLE) return;
        if (!prepared) return;
        if (controlsVisible) {
            if (wantPlaying) setControlsVisible(false);
        } else {
            setControlsVisible(true);
            scheduleHide();
        }
    }

    private void togglePlay() {
        if (errorBox.getVisibility() == View.VISIBLE) {
            retry();
            return;
        }
        if (!prepared) return;
        if (completed) {
            completed = false;
            pausedSeek = -1;
            pendingSeek = -1;
            lastPos = 0;
            vv.seekTo(0);
            vv.start();
            userPaused = false;
            wantPlaying = true;
            updatePlayIcon();
            startTicker();
            setControlsVisible(true);
            scheduleHide();
            return;
        }
        if (wantPlaying) {
            vv.pause();
            wantPlaying = false;
            userPaused = true;
            pausedSeek = -1;
            handler.removeCallbacks(hider);
            updatePlayIcon();
            setControlsVisible(true);
            updateProgress();
            return;
        }
        wantPlaying = true;
        userPaused = false;
        int resumeAt = pausedSeek;
        pausedSeek = -1;
        if (resumeAt >= 0) {
            doSeek(resumeAt);
        }
        vv.start();
        updatePlayIcon();
        setControlsVisible(true);
        startTicker();
        scheduleHide();
    }

    /** Seeks without losing the pending position while the player catches up. */
    private void doSeek(int target) {
        int dur = vv.getDuration();
        if (target < 0) target = 0;
        if (dur > 0 && target > dur) target = dur;
        completed = false;
        lastPos = target;
        pendingSeek = target;
        seekHoldUntil = System.currentTimeMillis() + SEEK_HOLD;
        if (wantPlaying) {
            // Seeking right after pausing works on all old Android versions.
            vv.pause();
            seekPlayer(target);
            vv.start();
        } else {
            seekPlayer(target);
            pausedSeek = target;
        }
    }

    /**
     * Before Android 8 a seek can only land on a key frame. Those can be 10 seconds
     * apart, so there the video may continue a few seconds away from the position.
     */
    private void seekPlayer(int pos) {
        if (Build.VERSION.SDK_INT >= 26 && media != null) {
            try {
                ExactSeek.seek(media, pos);
                return;
            } catch (IllegalStateException e) {
                Log.w(TAG, "exact seek failed", e);
            }
        }
        vv.seekTo(pos);
    }

    private void updatePlayIcon() {
        int icon = wantPlaying ? R.drawable.ic_pause : R.drawable.ic_play;
        playBtn.setImageResource(icon);
        barPlayBtn.setImageResource(icon);
    }

    private void startTicker() {
        handler.removeCallbacks(ticker);
        if (prepared && !destroyed) handler.postDelayed(ticker, TICK);
    }

    private void updateProgress() {
        if (!prepared) return;
        int dur = vv.getDuration();
        if (dur <= 0) return;
        durView.setText(formatTime(dur));
        int buf = vv.getBufferPercentage();
        if (buf < 0) buf = 0;
        if (buf > 100) buf = 100;
        seek.setSecondaryProgress(buf * 10);
        if (seeking) return;
        long now = System.currentTimeMillis();
        int cur;
        if (pendingSeek >= 0 && now < seekHoldUntil) {
            int actual = vv.getCurrentPosition();
            if (Math.abs(actual - pendingSeek) > 1000) {
                cur = pendingSeek;
            } else {
                pendingSeek = -1;
                cur = actual;
            }
        } else {
            pendingSeek = -1;
            if (completed) return;
            cur = wantPlaying || pausedSeek < 0 ? currentPosition() : pausedSeek;
            // It plays well again, so a later drop gets all its tries.
            if (recoverCount > 0 && cur > recoverPos + 10000) recoverCount = 0;
        }
        if (dur > 0) {
            long p = (long) cur * 1000 / dur;
            if (p < 0) p = 0;
            if (p > 1000) p = 1000;
            seek.setProgress((int) p);
            posView.setText(formatTime(cur));
        }
    }

    /** Fits the video to the player view, keeping its aspect ratio. */
    public void refreshAspect() {
        if (destroyed) return;
        int cw = root.getWidth();
        int ch = root.getHeight();
        if (cw <= 0 || ch <= 0) {
            cw = activity.getWindowManager().getDefaultDisplay().getWidth();
            ch = activity.getWindowManager().getDefaultDisplay().getHeight();
        }
        int w = cw;
        int h = ch;
        if (videoW > 0 && videoH > 0) {
            if ((long) w * videoH > (long) h * videoW) {
                w = (int) ((long) h * videoW / videoH);
            } else {
                h = (int) ((long) w * videoH / videoW);
            }
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) vv.getLayoutParams();
        if (lp.width != w || lp.height != h) {
            lp.width = w;
            lp.height = h;
            lp.gravity = Gravity.CENTER;
            vv.setLayoutParams(lp);
        }
    }

    public void onHostPause() {
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(hider);
        hostPaused = true;
        wasPlaying = prepared && wantPlaying;
        if (prepared) {
            if (pendingSeek < 0 && pausedSeek < 0 && !completed) currentPosition();
            vv.pause();
        }
    }

    public void onHostResume() {
        hostPaused = false;
        if (prepared && wasPlaying && !userPaused && !completed) {
            vv.start();
            wantPlaying = true;
            updatePlayIcon();
            setControlsVisible(true);
            scheduleHide();
        }
        if (prepared) startTicker();
    }

    /** Stops the inline video while the full screen player is open. */
    public void pauseForFullscreen() {
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(hider);
        if (prepared) {
            wasPlaying = wantPlaying;
            vv.pause();
        }
        wantPlaying = false;
        userPaused = false;
        updatePlayIcon();
        if (prepared) updateProgress();
    }

    /** Continues at the position where the full screen player stopped. */
    public void resumeFromFullscreen(int pos, boolean playing) {
        if (!prepared) {
            startPos = pos < 0 ? 0 : pos;
            autoPlayOnPrepare = playing;
            load();
            return;
        }
        completed = false;
        wasPlaying = false;
        userPaused = !playing;
        if (playing) {
            wantPlaying = true;
            doSeek(pos);
            vv.start();
            posView.setText(formatTime(pos));
            updatePlayIcon();
            setControlsVisible(true);
            startTicker();
            scheduleHide();
        } else {
            wantPlaying = false;
            pausedSeek = pos < 0 ? 0 : pos;
            pendingSeek = pausedSeek;
            seekHoldUntil = System.currentTimeMillis() + SEEK_HOLD;
            vv.seekTo(pausedSeek);
            posView.setText(formatTime(pausedSeek));
            updatePlayIcon();
            setControlsVisible(true);
            startTicker();
        }
    }

    public void release() {
        destroyed = true;
        handler.removeCallbacks(reloader);
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(hider);
        if (started) {
            try {
                vv.stopPlayback();
            } catch (Throwable ignored) {
                // ignore
            }
        }
        deleteLocalFile();
    }

    /** Kept in its own class, so old Android versions never load the newer method. */
    private static class ExactSeek {
        static void seek(MediaPlayer mp, int pos) {
            mp.seekTo(pos, MediaPlayer.SEEK_CLOSEST);
        }
    }

    private static String formatTime(long ms) {
        if (ms < 0) ms = 0;
        long total = ms / 1000;
        long h = total / 3600;
        long m = (total % 3600) / 60;
        long s = total % 60;
        if (h > 0) return h + ":" + two(m) + ":" + two(s);
        return m + ":" + two(s);
    }

    private static String two(long n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }
}
