package me.vidwave.app;

import android.app.Activity;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Base activity for screens that have the left side panel. Call
 * setDrawerContentView() instead of setContentView().
 */
public abstract class DrawerActivity extends Activity {
    protected DrawerHost drawerHost;
    protected Drawer drawerHelper;
    private View loginGate;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Volume buttons always change the media volume in the app.
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
    }

    protected void setDrawerContentView(int layoutRes) {
        drawerHost = new DrawerHost(this);
        LayoutInflater inflater = LayoutInflater.from(this);
        inflater.inflate(layoutRes, drawerHost, true);
        View drawerView = inflater.inflate(R.layout.drawer, drawerHost, false);
        // The page is kept when the screen turns, so the panel has to fit both ways.
        Display display = getWindowManager().getDefaultDisplay();
        int screenW = Math.min(display.getWidth(), display.getHeight());
        int w = Math.min(Util.dp(this, 290), screenW - Util.dp(this, 48));
        if (w < Util.dp(this, 180)) w = Math.max(Util.dp(this, 160), screenW * 4 / 5);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, FrameLayout.LayoutParams.FILL_PARENT);
        lp.gravity = Gravity.LEFT;
        drawerHost.addView(drawerView, lp);
        super.setContentView(drawerHost);
        drawerHost.setup(drawerView, w);
        drawerHelper = new Drawer(this, drawerView, drawerHost);
        drawerHost.setOnOpenListener(new Runnable() {
            public void run() {
                if (drawerHelper != null) drawerHelper.refreshChannels();
            }
        });
        Header.addNav(this, R.drawable.ic_menu, new View.OnClickListener() {
            public void onClick(View v) {
                openDrawer();
            }
        });
        LogoLoader.load(this);
    }

    /**
     * Darkens the page and shows a log-in notice with Sign in and Back buttons.
     * It is the only log-in message on the page, so hide any other one below it.
     */
    protected void showLoginGate(String message) {
        if (drawerHost == null) return;
        if (loginGate != null) {
            ((TextView) loginGate.findViewById(R.id.gateMessage)).setText(message);
            loginGate.setVisibility(View.VISIBLE);
            return;
        }
        loginGate = LayoutInflater.from(this).inflate(R.layout.login_gate, drawerHost, false);
        ((TextView) loginGate.findViewById(R.id.gateMessage)).setText(message);
        loginGate.findViewById(R.id.gateSignIn).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(DrawerActivity.this, LoginActivity.class));
            }
        });
        loginGate.findViewById(R.id.gateBack).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        drawerHost.addOverlay(loginGate);
    }

    protected void hideLoginGate() {
        if (loginGate == null || drawerHost == null) return;
        drawerHost.removeView(loginGate);
        loginGate = null;
    }

    public void openDrawer() {
        if (drawerHost != null) drawerHost.openDrawer();
    }

    public void closeDrawer() {
        if (drawerHost != null) drawerHost.closeDrawer();
    }

    public boolean isDrawerOpen() {
        return drawerHost != null && drawerHost.isOpen();
    }

    protected void onResume() {
        super.onResume();
        Prefs.init(this);
        if (drawerHelper != null) drawerHelper.refreshAccount();
    }

    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && isDrawerOpen()) {
            closeDrawer();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
