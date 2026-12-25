package me.vidwave.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.OrientationEventListener;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class VideoActivity extends DrawerActivity {
    public static final String EXTRA_ID = "videoId";
    private static final String STATE_URL = "playerUrl";
    private static final String STATE_TITLE = "playerTitle";
    private static final String STATE_POS = "playerPos";
    private static final String STATE_PLAYING = "playerPlaying";
    private static final String STATE_FULLSCREEN = "playerFullscreen";
    private static final String STATE_TAB = "selectedTab";
    private static final int TAB_INFO = 0;
    private static final int TAB_RELATED = 1;
    private static final int TAB_COMMENTS = 2;
    private static final int COMMENT_PAGE_SIZE = 25;
    private static final String COMMENT_TAG = "-From VidWave for android";
    private static final int[] STAR_IDS = {
            R.id.star1, R.id.star2, R.id.star3, R.id.star4, R.id.star5
    };

    private String videoId;
    private Video video;
    private TextView[] tabs;

    private View infoPanel;
    private TextView infoStatus;
    private ImageView thumbnail;
    private ImageButton playOverlay;
    private TextView title;
    private TextView meta;
    private View ratingBox;
    private TextView ratingLine;
    private ImageButton[] starButtons;
    private View uploaderRow;
    private ImageView uploaderAvatar;
    private Button uploaderButton;
    private Button subButton;
    private String subName = "";
    private boolean subSubscribed;
    private boolean subBusy;
    private boolean subLoading;
    private boolean subStatusLoaded;
    private boolean subIsSelf;
    private int subGeneration;
    private TextView descLabel;
    private TextView description;
    private int userRating;
    private boolean ratingBusy;

    private View playerRoot;
    private PlayerController player;
    private boolean playerStarted;
    private String playerUrl;
    private String playerTitle = "";
    private FrameLayout watchHost;
    private View headerView;
    private View playerBox;
    private LinearLayout tabBar;
    private boolean fullscreenActive;
    private int lastOrientation;
    /** Orientation forced by the full screen button, until the phone is held that way. */
    private int heldOrientation = Configuration.ORIENTATION_UNDEFINED;
    private OrientationEventListener tiltListener;
    private boolean tiltMatches;
    private final Handler tiltHandler = new Handler();
    private final Runnable releaseOrientation = new Runnable() {
        public void run() {
            if (tiltMatches && autoRotateOn()) freeOrientation();
        }
    };
    private final Runnable leaveFullscreen = new Runnable() {
        public void run() {
            if (!isFinishing()) setFullscreen(false);
        }
    };
    private boolean tabletLayout;
    private int selectedTab = TAB_INFO;

    private final List<Video> related = new ArrayList<Video>();
    private VideoAdapter relatedAdapter;
    private TextView relatedFooter;
    private ListView relatedList;

    private final List<Comment> comments = new ArrayList<Comment>();
    private CommentAdapter commentAdapter;
    private ListView commentList;
    private TextView commentsFooter;
    private View commentInputBar;
    private View commentSignIn;
    private EditText commentInput;
    private Button commentPost;
    private View commentsPanel;
    private int commentTotal = -1;
    private boolean commentsStarted;
    private boolean commentsLoading;
    private boolean commentsFailed;
    private int commentGeneration;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        videoId = getIntent().getStringExtra(EXTRA_ID);
        if (videoId == null || videoId.length() == 0) {
            finish();
            return;
        }
        Prefs.init(this);
        ThumbLoader.init(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setDrawerContentView(R.layout.video);
        View videoRoot = findViewById(R.id.videoRoot);
        if (videoRoot != null) {
            videoRoot.setFocusableInTouchMode(true);
            videoRoot.requestFocus();
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(drawerHost.getWindowToken(), 0);
        }
        watchHost = (FrameLayout) findViewById(R.id.watchHost);
        headerView = findViewById(R.id.headerBar);

        LayoutInflater inflater = LayoutInflater.from(this);
        playerBox = inflater.inflate(R.layout.player_box, watchHost, false);
        watchHost.addView(playerBox);
        thumbnail = (ImageView) playerBox.findViewById(R.id.thumb);
        playOverlay = (ImageButton) playerBox.findViewById(R.id.playOverlay);
        playerRoot = playerBox.findViewById(R.id.playerRoot);
        playerRoot.setVisibility(View.GONE);
        player = new PlayerController(this, playerRoot, PlayerController.MODE_INLINE);
        player.setListener(new PlayerController.Listener() {
            public void onFullscreenClick(int position, boolean playing) {
                onFullscreenButton(true);
            }

            public void onExitClick(int position, boolean playing) {
                onFullscreenButton(false);
            }
        });

        infoPanel = inflater.inflate(R.layout.video_info, watchHost, false);
        infoStatus = (TextView) infoPanel.findViewById(R.id.infoStatus);
        title = (TextView) infoPanel.findViewById(R.id.title);
        meta = (TextView) infoPanel.findViewById(R.id.meta);
        ratingBox = infoPanel.findViewById(R.id.ratingBox);
        ratingLine = (TextView) infoPanel.findViewById(R.id.ratingLine);
        uploaderRow = infoPanel.findViewById(R.id.uploaderRow);
        uploaderAvatar = (ImageView) infoPanel.findViewById(R.id.uploaderAvatar);
        uploaderButton = (Button) infoPanel.findViewById(R.id.uploaderButton);
        subButton = (Button) infoPanel.findViewById(R.id.videoSubButton);
        subButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onSubClick();
            }
        });
        descLabel = (TextView) infoPanel.findViewById(R.id.descLabel);
        description = (TextView) infoPanel.findViewById(R.id.description);

        View.OnClickListener playClick = new View.OnClickListener() {
            public void onClick(View v) {
                startPlayback();
            }
        };
        playOverlay.setOnClickListener(playClick);
        thumbnail.setOnClickListener(playClick);

        starButtons = new ImageButton[5];
        for (int i = 0; i < 5; i++) {
            final int stars = i + 1;
            starButtons[i] = (ImageButton) infoPanel.findViewById(STAR_IDS[i]);
            starButtons[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    rate(stars);
                }
            });
        }
        Header.addText(this, "More", new View.OnClickListener() {
            public void onClick(View v) {
                showMoreMenu();
            }
        });

        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackgroundResource(R.drawable.tab_strip);

        relatedList = new ListView(this);
        relatedList.setBackgroundColor(getResources().getColor(R.color.bg));
        relatedList.setDivider(new ColorDrawable(getResources().getColor(R.color.divider)));
        relatedList.setDividerHeight(1);
        relatedList.setCacheColorHint(0xFF000000);
        relatedList.setSelector(getResources().getDrawable(R.drawable.row_selector));
        relatedFooter = makeFooter();
        relatedFooter.setText("Loading related videos...");
        relatedFooter.setVisibility(View.VISIBLE);
        relatedList.addFooterView(relatedFooter, null, false);
        relatedAdapter = new VideoAdapter(this, related);
        relatedList.setAdapter(relatedAdapter);
        relatedList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < related.size()) {
                    Intent intent = new Intent(VideoActivity.this, VideoActivity.class);
                    intent.putExtra(EXTRA_ID, related.get(position).id);
                    startActivity(intent);
                }
            }
        });

        commentsPanel = inflater.inflate(R.layout.comments_panel, watchHost, false);
        commentInputBar = commentsPanel.findViewById(R.id.commentInputBar);
        commentSignIn = commentsPanel.findViewById(R.id.commentSignIn);
        commentInput = (EditText) commentsPanel.findViewById(R.id.commentInput);
        commentPost = (Button) commentsPanel.findViewById(R.id.commentPost);
        commentSignIn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(VideoActivity.this, LoginActivity.class));
            }
        });
        commentPost.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                postComment();
            }
        });
        commentList = (ListView) commentsPanel.findViewById(R.id.commentList);
        commentsFooter = makeFooter();
        commentsFooter.setVisibility(View.GONE);
        commentList.addFooterView(commentsFooter, null, false);
        commentAdapter = new CommentAdapter();
        commentList.setAdapter(commentAdapter);
        commentList.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView view, int scrollState) {
            }

            public void onScroll(AbsListView view, int firstVisible, int visibleCount, int totalCount) {
                int last = firstVisible + visibleCount;
                if (!commentsLoading && !commentsFailed && commentTotal > comments.size()
                        && last >= commentAdapter.getCount() - 3) {
                    loadComments(comments.size() + 1);
                }
            }
        });

        lastOrientation = getResources().getConfiguration().orientation;
        if (savedInstanceState != null) selectedTab = savedInstanceState.getInt(STATE_TAB, TAB_INFO);
        buildContentLayout();
        updateCommentInput();
        restorePlayer(savedInstanceState);
        if (lastOrientation == Configuration.ORIENTATION_LANDSCAPE) followOrientation(lastOrientation);
        loadVideo();
        loadRelated();
    }

    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(STATE_TAB, selectedTab);
        if (!playerStarted || player == null) return;
        state.putString(STATE_URL, playerUrl);
        state.putString(STATE_TITLE, playerTitle);
        state.putInt(STATE_POS, player.getPosition());
        state.putBoolean(STATE_PLAYING, player.wantsToPlay());
        state.putBoolean(STATE_FULLSCREEN, fullscreenActive);
    }

    /** Continues the video when Android had to create this screen again. */
    private void restorePlayer(Bundle state) {
        String url = state != null ? state.getString(STATE_URL) : null;
        if (url == null || url.length() == 0) return;
        String savedTitle = state.getString(STATE_TITLE);
        openPlayer(url, savedTitle != null ? savedTitle : "",
                state.getInt(STATE_POS, 0), state.getBoolean(STATE_PLAYING, true));
        if (state.getBoolean(STATE_FULLSCREEN, false)) onFullscreenButton(true);
    }

    private void buildContentLayout() {
        if (watchHost == null || playerBox == null) return;
        tabletLayout = isTablet();
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        if (tabletLayout && selectedTab == TAB_INFO) {
            selectedTab = TAB_COMMENTS;
        }
        detach(infoPanel);
        detach(relatedList);
        detach(commentsPanel);
        detach(tabBar);
        for (int i = watchHost.getChildCount() - 1; i >= 0; i--) {
            View child = watchHost.getChildAt(i);
            if (child != playerBox) watchHost.removeViewAt(i);
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screenW = dm.widthPixels;
        int screenH = dm.heightPixels;
        if (fullscreenActive) {
            headerView.setVisibility(View.GONE);
            int fw = screenW;
            int fh = fw * 9 / 16;
            if (fh > screenH) {
                fh = screenH;
                fw = fh * 16 / 9;
                fh = fw * 9 / 16;
            }
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(fw, fh);
            flp.gravity = Gravity.CENTER;
            playerBox.setLayoutParams(flp);
            watchHost.bringChildToFront(playerBox);
            return;
        }
        headerView.setVisibility(View.VISIBLE);
        int availH = screenH - Util.dp(this, 48);
        if (availH <= 0) availH = screenH;

        if (!tabletLayout) {
            int ph = playerHeight(screenW, availH);
            int pw = screenW;
            if (ph > availH) {
                ph = Math.max(1, availH);
                pw = ph * 16 / 9;
                ph = pw * 9 / 16;
            }
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(pw, ph);
            plp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            playerBox.setLayoutParams(plp);

            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.FILL_PARENT,
                    FrameLayout.LayoutParams.FILL_PARENT);
            clp.gravity = Gravity.TOP | Gravity.LEFT;
            clp.topMargin = ph;
            column.setLayoutParams(clp);

            tabBar.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.FILL_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            column.addView(tabBar);

            FrameLayout pane = new FrameLayout(this);
            pane.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.FILL_PARENT, 0, 1f));
            addToPane(pane, infoPanel);
            addToPane(pane, relatedList);
            addToPane(pane, commentsPanel);
            column.addView(pane);
            watchHost.addView(column);
            setupTabs(false);
            applyTabVisibility();
            return;
        }

        if (landscape) {
            int leftW = screenW * 62 / 100;
            int rightW = screenW - leftW;
            int ph = playerHeight(leftW, availH);
            int pw = leftW;
            if (ph > availH) {
                ph = Math.max(1, availH);
                pw = ph * 16 / 9;
                ph = pw * 9 / 16;
            }
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(pw, ph);
            plp.gravity = Gravity.TOP | Gravity.LEFT;
            playerBox.setLayoutParams(plp);

            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                    leftW, FrameLayout.LayoutParams.FILL_PARENT);
            ilp.gravity = Gravity.TOP | Gravity.LEFT;
            ilp.topMargin = ph;
            infoPanel.setLayoutParams(ilp);
            watchHost.addView(infoPanel);

            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(
                    rightW, FrameLayout.LayoutParams.FILL_PARENT);
            rlp.gravity = Gravity.TOP | Gravity.LEFT;
            rlp.leftMargin = leftW;
            right.setLayoutParams(rlp);

            tabBar.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.FILL_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            right.addView(tabBar);

            FrameLayout pane = new FrameLayout(this);
            pane.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.FILL_PARENT, 0, 1f));
            addToPane(pane, relatedList);
            addToPane(pane, commentsPanel);
            right.addView(pane);
            watchHost.addView(right);
            setupTabs(true);
            applyTabVisibility();
            return;
        }

        int ph = playerHeight(screenW, availH);
        int pw = screenW;
        if (ph > availH) {
            ph = Math.max(1, availH);
            pw = ph * 16 / 9;
            ph = pw * 9 / 16;
        }
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(pw, ph);
        plp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        playerBox.setLayoutParams(plp);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.FILL_PARENT,
                FrameLayout.LayoutParams.FILL_PARENT);
        clp.gravity = Gravity.TOP | Gravity.LEFT;
        clp.topMargin = ph;
        column.setLayoutParams(clp);

        infoPanel.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.FILL_PARENT, 0, 1f));
        column.addView(infoPanel);

        tabBar.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.FILL_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        column.addView(tabBar);

        FrameLayout pane = new FrameLayout(this);
        pane.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.FILL_PARENT, 0, 1f));
        addToPane(pane, relatedList);
        addToPane(pane, commentsPanel);
        column.addView(pane);
        watchHost.addView(column);
        setupTabs(true);
        applyTabVisibility();
    }

    private void setupTabs(boolean tabletTabs) {
        tabBar.removeAllViews();
        if (tabletTabs) {
            tabs = new TextView[2];
            tabs[0] = Tabs.add(this, tabBar, "Comments", true);
            tabs[0].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showTab(TAB_COMMENTS);
                }
            });
            tabs[1] = Tabs.add(this, tabBar, "Related videos", true);
            tabs[1].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showTab(TAB_RELATED);
                }
            });
        } else {
            tabs = new TextView[3];
            String[] names = {"Info", "Related videos", "Comments"};
            for (int i = 0; i < names.length; i++) {
                final int index = i;
                tabs[i] = Tabs.add(this, tabBar, names[i], true);
                tabs[i].setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        showTab(index);
                    }
                });
            }
        }
    }

    private void applyTabVisibility() {
        if (tabs == null) return;
        if (tabletLayout) {
            if (selectedTab != TAB_RELATED && selectedTab != TAB_COMMENTS) {
                selectedTab = TAB_COMMENTS;
            }
            Tabs.select(tabs, selectedTab == TAB_COMMENTS ? 0 : 1);
            infoPanel.setVisibility(View.VISIBLE);
            relatedList.setVisibility(selectedTab == TAB_RELATED ? View.VISIBLE : View.GONE);
            commentsPanel.setVisibility(selectedTab == TAB_COMMENTS ? View.VISIBLE : View.GONE);
        } else {
            if (selectedTab < 0 || selectedTab > TAB_COMMENTS) selectedTab = TAB_INFO;
            Tabs.select(tabs, selectedTab);
            infoPanel.setVisibility(selectedTab == TAB_INFO ? View.VISIBLE : View.GONE);
            relatedList.setVisibility(selectedTab == TAB_RELATED ? View.VISIBLE : View.GONE);
            commentsPanel.setVisibility(selectedTab == TAB_COMMENTS ? View.VISIBLE : View.GONE);
        }
        if (selectedTab == TAB_COMMENTS && !commentsStarted) {
            commentsStarted = true;
            loadComments(1);
        }
    }

    /** The player box is always 16:9, so 16:9 videos fill it without black bars. */
    private int playerHeight(int width, int availHeight) {
        int h = width * 9 / 16;
        if (h < 1) h = 1;
        return h;
    }

    private boolean isTablet() {
        // Does not change when the screen turns, unlike the size without the system bar.
        if (Build.VERSION.SDK_INT >= 13) return NewerApi.smallestWidthDp(this) >= 600;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int min = Math.min(dm.widthPixels, dm.heightPixels);
        float density = dm.density > 0 ? dm.density : 1f;
        return min / density >= 600f;
    }

    private void detach(View v) {
        if (v == null) return;
        ViewParent parent = v.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(v);
        }
    }

    private void addToPane(FrameLayout pane, View v) {
        detach(v);
        v.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.FILL_PARENT,
                FrameLayout.LayoutParams.FILL_PARENT));
        pane.addView(v);
    }

    /**
     * The full screen button and the Back key. A phone is also turned to match, and
     * stays so until it is held that way. A tablet keeps its orientation.
     */
    private void onFullscreenButton(boolean full) {
        if (!isTablet()) {
            holdOrientation(full ? Configuration.ORIENTATION_LANDSCAPE
                    : Configuration.ORIENTATION_PORTRAIT);
            if (!full && !isMultiWindow() && lastOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                // The page is never shown sideways on a phone. followOrientation() shows
                // it once the screen has turned, or this does if it cannot turn.
                tiltHandler.removeCallbacks(leaveFullscreen);
                tiltHandler.postDelayed(leaveFullscreen, 1500);
                return;
            }
        }
        setFullscreen(full);
    }

    /**
     * On phones full screen follows the orientation, also before the video is started.
     * Tablets only use the button.
     */
    private void followOrientation(int orientation) {
        if (isTablet() || isMultiWindow()) return;
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) setFullscreen(true);
        else if (orientation == Configuration.ORIENTATION_PORTRAIT) setFullscreen(false);
    }

    private void setFullscreen(boolean full) {
        tiltHandler.removeCallbacks(leaveFullscreen);
        if (fullscreenActive == full) return;
        fullscreenActive = full;
        if (full) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            hideKeyboard();
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        buildContentLayout();
        if (player != null) {
            player.setMode(full ? PlayerController.MODE_FULLSCREEN : PlayerController.MODE_INLINE);
            if (full) player.showControls();
            player.refreshAspect();
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(drawerHost.getWindowToken(), 0);
    }

    private void holdOrientation(int orientation) {
        heldOrientation = orientation;
        tiltMatches = false;
        tiltHandler.removeCallbacks(releaseOrientation);
        int request = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            // Android 2.3 and later can show either landscape side.
            request = Build.VERSION.SDK_INT >= 9 ? 6 /* SENSOR_LANDSCAPE */
                    : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        }
        setRequestedOrientation(request);
        watchTilt(true);
    }

    /** Lets the screen turn by itself again. */
    private void freeOrientation() {
        heldOrientation = Configuration.ORIENTATION_UNDEFINED;
        watchTilt(false);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }

    private void watchTilt(boolean on) {
        if (!on || heldOrientation == Configuration.ORIENTATION_UNDEFINED) {
            tiltHandler.removeCallbacks(releaseOrientation);
            tiltMatches = false;
            if (tiltListener != null) tiltListener.disable();
            return;
        }
        if (tiltListener == null) {
            tiltListener = new OrientationEventListener(this) {
                public void onOrientationChanged(int degrees) {
                    onTilt(degrees);
                }
            };
        }
        tiltListener.enable();
    }

    private void onTilt(int degrees) {
        if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) return;
        int side = degrees % 180;
        boolean matches = heldOrientation == Configuration.ORIENTATION_LANDSCAPE
                ? side >= 65 && side <= 115
                : side <= 25 || side >= 155;
        if (matches == tiltMatches) return;
        tiltMatches = matches;
        // Wait a moment, so the system has noticed the new position too.
        tiltHandler.removeCallbacks(releaseOrientation);
        if (matches) tiltHandler.postDelayed(releaseOrientation, 800);
    }

    private boolean autoRotateOn() {
        return Settings.System.getInt(getContentResolver(),
                Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
    }

    private boolean isMultiWindow() {
        return Build.VERSION.SDK_INT >= 24 && NewerApi.isMultiWindow(this);
    }

    private TextView makeFooter() {
        TextView f = new TextView(this);
        int pad = Util.dp(this, 14);
        f.setPadding(pad, pad, pad, pad);
        f.setGravity(Gravity.CENTER);
        f.setTextColor(getResources().getColor(R.color.dim));
        f.setTextSize(13);
        return f;
    }

    protected void onResume() {
        super.onResume();
        Prefs.init(this);
        updateCommentInput();
        if (subButton != null && subName.length() > 0) {
            String user = Prefs.username(this);
            subIsSelf = Prefs.signedIn(this) && user != null && subName.equalsIgnoreCase(user);
            if (!Prefs.signedIn(this)) {
                subSubscribed = false;
                subBusy = false;
                subLoading = false;
                subStatusLoaded = false;
                subGeneration++;
            }
            updateSubButton();
            loadSubStatus();
        }
        watchTilt(true);
        if (playerStarted && player != null) {
            player.onHostResume();
        }
    }

    protected void onPause() {
        super.onPause();
        watchTilt(false);
        if (playerStarted && player != null) {
            player.onHostPause();
        }
    }

    protected void onDestroy() {
        if (player != null) player.release();
        super.onDestroy();
    }

    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (player == null) return;
        boolean turned = newConfig.orientation != lastOrientation;
        lastOrientation = newConfig.orientation;
        if (turned) followOrientation(newConfig.orientation);
        buildContentLayout();
        player.refreshAspect();
    }

    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && fullscreenActive) {
            onFullscreenButton(false);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void updateCommentInput() {
        boolean signedIn = Prefs.signedIn(this);
        commentInputBar.setVisibility(signedIn ? View.VISIBLE : View.GONE);
        commentSignIn.setVisibility(signedIn ? View.GONE : View.VISIBLE);
    }

    private void showTab(int index) {
        selectedTab = index;
        applyTabVisibility();
    }

    private void startPlayback() {
        if (playerStarted) return;
        String url;
        String title = "";
        if (video != null) {
            url = video.playUrl;
            if (Build.VERSION.SDK_INT <= 10 && video.playUrlCompat != null
                    && video.playUrlCompat.length() > 0) {
                url = video.playUrlCompat;
            }
            title = video.title;
            HistoryStore.add(this, video);
            addServerHistory();
        } else {
            url = Api.BASE + "/videoplayback/" + Api.seg(videoId) + ".mp4";
        }
        if (url == null || url.length() == 0) {
            Toast.makeText(this, "No video address.", Toast.LENGTH_SHORT).show();
            return;
        }
        openPlayer(url, title, 0, true);
    }

    private void openPlayer(String url, String title, int position, boolean play) {
        playerStarted = true;
        playerUrl = url;
        playerTitle = title;
        thumbnail.setVisibility(View.GONE);
        playOverlay.setVisibility(View.GONE);
        playerRoot.setVisibility(View.VISIBLE);
        player.setTitle(title);
        player.setSource(url, position, play);
    }

    private void showMoreMenu() {
        String[] items = {"Add to playlist", "Add to favorites", "Remove from favorites",
                "Favorites", "Refresh"};
        new AlertDialog.Builder(this)
                .setTitle("More")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) addToPlaylist();
                        else if (which == 1) favorite();
                        else if (which == 2) unfavorite();
                        else if (which == 3) openFavorites();
                        else refreshVideo();
                    }
                })
                .show();
    }

    private void addServerHistory() {
        if (!Prefs.signedIn(this)) return;
        final String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\"><id>"
                + Util.esc(videoId) + "</id></entry>";
        new AsyncTask<Void, Void, String>() {
            protected String doInBackground(Void... params) {
                try {
                    return Api.post("/feeds/api/users/default/watch_history", xml);
                } catch (ApiException e) {
                    return null;
                }
            }
        }.execute();
    }

    private void addToPlaylist() {
        if (!Prefs.signedIn(this)) {
            promptSignIn("Sign in to use playlists.");
            return;
        }
        final String path = Api.url("/feeds/api/users/default/playlists",
                "start-index", "1", "max-results", "50", "v", "2");
        new AsyncTask<Void, Void, List<Playlist>>() {
            private ApiException error;

            protected List<Playlist> doInBackground(Void... params) {
                try {
                    return AtomParser.parsePlaylistFeed(Api.get(path));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not read your playlists.");
                    return null;
                }
            }

            protected void onPostExecute(final List<Playlist> list) {
                if (isFinishing()) return;
                if (list == null) {
                    showError(error, "Could not load playlists.");
                    return;
                }
                final String[] names = new String[list.size() + 1];
                for (int i = 0; i < list.size(); i++) {
                    String title = list.get(i).title;
                    names[i] = title.length() > 0 ? title : "Untitled playlist";
                }
                names[list.size()] = "New playlist...";
                new AlertDialog.Builder(VideoActivity.this)
                        .setTitle("Add to playlist")
                        .setItems(names, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dialog, int which) {
                                if (which == list.size()) {
                                    promptNewPlaylist();
                                } else {
                                    addVideoToPlaylist(list.get(which).id);
                                }
                            }
                        })
                        .show();
            }
        }.execute();
    }

    private void promptNewPlaylist() {
        final EditText input = new EditText(this);
        input.setHint("Playlist name");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("New playlist")
                .setView(input)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        if (name.length() > 0) createPlaylist(name);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void createPlaylist(final String name) {
        String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\"><title>" + Util.esc(name)
                + "</title><summary></summary></entry>";
        new AsyncTask<Void, Void, List<Playlist>>() {
            private ApiException error;

            protected List<Playlist> doInBackground(Void... params) {
                try {
                    return AtomParser.parsePlaylistFeed(Api.post("/feeds/api/users/default/playlists",
                            "<entry xmlns=\"" + XmlNode.ATOM + "\"><title>" + Util.esc(name)
                                    + "</title><summary></summary></entry>"));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not create the playlist.");
                    return null;
                }
            }

            protected void onPostExecute(List<Playlist> list) {
                if (isFinishing()) return;
                if (list == null || list.isEmpty() || list.get(0).id.length() == 0) {
                    showError(error, "Could not create the playlist.");
                    return;
                }
                addVideoToPlaylist(list.get(0).id);
            }
        }.execute();
    }

    private void addVideoToPlaylist(final String playlistId) {
        String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\"><id>"
                + Util.esc(videoId) + "</id></entry>";
        doWrite("/feeds/api/playlists/" + Api.seg(playlistId), xml,
                "Added to playlist.", null, null);
    }

    private void unfavorite() {
        if (!Prefs.signedIn(this)) {
            promptSignIn("Sign in to change favorites.");
            return;
        }
        final String path = "/feeds/api/users/default/favorites/" + Api.seg(videoId);
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    return Api.delete(path);
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String result) {
                if (isFinishing()) return;
                if (result != null) {
                    Toast.makeText(VideoActivity.this, "Removed from favorites.", Toast.LENGTH_SHORT).show();
                } else {
                    showError(error, "Could not remove from favorites.");
                }
            }
        }.execute();
    }

    private void showError(ApiException error, String fallback) {
        if (error != null && error.status == 401) {
            Prefs.clearLogin(VideoActivity.this);
            Toast.makeText(VideoActivity.this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(VideoActivity.this, LoginActivity.class));
        } else {
            Toast.makeText(VideoActivity.this, error != null ? error.getMessage() : fallback,
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openFavorites() {
        if (Prefs.signedIn(this)) {
            startActivity(new Intent(this, FavoritesActivity.class));
        } else {
            promptSignIn("Sign in to see your favorites.");
        }
    }

    private void refreshVideo() {
        video = null;
        infoStatus.setText("Loading...");
        infoStatus.setVisibility(View.VISIBLE);
        hideInfo();
        related.clear();
        relatedFooter.setText("Loading related videos...");
        relatedFooter.setVisibility(View.VISIBLE);
        relatedAdapter.notifyDataSetChanged();
        loadVideo();
        loadRelated();
    }

    private void hideInfo() {
        title.setVisibility(View.GONE);
        meta.setVisibility(View.GONE);
        ratingBox.setVisibility(View.GONE);
        uploaderRow.setVisibility(View.GONE);
        descLabel.setVisibility(View.GONE);
        description.setVisibility(View.GONE);
    }

    private void loadVideo() {
        final String path = Api.url("/feeds/api/videos/" + Api.seg(videoId), "v", "2");
        new AsyncTask<Void, Void, Video>() {
            private String error;

            protected Video doInBackground(Void... params) {
                try {
                    return AtomParser.parseVideo(Api.get(path));
                } catch (ApiException e) {
                    error = e.getMessage();
                    return null;
                } catch (Exception e) {
                    error = "Could not read the video details.";
                    return null;
                }
            }

            protected void onPostExecute(Video v) {
                if (isFinishing()) return;
                if (v == null) {
                    infoStatus.setText(error != null ? error : "Could not load this video.");
                    infoStatus.setVisibility(View.VISIBLE);
                    return;
                }
                bind(v);
            }
        }.execute();
    }

    private void bind(final Video v) {
        video = v;
        infoStatus.setVisibility(View.GONE);
        ThumbLoader.load(thumbnail, v.thumbLarge, 480, 270);
        if (!playerStarted) playOverlay.setVisibility(View.VISIBLE);
        if (!playerStarted) player.setTitle(v.title);

        title.setText(v.title);
        title.setVisibility(View.VISIBLE);

        StringBuilder sb = new StringBuilder();
        String date = Util.formatDate(v.published);
        if (date.length() > 0) sb.append(date).append("  |  ");
        sb.append(Util.formatViews(v.views));
        if (v.category.length() > 0) sb.append("  |  ").append(v.category);
        meta.setText(sb.toString());
        meta.setVisibility(View.VISIBLE);

        userRating = Prefs.getVideoRating(this, videoId);
        updateStars();
        ratingBox.setVisibility(View.VISIBLE);

        if (v.uploader.length() > 0) {
            uploaderRow.setVisibility(View.VISIBLE);
            uploaderButton.setText("by " + v.uploader);
            ThumbLoader.load(uploaderAvatar, Api.BASE + "/avatar/" + Api.seg(v.uploader) + ".jpg",
                    96, 96, R.drawable.avatar_default);
            View.OnClickListener openChannel = new View.OnClickListener() {
                public void onClick(View view) {
                    Intent i = new Intent(VideoActivity.this, ChannelActivity.class);
                    i.putExtra(ChannelActivity.EXTRA_NAME, v.uploader);
                    startActivity(i);
                }
            };
            uploaderButton.setOnClickListener(openChannel);
            uploaderAvatar.setOnClickListener(openChannel);
            setupSubButton(v.uploader);
        } else {
            uploaderRow.setVisibility(View.GONE);
            subName = "";
            updateSubButton();
        }

        description.setText(v.description.length() > 0 ? v.description : "No description.");
        descLabel.setVisibility(View.VISIBLE);
        description.setVisibility(View.VISIBLE);
    }

    private void setupSubButton(String name) {
        subGeneration++;
        subName = name == null ? "" : name;
        subSubscribed = false;
        subBusy = false;
        subLoading = false;
        subStatusLoaded = false;
        String user = Prefs.username(this);
        subIsSelf = Prefs.signedIn(this) && user != null && subName.equalsIgnoreCase(user);
        updateSubButton();
        loadSubStatus();
    }

    private void loadSubStatus() {
        if (subButton == null || subLoading || subBusy || subIsSelf || subStatusLoaded
                || subName.length() == 0 || !Prefs.signedIn(this)) return;
        subLoading = true;
        final String name = subName;
        final int gen = subGeneration;
        new AsyncTask<Void, Void, Boolean>() {
            private ApiException error;

            protected Boolean doInBackground(Void... params) {
                try {
                    return Boolean.valueOf(Subscriptions.contains(Subscriptions.loadNames(), name));
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(Boolean result) {
                if (gen == subGeneration) subLoading = false;
                if (isFinishing() || gen != subGeneration) return;
                if (result != null) {
                    subStatusLoaded = true;
                    subSubscribed = result.booleanValue();
                } else if (error != null && error.status == 401) {
                    Prefs.clearLogin(VideoActivity.this);
                }
                updateSubButton();
            }
        }.execute();
    }

    private void updateSubButton() {
        if (subButton == null) return;
        if (subName.length() == 0 || subIsSelf) {
            subButton.setVisibility(View.GONE);
            return;
        }
        subButton.setVisibility(View.VISIBLE);
        if (subBusy) {
            subButton.setText("...");
            return;
        }
        if (Prefs.signedIn(this) && subSubscribed) {
            subButton.setText("Subscribed");
            subButton.setTextColor(0xFFFFFFFF);
            subButton.setBackgroundResource(R.drawable.btn);
        } else {
            subButton.setText("Subscribe");
            subButton.setTextColor(0xFF994700);
            subButton.setBackgroundResource(R.drawable.btn_yellow);
        }
    }

    private void onSubClick() {
        Prefs.init(this);
        if (!Prefs.signedIn(this)) {
            Toast.makeText(this, "Log in to subscribe to channels.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (subIsSelf || subBusy || subName.length() == 0) return;
        final boolean subscribe = !subSubscribed;
        final String name = subName;
        final int gen = subGeneration;
        subBusy = true;
        updateSubButton();
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    if (subscribe) Subscriptions.subscribe(name);
                    else Subscriptions.unsubscribe(name);
                    return "ok";
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String result) {
                if (isFinishing() || gen != subGeneration) return;
                subBusy = false;
                subStatusLoaded = true;
                if (result != null) {
                    subSubscribed = subscribe;
                    Toast.makeText(VideoActivity.this,
                            subscribe ? "Subscribed." : "Unsubscribed.", Toast.LENGTH_SHORT).show();
                } else if (error != null) {
                    if (error.status == 401) {
                        Prefs.clearLogin(VideoActivity.this);
                        Toast.makeText(VideoActivity.this,
                                "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(VideoActivity.this, error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }
                updateSubButton();
            }
        }.execute();
    }

    private void updateStars() {
        if (video == null) return;
        int full = userRating > 0 ? userRating : (int) Math.round(video.rating);
        if (full < 0) full = 0;
        if (full > 5) full = 5;
        for (int i = 0; i < 5; i++) {
            starButtons[i].setImageResource(i < full
                    ? R.drawable.ic_rating_star_full : R.drawable.ic_rating_star_empty);
        }
        StringBuilder sb = new StringBuilder();
        if (video.ratingCount > 0) {
            sb.append(Util.formatRating(video.rating)).append("/5.0 (")
                    .append(Util.formatCount(video.ratingCount))
                    .append(video.ratingCount == 1 ? " rating)" : " ratings)");
        } else {
            sb.append("No ratings yet");
        }
        if (userRating > 0) {
            sb.append("  |  Your rating: ").append(userRating).append("/5");
        } else {
            sb.append("  |  Tap a star to rate");
        }
        ratingLine.setText(sb.toString());
    }

    private void loadRelated() {
        final String path = Api.url("/feeds/api/videos/" + Api.seg(videoId) + "/related",
                "max-results", "8", "v", "2");
        new AsyncTask<Void, Void, Feed>() {
            private boolean failed;

            protected Feed doInBackground(Void... params) {
                try {
                    return AtomParser.parseVideoFeed(Api.get(path));
                } catch (Exception e) {
                    failed = true;
                    return null;
                }
            }

            protected void onPostExecute(Feed feed) {
                if (isFinishing()) return;
                related.clear();
                if (feed != null) {
                    for (int i = 0; i < feed.videos.size(); i++) {
                        Video rv = feed.videos.get(i);
                        if (!rv.id.equals(videoId)) related.add(rv);
                    }
                }
                relatedAdapter.notifyDataSetChanged();
                if (related.isEmpty()) {
                    relatedFooter.setText(failed ? "Could not load related videos." : "No related videos.");
                    relatedFooter.setVisibility(View.VISIBLE);
                } else {
                    relatedFooter.setVisibility(View.GONE);
                }
            }
        }.execute();
    }

    /** Rates the video 1-5 stars. Tapping the same star again removes the rating. */
    private void rate(final int value) {
        if (!Prefs.signedIn(this)) {
            promptSignIn("Sign in to rate videos.");
            return;
        }
        if (video == null || ratingBusy) return;
        final boolean removing = value == userRating;
        ratingBusy = true;
        String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\" xmlns:gd=\"" + XmlNode.GD
                + "\"><gd:rating value=\"" + (removing ? 0 : value) + "\"/></entry>";
        String msg = removing ? "Rating removed."
                : "You rated this video " + value + (value == 1 ? " star." : " stars.");
        doWrite("/feeds/api/videos/" + Api.seg(videoId) + "/ratings", xml, msg, new Runnable() {
            public void run() {
                ratingBusy = false;
                userRating = removing ? 0 : value;
                Prefs.setVideoRating(VideoActivity.this, videoId, userRating);
                updateStars();
            }
        }, new Runnable() {
            public void run() {
                ratingBusy = false;
            }
        });
    }

    private void favorite() {
        if (!Prefs.signedIn(this)) {
            promptSignIn("Sign in to add favorites.");
            return;
        }
        String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\"><id>"
                + Util.esc(videoId) + "</id></entry>";
        doWrite("/feeds/api/users/default/favorites", xml, "Added to favorites.", null, null);
    }

    private void promptSignIn(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        startActivity(new Intent(this, LoginActivity.class));
    }

    private void doWrite(final String path, final String xml, final String successMsg,
                         final Runnable onSuccess, final Runnable onDone) {
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    return Api.post(path, xml);
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String result) {
                if (isFinishing()) return;
                if (result != null) {
                    Toast.makeText(VideoActivity.this, successMsg, Toast.LENGTH_SHORT).show();
                    if (onSuccess != null) onSuccess.run();
                } else if (error != null) {
                    if (error.status == 401) {
                        Prefs.clearLogin(VideoActivity.this);
                        Toast.makeText(VideoActivity.this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(VideoActivity.this, LoginActivity.class));
                    } else {
                        Toast.makeText(VideoActivity.this, error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }
                if (onDone != null) onDone.run();
            }
        }.execute();
    }

    private void loadComments(int startIndex) {
        commentsLoading = true;
        commentsFailed = false;
        commentsFooter.setText("Loading comments...");
        commentsFooter.setVisibility(View.VISIBLE);
        final int gen = commentGeneration;
        final String path = Api.url("/feeds/api/videos/" + Api.seg(videoId) + "/comments",
                "start-index", String.valueOf(startIndex),
                "max-results", String.valueOf(COMMENT_PAGE_SIZE),
                "v", "2");
        new AsyncTask<Void, Void, CommentPage>() {
            private ApiException error;

            protected CommentPage doInBackground(Void... params) {
                try {
                    return AtomParser.parseCommentFeed(Api.get(path));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not read the comments.");
                    return null;
                }
            }

            protected void onPostExecute(CommentPage page) {
                if (isFinishing() || gen != commentGeneration) return;
                commentsLoading = false;
                if (page != null) {
                    commentTotal = page.totalResults;
                    comments.addAll(page.comments);
                    commentAdapter.notifyDataSetChanged();
                    updateCommentsFooter();
                } else {
                    commentsFailed = true;
                    String msg = error != null ? error.getMessage() : "Could not load comments.";
                    if (comments.isEmpty()) {
                        commentsFooter.setText(msg);
                        commentsFooter.setVisibility(View.VISIBLE);
                    } else {
                        Toast.makeText(VideoActivity.this, msg, Toast.LENGTH_LONG).show();
                        commentsFooter.setVisibility(View.GONE);
                    }
                }
            }
        }.execute();
    }

    private void updateCommentsFooter() {
        if (comments.isEmpty()) {
            commentsFooter.setText("No comments yet. Be the first to comment.");
            commentsFooter.setVisibility(View.VISIBLE);
        } else if (commentTotal > comments.size()) {
            commentsFooter.setText("Scroll for more comments.");
            commentsFooter.setVisibility(View.VISIBLE);
        } else {
            commentsFooter.setVisibility(View.GONE);
        }
    }

    private String voteKey(Comment c) {
        String id = c.id != null && c.id.length() > 0 ? c.id : (c.author + "_" + c.text.hashCode());
        return videoId + "_" + id;
    }

    private void toggleVote(Comment c, int dir) {
        int current = Prefs.getCommentVote(this, voteKey(c));
        int next = current == dir ? 0 : dir;
        Prefs.setCommentVote(this, voteKey(c), next);
        commentAdapter.notifyDataSetChanged();
    }

    private void beginReply(Comment c) {
        if (!Prefs.signedIn(this)) {
            promptSignIn("Sign in to reply.");
            return;
        }
        String tag = "@" + c.author + " ";
        commentInput.setText(tag);
        commentInput.setSelection(tag.length());
        commentInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.showSoftInput(commentInput, InputMethodManager.SHOW_IMPLICIT);
    }

    private void postComment() {
        if (!Prefs.signedIn(this)) {
            Toast.makeText(this, "Sign in to comment.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, LoginActivity.class));
            return;
        }
        String text = commentInput.getText().toString().trim();
        if (text.length() == 0) {
            Toast.makeText(this, "Type a comment first.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Prefs.signatureEnabled(this)) {
            text = text + "\n" + COMMENT_TAG;
        }
        commentPost.setEnabled(false);
        commentPost.setText("Posting...");
        final String path = "/feeds/api/videos/" + Api.seg(videoId) + "/comments";
        final String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\"><content>"
                + Util.esc(text) + "</content></entry>";
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    return Api.post(path, xml);
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String result) {
                if (isFinishing()) return;
                commentPost.setEnabled(true);
                commentPost.setText("Post");
                if (result != null) {
                    commentInput.setText("");
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.hideSoftInputFromWindow(commentInput.getWindowToken(), 0);
                    Comment fresh = null;
                    try {
                        fresh = AtomParser.parseComment(result);
                    } catch (Exception e) {
                        fresh = null;
                    }
                    if (fresh != null) {
                        comments.add(0, fresh);
                        if (commentTotal >= 0) commentTotal++;
                        commentAdapter.notifyDataSetChanged();
                        updateCommentsFooter();
                    } else {
                        commentGeneration++;
                        comments.clear();
                        commentTotal = -1;
                        commentAdapter.notifyDataSetChanged();
                        loadComments(1);
                    }
                    Toast.makeText(VideoActivity.this, "Comment posted.", Toast.LENGTH_SHORT).show();
                } else if (error != null) {
                    if (error.status == 401) {
                        Prefs.clearLogin(VideoActivity.this);
                        Toast.makeText(VideoActivity.this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(VideoActivity.this, LoginActivity.class));
                    } else {
                        Toast.makeText(VideoActivity.this, error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }
            }
        }.execute();
    }

    private class CommentAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(VideoActivity.this);

        public int getCount() {
            return comments.size();
        }

        public Object getItem(int position) {
            return comments.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = inflater.inflate(R.layout.row_comment, parent, false);
            }
            final Comment c = comments.get(position);
            ((TextView) row.findViewById(R.id.author)).setText(c.author);
            ((TextView) row.findViewById(R.id.date)).setText(Util.formatDate(c.published));
            ((TextView) row.findViewById(R.id.body)).setText(c.text);

            Button reply = (Button) row.findViewById(R.id.commentReply);
            reply.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    beginReply(c);
                }
            });
            return row;
        }
    }

    /** Kept in its own class, so old Android versions never load the newer members. */
    private static class NewerApi {
        static int smallestWidthDp(Activity a) {
            return a.getResources().getConfiguration().smallestScreenWidthDp;
        }

        static boolean isMultiWindow(Activity a) {
            return a.isInMultiWindowMode();
        }
    }
}
