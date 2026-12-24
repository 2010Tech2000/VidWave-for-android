package me.vidwave.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class HomeActivity extends DrawerActivity {
    public static final String EXTRA_FEED = "feedId";
    public static final String[] FEED_IDS = {
            "most_recent", "recently_featured", "most_viewed", "top_rated",
            "trending_videos", "most_popular", "top_favorites",
            "most_discussed", "most_responded", "most_linked",
            "most_shared", "watch_on_mobile"
    };
    private static final String[] FEED_NAMES = {
            "Most recent", "Featured", "Most viewed", "Top rated",
            "Trending", "Most popular", "Top favorites",
            "Most discussed", "Most responded", "Most linked",
            "Most shared", "Mobile"
    };
    private static final int PAGE_SIZE = 20;
    private static final int MENU_REFRESH = 1;
    private static final int MENU_FAVORITES = 2;

    private final List<Video> videos = new ArrayList<Video>();
    private VideoAdapter adapter;
    private ListView list;
    private TextView footer;
    private TextView[] tabs;
    private HorizontalScrollView tabsScroll;
    private String feedId = FEED_IDS[0];
    private int totalResults = -1;
    private boolean loading;
    private boolean failed;
    private int generation;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        ThumbLoader.init(this);
        setDrawerContentView(R.layout.home);

        Header.addIcon(this, R.drawable.ic_search, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, SearchActivity.class));
            }
        });

        tabsScroll = (HorizontalScrollView) findViewById(R.id.feedTabsScroll);
        LinearLayout tabBar = (LinearLayout) findViewById(R.id.feedTabs);
        tabs = new TextView[FEED_IDS.length];
        for (int i = 0; i < FEED_IDS.length; i++) {
            final int index = i;
            tabs[i] = Tabs.add(this, tabBar, FEED_NAMES[i], false);
            tabs[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    selectFeed(index);
                }
            });
        }
        int initial = indexOfFeed(getIntent().getStringExtra(EXTRA_FEED));
        if (initial < 0) initial = 0;
        feedId = FEED_IDS[initial];
        Tabs.select(tabs, initial);
        scrollToTab(tabs[initial]);

        list = (ListView) findViewById(R.id.list);
        footer = new TextView(this);
        int pad = Util.dp(this, 14);
        footer.setPadding(pad, pad, pad, pad);
        footer.setGravity(Gravity.CENTER);
        footer.setTextColor(getResources().getColor(R.color.dim));
        footer.setTextSize(13);
        footer.setVisibility(View.GONE);
        list.addFooterView(footer, null, false);

        adapter = new VideoAdapter(this, videos);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < videos.size()) openVideo(videos.get(position));
            }
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView view, int scrollState) {
            }

            public void onScroll(AbsListView view, int firstVisible, int visibleCount, int totalCount) {
                int last = firstVisible + visibleCount;
                if (!loading && !failed && totalResults > videos.size()
                        && last >= adapter.getCount() - 3) {
                    loadPage(videos.size() + 1);
                }
            }
        });

        loadFirst();
    }

    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null) {
            String feed = intent.getStringExtra(EXTRA_FEED);
            if (feed != null) showFeed(feed);
        }
    }

    protected void onResume() {
        super.onResume();
        Prefs.init(this);
    }

    private int indexOfFeed(String id) {
        if (id == null) return -1;
        for (int i = 0; i < FEED_IDS.length; i++) {
            if (FEED_IDS[i].equals(id)) return i;
        }
        return -1;
    }

    /** Shows one of the standard feeds (used by the side panel). */
    public void showFeed(String id) {
        int index = indexOfFeed(id);
        if (index < 0) return;
        Tabs.select(tabs, index);
        scrollToTab(tabs[index]);
        list.setSelection(0);
        if (!FEED_IDS[index].equals(feedId) || videos.isEmpty()) {
            feedId = FEED_IDS[index];
            loadFirst();
        }
    }

    private void selectFeed(int index) {
        if (index < 0 || index >= FEED_IDS.length) return;
        Tabs.select(tabs, index);
        scrollToTab(tabs[index]);
        if (FEED_IDS[index].equals(feedId)) return;
        feedId = FEED_IDS[index];
        loadFirst();
    }

    private void scrollToTab(TextView tab) {
        final int x = Math.max(0, tab.getLeft() - Util.dp(this, 12));
        tabsScroll.post(new Runnable() {
            public void run() {
                tabsScroll.smoothScrollTo(x, 0);
            }
        });
    }

    private void openFavorites() {
        if (Prefs.signedIn(this)) {
            startActivity(new Intent(this, FavoritesActivity.class));
        } else {
            Toast.makeText(this, "Sign in to see your favorites.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, LoginActivity.class));
        }
    }

    private void openVideo(Video v) {
        Intent i = new Intent(this, VideoActivity.class);
        i.putExtra(VideoActivity.EXTRA_ID, v.id);
        startActivity(i);
    }

    private void loadFirst() {
        generation++;
        loading = false;
        failed = false;
        totalResults = -1;
        videos.clear();
        adapter.notifyDataSetChanged();
        loadPage(1);
    }

    private void loadPage(int startIndex) {
        loading = true;
        failed = false;
        footer.setText("Loading...");
        footer.setVisibility(View.VISIBLE);
        final int gen = generation;
        final String path = Api.url("/feeds/api/standardfeeds/" + feedId,
                "start-index", String.valueOf(startIndex),
                "max-results", String.valueOf(PAGE_SIZE),
                "v", "2");
        new AsyncTask<Void, Void, Feed>() {
            private ApiException error;

            protected Feed doInBackground(Void... params) {
                try {
                    return AtomParser.parseVideoFeed(Api.get(path));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not read the response from VidWave.");
                    return null;
                }
            }

            protected void onPostExecute(Feed feed) {
                if (isFinishing() || gen != generation) return;
                loading = false;
                if (feed != null) {
                    totalResults = feed.totalResults;
                    videos.addAll(feed.videos);
                    adapter.notifyDataSetChanged();
                    if (videos.isEmpty()) {
                        footer.setText("No videos in this feed.");
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        footer.setVisibility(View.GONE);
                    }
                } else {
                    failed = true;
                    String msg = error != null ? error.getMessage() : "Could not load videos.";
                    if (videos.isEmpty()) {
                        footer.setText(msg);
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        Toast.makeText(HomeActivity.this, msg, Toast.LENGTH_LONG).show();
                        footer.setVisibility(View.GONE);
                    }
                }
            }
        }.execute();
    }

    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_REFRESH, 0, "Refresh");
        menu.add(0, MENU_FAVORITES, 0, "Favorites");
        return true;
    }

    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_REFRESH) {
            loadFirst();
            return true;
        }
        if (item.getItemId() == MENU_FAVORITES) {
            openFavorites();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
