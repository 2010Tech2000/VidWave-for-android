package me.vidwave.app;

import android.app.Activity;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class FavoritesActivity extends DrawerActivity {
    private static final int PAGE_SIZE = 20;

    private final List<Video> videos = new ArrayList<Video>();
    private VideoAdapter adapter;
    private ListView list;
    private TextView status;
    private TextView footer;
    private int totalResults = -1;
    private boolean loading;
    private boolean failed;
    private int generation;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        ThumbLoader.init(this);
        setDrawerContentView(R.layout.favorites);

        TextView favTab = Tabs.add(this, (LinearLayout) findViewById(R.id.favTabs), "Favorites", true);
        favTab.setSelected(true);

        status = (TextView) findViewById(R.id.status);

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
                if (position < videos.size()) {
                    Intent i = new Intent(FavoritesActivity.this, VideoActivity.class);
                    i.putExtra(VideoActivity.EXTRA_ID, videos.get(position).id);
                    startActivity(i);
                }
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
    }

    protected void onResume() {
        super.onResume();
        Prefs.init(this);
        if (!Prefs.signedIn(this)) {
            showSignedOut("You must log in to see your favorites.");
            return;
        }
        hideLoginGate();
        if (videos.isEmpty() && !loading) {
            generation++;
            loading = false;
            failed = false;
            totalResults = -1;
            loadPage(1);
        }
    }

    private void showSignedOut(String message) {
        generation++;
        loading = false;
        videos.clear();
        adapter.notifyDataSetChanged();
        status.setVisibility(View.GONE);
        footer.setVisibility(View.GONE);
        showLoginGate(message);
    }

    private void loadPage(int startIndex) {
        loading = true;
        failed = false;
        status.setVisibility(View.GONE);
        footer.setText("Loading favorites...");
        footer.setVisibility(View.VISIBLE);
        final int gen = generation;
        final String path = Api.url("/feeds/api/users/default/favorites",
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
                    error = new ApiException(-1, "Could not read your favorites.");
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
                        footer.setText("No favorites yet.");
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        footer.setVisibility(View.GONE);
                    }
                } else {
                    failed = true;
                    String msg = error != null ? error.getMessage() : "Could not load favorites.";
                    if (error != null && error.status == 401) {
                        Prefs.clearLogin(FavoritesActivity.this);
                        showSignedOut("Your sign-in expired. Sign in again.");
                    } else if (videos.isEmpty()) {
                        footer.setText(msg);
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        Toast.makeText(FavoritesActivity.this, msg, Toast.LENGTH_LONG).show();
                        footer.setVisibility(View.GONE);
                    }
                }
            }
        }.execute();
    }
}
