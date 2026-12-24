package me.vidwave.app;

import android.app.Activity;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Base activity for screens that have the left side panel. Call
 * setDrawerContentView() instead of setContentView().
 */
public abstract class DrawerActivity extends Activity {
    protected DrawerHost drawerHost;
    protected Drawer drawerHelper;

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
        int screenW = getWindowManager().getDefaultDisplay().getWidth();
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
