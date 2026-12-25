package me.vidwave.app;

import android.content.Context;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/**
 * Root container that holds the screen content and a left side panel.
 * Works from Android 1.5 (no translation APIs).
 *
 * The drawer is positioned only in onLayout and by its own layout() call, never
 * with offsetLeftAndRight(). That keeps the panel and its hit box in the same
 * place on old Android versions. Touches are routed by hand so the page behind
 * the panel never gets them while the panel is visible.
 */
public class DrawerHost extends FrameLayout {
    private static final int ANIM_MS = 170;

    private static final int ROUTE_NONE = 0;
    private static final int ROUTE_CONTENT = 1;
    private static final int ROUTE_DRAWER = 2;
    private static final int ROUTE_BACKDROP = 3;
    private static final int ROUTE_DRAG = 4;
    private static final int ROUTE_IGNORE = 5;

    private View drawer;
    private View shadow;
    private int width;
    private int shadowWidth;
    private int edge;
    private int touchSlop;

    private int drawerLeft;
    private int startLeft;
    private int route;
    private boolean edgeCandidate;
    private boolean moved;
    private boolean openNotified;
    private float downX;
    private float downY;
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
            handler.postDelayed(this, 16);
        }
    };

    public DrawerHost(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getTouchSlop();
        shadowWidth = Util.dp(context, 18);
    }

    /** Call after the content view and the drawer view have been added. */
    public void setup(View drawerView, int drawerWidth) {
        drawer = drawerView;
        width = drawerWidth;
        drawerLeft = -width;
        drawer.setVisibility(View.INVISIBLE);
        edge = Util.dp(getContext(), 24);

        // A soft shadow sits between the page and the panel. It is added before
        // the drawer so the panel is drawn on top of it.
        shadow = new View(getContext());
        shadow.setBackgroundResource(R.drawable.drawer_shadow);
        shadow.setVisibility(View.INVISIBLE);
        int index = indexOfChild(drawer);
        if (index < 0) index = getChildCount();
        addView(shadow, index, new LayoutParams(shadowWidth, LayoutParams.FILL_PARENT));
        requestLayout();
    }

    /** Adds a view over the page content, below the side panel. */
    public void addOverlay(View v) {
        int index = shadow != null ? indexOfChild(shadow) : indexOfChild(drawer);
        if (index < 0) index = getChildCount();
        addView(v, index, new LayoutParams(LayoutParams.FILL_PARENT, LayoutParams.FILL_PARENT));
        requestLayout();
    }

    public void setOnOpenListener(Runnable listener) {
        openListener = listener;
    }

    public void openDrawer() {
        if (drawer == null) return;
        cancelAnim();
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
        handler.postDelayed(animStep, 16);
    }

    private void setOffset(int left) {
        if (drawer == null) return;
        if (left < -width) left = -width;
        if (left > 0) left = 0;
        int old = drawerLeft;
        boolean shown = left > -width;
        int wantVis = shown ? View.VISIBLE : View.INVISIBLE;
        if (left == old && drawer.getVisibility() == wantVis) {
            if (left == 0) notifyOpen();
            return;
        }
        drawerLeft = left;
        if (drawer.getVisibility() != wantVis) drawer.setVisibility(wantVis);
        positionDrawer();
        int h = getHeight();
        if (h > 0) {
            invalidate(old, 0, old + width + shadowWidth, h);
            invalidate(left, 0, left + width + shadowWidth, h);
        } else {
            invalidate();
        }
        if (left == 0) {
            notifyOpen();
        } else if (left <= -width) {
            openNotified = false;
        }
    }

    private void positionDrawer() {
        if (drawer == null) return;
        int h = getHeight();
        if (h <= 0) {
            requestLayout();
            return;
        }
        int l = drawerLeft;
        drawer.layout(l, 0, l + width, h);
        if (shadow != null) {
            int vis = drawerLeft > -width ? View.VISIBLE : View.INVISIBLE;
            if (shadow.getVisibility() != vis) shadow.setVisibility(vis);
            int s = l + width;
            shadow.layout(s, 0, s + shadowWidth, h);
        }
    }

    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int h = bottom - top;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child == drawer) {
                child.layout(drawerLeft, 0, drawerLeft + width, h);
            } else if (child == shadow) {
                int s = drawerLeft + width;
                child.layout(s, 0, s + shadowWidth, h);
            } else {
                child.layout(0, 0, w, h);
            }
        }
    }

    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (drawer == null || width <= 0) return super.dispatchTouchEvent(ev);
        int action = ev.getAction() & MotionEvent.ACTION_MASK;
        float x = ev.getX();
        float y = ev.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            route = ROUTE_NONE;
            edgeCandidate = false;
            moved = false;
            startX = x;
            downX = x;
            downY = y;
            downTime = ev.getEventTime();
            startLeft = drawerLeft;
            if (animating) {
                // Let the running animation finish. Do not leave the panel half open.
                route = ROUTE_IGNORE;
                return true;
            }
            if (drawerLeft > -width) {
                if (x < drawerLeft + width) {
                    route = ROUTE_DRAWER;
                    sendToDrawer(ev);
                } else {
                    route = ROUTE_BACKDROP;
                }
                return true;
            }
            route = ROUTE_CONTENT;
            if (x <= edge) edgeCandidate = true;
            return super.dispatchTouchEvent(ev);
        }

        if (route == ROUTE_IGNORE) return true;

        if (route == ROUTE_DRAWER) {
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = x - startX;
                float dy = y - downY;
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    // Sideways swipe on the open panel: take over and drag it.
                    MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    sendToDrawer(cancel);
                    cancel.recycle();
                    route = ROUTE_DRAG;
                    moved = true;
                    startLeft = drawerLeft;
                    startX = x;
                    downX = x;
                    downTime = ev.getEventTime();
                    setOffset(clampLeft(startLeft + (int) dx));
                    return true;
                }
                sendToDrawer(ev);
                return true;
            }
            sendToDrawer(ev);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                route = ROUTE_NONE;
            }
            return true;
        }

        if (route == ROUTE_CONTENT) {
            if (edgeCandidate && action == MotionEvent.ACTION_MOVE) {
                float dx = x - startX;
                float dy = y - downY;
                if (Math.abs(dx) > touchSlop) {
                    edgeCandidate = false;
                    if (dx > 0 && Math.abs(dx) > Math.abs(dy)) {
                        // Cancel the press on the page behind before dragging.
                        MotionEvent cancel = MotionEvent.obtain(ev);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                        route = ROUTE_DRAG;
                        moved = true;
                        startLeft = drawerLeft;
                        startX = x;
                        downX = x;
                        downTime = ev.getEventTime();
                        setOffset(clampLeft(startLeft + (int) dx));
                        return true;
                    }
                }
            }
            boolean handled = super.dispatchTouchEvent(ev);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                edgeCandidate = false;
                route = ROUTE_NONE;
            }
            return handled;
        }

        if (route == ROUTE_BACKDROP || route == ROUTE_DRAG) {
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = x - startX;
                float dy = y - downY;
                if (!moved && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    moved = true;
                }
                if (moved) {
                    int nl = startLeft + (int) dx;
                    if (nl > 0) nl = 0;
                    if (nl < -width) nl = -width;
                    setOffset(nl);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean wasBackdrop = route == ROUTE_BACKDROP;
                route = ROUTE_NONE;
                if (!moved) {
                    if (wasBackdrop) {
                        // Tap outside the open panel closes it.
                        animateTo(-width);
                    }
                    return true;
                }
                long dt = ev.getEventTime() - downTime;
                float vx = dt > 0 ? (x - downX) / (float) dt : 0f;
                int target;
                if (vx > 0.35f) target = 0;
                else if (vx < -0.35f) target = -width;
                else target = drawerLeft > -width / 2 ? 0 : -width;
                animateTo(target);
                return true;
            }
            return true;
        }

        return super.dispatchTouchEvent(ev);
    }

    private int clampLeft(int left) {
        if (left < -width) return -width;
        if (left > 0) return 0;
        return left;
    }

    private void sendToDrawer(MotionEvent ev) {
        if (drawer == null) return;
        float dx = drawer.getLeft();
        ev.offsetLocation(-dx, 0);
        drawer.dispatchTouchEvent(ev);
        ev.offsetLocation(dx, 0);
    }

    protected void onDetachedFromWindow() {
        cancelAnim();
        route = ROUTE_NONE;
        super.onDetachedFromWindow();
    }
}
