package me.vidwave.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

/**
 * Full screen player. It uses the shared PlayerController and returns the
 * playback position to the watch page when the user leaves it.
 */
public class PlayerActivity extends Activity {
    public static final String EXTRA_URL = "playUrl";
    public static final String EXTRA_TITLE = "videoTitle";
    public static final String EXTRA_POS = "playPos";
    public static final String EXTRA_PLAY = "playAuto";
    public static final String RESULT_POS = "resPos";
    public static final String RESULT_PLAYING = "resPlaying";
    public static final String RESULT_STARTED = "resStarted";

    private PlayerController player;
    private int lastOrientation;
    private boolean finished;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.player);
        try {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } catch (Throwable ignored) {
        }
        lastOrientation = getResources().getConfiguration().orientation;

        String url = getIntent().getStringExtra(EXTRA_URL);
        if (url == null || url.length() == 0) {
            finish();
            return;
        }
        player = new PlayerController(this, findViewById(R.id.playerRoot), PlayerController.MODE_FULLSCREEN);
        player.setTitle(getIntent().getStringExtra(EXTRA_TITLE));
        player.setListener(new PlayerController.Listener() {
            public void onFullscreenClick(int position, boolean playing) {
            }

            public void onExitClick(int position, boolean playing) {
                try {
                    setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                } catch (Throwable ignored) {
                }
                finish();
            }
        });
        int pos = getIntent().getIntExtra(EXTRA_POS, 0);
        boolean play = getIntent().getBooleanExtra(EXTRA_PLAY, true);
        player.setSource(url, pos, play);
    }

    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (player == null) return;
        // Rotating to portrait leaves full screen and goes back to the watch page.
        if (newConfig.orientation == Configuration.ORIENTATION_PORTRAIT
                && lastOrientation == Configuration.ORIENTATION_LANDSCAPE) {
            lastOrientation = newConfig.orientation;
            finish();
            return;
        }
        lastOrientation = newConfig.orientation;
        player.refreshAspect();
    }

    private Intent resultIntent() {
        Intent data = new Intent();
        data.putExtra(RESULT_POS, player != null ? player.getPosition() : 0);
        data.putExtra(RESULT_PLAYING, player != null && player.isPlaying());
        data.putExtra(RESULT_STARTED, player != null && player.isStarted());
        return data;
    }

    public void finish() {
        if (!finished) {
            finished = true;
            if (player != null) {
                setResult(RESULT_OK, resultIntent());
            }
        }
        super.finish();
    }

    protected void onPause() {
        super.onPause();
        if (player != null) player.onHostPause();
    }

    protected void onResume() {
        super.onResume();
        if (player != null) player.onHostResume();
    }

    protected void onDestroy() {
        if (player != null) player.release();
        super.onDestroy();
    }

    public void onBackPressed() {
        finish();
    }
}
