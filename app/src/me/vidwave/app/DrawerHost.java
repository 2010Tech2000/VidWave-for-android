package me.vidwave.app;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/**
 * Root container that holds the screen content and a left side panel.
 * The panel follows the finger from the left edge (drag) and slides the
 * content a little with it. Works from Android 1.5 (no translation APIs).
 */
public class DrawerHost extends FrameLayout {
    private static final int ANIM_MS = 220;

    private View content;
    private View drawer;
    private View scrim;
    private final ColorDrawable scrimColor = new ColorDrawable(0xFF000000);
    private int width;
    private int parallax;
    private int edge;
    private int touchSlop;

    private int drawerLeft;
    private int contentLeft = 0;
    private boolean tracking;
    private boolean edgeCandidate;
    private boolean moved;
    private boolean openNotified;
    private float downX;
    private float startX;
    private long downTime;
    private Runnable openListener;

    private boolean animating;
    private int animFrom;
    private int animTo;
    private int animDur;
    private long animStart;
    private final Handler handler = new Handler();

    private final Runnable animStep = new Runnable() {
        public void run() {
            if (!animating) return;
            long now = System.currentTimeMillis();
            float t = animDur <= 0 ? 1f : (now - animStart) / (float) animDur;
            if (t >= 1f) {
                animating = false;
                setOffset(animTo);
                return;
            }
            float p = 1f - (1f - t) * (1f - t) * (1f - t);
            setOffset(animFrom + (int) ((animTo - animFrom) * p));
            handler.postDelayed(this, 24);
        }
    };

    public DrawerHost(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getTouchSlop();
        setBackgroundColor(0xFF000000);
    }

    /** Call after the content view and the drawer view have been added. */
    public void setup(View drawerView, int drawerWidth) {
        drawer = drawerView;
        width = drawerWidth;
        content = getChildAt(0);
        scrimColor.setAlpha(0);
        scrim = new View(getContext());
        scrim.setBackgroundDrawable(scrimColor);
        scrim.setVisibility(View.GONE);
        addView(scrim, 1, new LayoutParams(LayoutParams.FILL_PARENT, LayoutParams.FILL_PARENT));
        drawerLeft = -width;
        contentLeft = 0;
        edge = Util.dp(getContext(), 24);
        parallax = 0;
        requestLayout();
    }

    public void setOnOpenListener(Runnable listener) {
        openListener = listener;
    }

    public void openDrawer() {
        if (drawer == null) return;
        cancelAnim();
        notifyOpen();
        animateTo(0);
    }

    public void closeDrawer() {
        if (drawer == null) return;
        cancelAnim();
        animateTo(-width);
    }

    public boolean isOpen() {
        return drawer != null && drawerLeft > -width;
    }

    private void notifyOpen() {
        if (!openNotified) {
            openNotified = true;
            if (openListener != null) openListener.run();
        }
    }

    private void cancelAnim() {
        animating = false;
        handler.removeCallbacks(animStep);
    }

    private void animateTo(int target) {
        int dist = Math.abs(target - drawerLeft);
        if (dist == 0) {
            setOffset(target);
            return;
        }
        animFrom = drawerLeft;
        animTo = target;
        animDur = Math.max(90, ANIM_MS * dist / Math.max(1, width));
        animStart = System.currentTimeMillis();
        animating = true;
        handler.postDelayed(animStep, 24);
    }

    private void setOffset(int left) {
        if (drawer == null) return;
        if (left < -width) left = -width;
        if (left > 0) left = 0;
        drawerLeft = left;
        int dx = drawerLeft - drawer.getLeft();
        if (dx != 0) drawer.offsetLeftAndRight(dx);
        int covered = left + width;
        int targetContent = width > 0 ? (int) ((long) covered * parallax / width) : 0;
        int cdx = targetContent - content.getLeft();
        if (cdx != 0) content.offsetLeftAndRight(cdx);
        float f = width > 0 ? covered / (float) width : 0f;
        if (f > 0f) {
            int a = (int) (f * 140);
            if (Math.abs(a - scrimColor.getAlpha()) > 4) scrimColor.setAlpha(a);
            if (scrim.getVisibility() != View.VISIBLE) scrim.setVisibility(View.VISIBLE);
        } else {
            if (scrim.getVisibility() != View.GONE) scrim.setVisibility(View.GONE);
            scrimColor.setAlpha(0);
        }
        if (left <= -width) openNotified = false;
    }

    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (drawer == null || content == null) return;
        int dx = drawerLeft - drawer.getLeft();
        if (dx != 0) drawer.offsetLeftAndRight(dx);
        int cdx = contentLeft - content.getLeft();
        if (cdx != 0) content.offsetLeftAndRight(cdx);
    }

    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (drawer == null || width <= 0) return false;
        int action = ev.getAction();
        float x = ev.getX();
        if (action == MotionEvent.ACTION_DOWN) {
            tracking = false;
            edgeCandidate = false;
            moved = false;
            startX = x;
            downX = x;
            downTime = ev.getEventTime();
            if (drawerLeft > -width) {
                // Open or partly open: touches outside the panel drag it or close it.
                if (x > drawer.getRight()) {
                    tracking = true;
                    startLeft = drawerLeft;
                    cancelAnim();
                    return true;
                }
                return false;
            }
            if (x >= 0 && x <= edge) {
                // Wait for a sideways drag before taking the touch, so taps on
                // buttons near the left edge still reach the content.
                edgeCandidate = true;
                startLeft = drawerLeft;
            }
            return false;
        }
        if (action == MotionEvent.ACTION_MOVE && edgeCandidate && !tracking) {
            float dx = x - startX;
            if (Math.abs(dx) > touchSlop) {
                edgeCandidate = false;
                if (dx > 0) {
                    tracking = true;
                    moved = true;
                    cancelAnim();
                    return true;
                }
            }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            edgeCandidate = false;
        }
        return false;
    }

    private int startLeft;

    public boolean onTouchEvent(MotionEvent ev) {
        if (!tracking) return super.onTouchEvent(ev);
        float x = ev.getX();
        int action = ev.getAction();
        if (action == MotionEvent.ACTION_DOWN) {
            startX = x;
            downX = x;
            downTime = ev.getEventTime();
            startLeft = drawerLeft;
            moved = false;
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = x - startX;
            if (!moved && Math.abs(dx) > touchSlop) moved = true;
            if (moved) {
                int nl = startLeft + (int) dx;
                if (nl < -width) nl = -width;
                if (nl > 0) nl = 0;
                setOffset(nl);
                if (nl > -width * 3 / 4) notifyOpen();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            tracking = false;
            if (!moved) {
                if (startLeft > -width) animateTo(-width);
                return true;
            }
            long dt = ev.getEventTime() - downTime;
            float vx = dt > 0 ? (x - downX) / (float) dt : 0f;
            int target;
            if (vx > 0.35f) target = 0;
            else if (vx < -0.35f) target = -width;
            else target = drawerLeft > -width / 2 ? 0 : -width;
            if (target == 0) notifyOpen();
            animateTo(target);
            return true;
        }
        return true;
    }

    protected void onDetachedFromWindow() {
        cancelAnim();
        super.onDetachedFromWindow();
    }
}
