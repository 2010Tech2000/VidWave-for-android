package me.vidwave.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows one signed-in video list (uploads, new subscription videos, playlist
 * videos, activity), the server watch history or the local history kept on the
 * device when signed out.
 */
public class FeedActivity extends DrawerActivity {
    public static final String EXTRA_TITLE = "feedTitle";
    public static final String EXTRA_PATH = "feedPath";
    public static final String EXTRA_HISTORY = "feedHistory";
    public static final String EXTRA_EVENTS = "feedEvents";
    public static final String EXTRA_REQUIRED = "feedAuthRequired";
    private static final int PAGE_SIZE = 20;

    private final List<Video> videos = new ArrayList<Video>();
    private VideoAdapter adapter;
    private ListView list;
    private TextView status;
    private Button signInButton;
    private TextView footer;
    private String title = "";
    private String path = "";
    private boolean historyMode;
    private boolean eventsMode;
    private boolean authRequired = true;
    private boolean uploadMode;
    private boolean refreshOnResume;
    private int totalResults = -1;
    private boolean loading;
    private boolean failed;
    private int generation;

    public static void start(Activity a, String title, String path) {
        Intent i = new Intent(a, FeedActivity.class);
        i.putExtra(EXTRA_TITLE, title);
        i.putExtra(EXTRA_PATH, path);
        a.startActivity(i);
    }

    public static void startEvents(Activity a, String title, String path, boolean requireAuth) {
        Intent i = new Intent(a, FeedActivity.class);
        i.putExtra(EXTRA_TITLE, title);
        i.putExtra(EXTRA_PATH, path);
        i.putExtra(EXTRA_EVENTS, true);
        i.putExtra(EXTRA_REQUIRED, requireAuth);
        a.startActivity(i);
    }

    public static void startHistory(Activity a) {
        Intent i = new Intent(a, FeedActivity.class);
        i.putExtra(EXTRA_TITLE, "History");
        i.putExtra(EXTRA_HISTORY, true);
        a.startActivity(i);
    }

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        ThumbLoader.init(this);
        title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title == null) title = "";
        path = getIntent().getStringExtra(EXTRA_PATH);
        if (path == null) path = "";
        historyMode = getIntent().getBooleanExtra(EXTRA_HISTORY, false);
        eventsMode = getIntent().getBooleanExtra(EXTRA_EVENTS, false);
        authRequired = getIntent().getBooleanExtra(EXTRA_REQUIRED, true);
        uploadMode = "My uploads".equals(title);
        setDrawerContentView(R.layout.feed);

        TextView tab = Tabs.add(this, (LinearLayout) findViewById(R.id.feedTabs), title, true);
        tab.setSelected(true);

        if (historyMode) {
            Header.addText(this, "Clear", new View.OnClickListener() {
                public void onClick(View v) {
                    confirmClear();
                }
            });
        }
        if (uploadMode) {
            Header.addText(this, "Upload", new View.OnClickListener() {
                public void onClick(View v) {
                    refreshOnResume = true;
                    startActivity(new Intent(FeedActivity.this, UploadActivity.class));
                }
            });
        }

        status = (TextView) findViewById(R.id.status);
        signInButton = (Button) findViewById(R.id.signInButton);
        signInButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(FeedActivity.this, LoginActivity.class));
            }
        });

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
                    Intent i = new Intent(FeedActivity.this, VideoActivity.class);
                    i.putExtra(VideoActivity.EXTRA_ID, videos.get(position).id);
                    startActivity(i);
                }
            }
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView view, int scrollState) {
            }

            public void onScroll(AbsListView view, int firstVisible, int visibleCount, int totalCount) {
                if (historyMode) return;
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
        if (uploadMode) {
            if (Prefs.signedIn(this)) hideLoginGate();
            else showLoginGate("You must log in to see your uploads.");
        }
        if (historyMode) {
            loadHistory();
            return;
        }
        if (uploadMode && refreshOnResume && Prefs.signedIn(this)) {
            refreshOnResume = false;
            generation++;
            resetState();
            hideSignIn();
            loadPage(1);
            return;
        }
        if (authRequired && !Prefs.signedIn(this)) {
            generation++;
            loading = false;
            showSignIn("Sign in to see " + title.toLowerCase() + ".");
            return;
        }
        hideSignIn();
        if (videos.isEmpty() && !loading) {
            generation++;
            resetState();
            loadPage(1);
        }
    }

    private void resetState() {
        loading = false;
        failed = false;
        totalResults = -1;
        videos.clear();
        adapter.notifyDataSetChanged();
    }

    private void showSignIn(String msg) {
        status.setText(msg);
        status.setVisibility(View.VISIBLE);
        signInButton.setVisibility(View.VISIBLE);
        footer.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
    }

    private void hideSignIn() {
        signInButton.setVisibility(View.GONE);
        list.setVisibility(View.VISIBLE);
        status.setVisibility(View.GONE);
    }

    private void loadHistory() {
        generation++;
        loading = false;
        failed = false;
        videos.clear();
        adapter.notifyDataSetChanged();
        signInButton.setVisibility(View.GONE);
        if (!Prefs.signedIn(this)) {
            loadLocalHistory(null);
            return;
        }
        loading = true;
        status.setText("Loading history...");
        status.setVisibility(View.VISIBLE);
        list.setVisibility(View.VISIBLE);
        final int gen = generation;
        final String url = Api.url("/feeds/api/users/default/watch_history",
                "start-index", "1", "max-results", "50", "v", "2");
        new AsyncTask<Void, Void, Feed>() {
            private ApiException error;

            protected Feed doInBackground(Void... params) {
                try {
                    return AtomParser.parseVideoFeed(Api.get(url));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not read your history.");
                    return null;
                }
            }

            protected void onPostExecute(Feed feed) {
                if (isFinishing() || gen != generation) return;
                loading = false;
                if (feed != null) {
                    status.setVisibility(View.GONE);
                    videos.addAll(feed.videos);
                    adapter.notifyDataSetChanged();
                    if (videos.isEmpty()) {
                        status.setText("Videos you watch will show up here.");
                        status.setVisibility(View.VISIBLE);
                    }
                } else if (error != null && error.status == 401) {
                    Prefs.clearLogin(FeedActivity.this);
                    loadLocalHistory(null);
                } else {
                    loadLocalHistory(error != null ? error.getMessage() : "Could not load history.");
                }
            }
        }.execute();
    }

    private void loadLocalHistory(String extraMessage) {
        generation++;
        loading = false;
        videos.clear();
        videos.addAll(HistoryStore.load(this));
        adapter.notifyDataSetChanged();
        footer.setVisibility(View.GONE);
        list.setVisibility(View.VISIBLE);
        if (videos.isEmpty()) {
            status.setText(extraMessage != null ? extraMessage
                    : "Videos you watch will show up here.");
            status.setVisibility(View.VISIBLE);
        } else {
            status.setVisibility(View.GONE);
        }
    }

    private void confirmClear() {
        if (videos.isEmpty()) {
            Toast.makeText(this, "History is empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Clear history")
                .setMessage("Remove all videos from your history?")
                .setPositiveButton("Clear", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        clearHistory();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void clearHistory() {
        if (!Prefs.signedIn(this)) {
            HistoryStore.clear(FeedActivity.this);
            loadLocalHistory(null);
            Toast.makeText(FeedActivity.this, "History cleared.", Toast.LENGTH_SHORT).show();
            return;
        }
        final String path = "/feeds/api/users/default/watch_history/actions/clear";
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    return Api.post(path, "");
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String result) {
                if (isFinishing()) return;
                if (result != null) {
                    HistoryStore.clear(FeedActivity.this);
                    Toast.makeText(FeedActivity.this, "History cleared.", Toast.LENGTH_SHORT).show();
                    loadHistory();
                } else if (error != null && error.status == 401) {
                    Prefs.clearLogin(FeedActivity.this);
                    HistoryStore.clear(FeedActivity.this);
                    loadHistory();
                    Toast.makeText(FeedActivity.this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
                } else if (error != null) {
                    Toast.makeText(FeedActivity.this, error.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        }.execute();
    }

    private void loadPage(int startIndex) {
        loading = true;
        failed = false;
        footer.setText("Loading...");
        footer.setVisibility(View.VISIBLE);
        final int gen = generation;
        final String url = Api.url(path,
                "start-index", String.valueOf(startIndex),
                "max-results", String.valueOf(eventsMode ? 20 : PAGE_SIZE),
                "v", "2");
        new AsyncTask<Void, Void, Feed>() {
            private ApiException error;

            protected Feed doInBackground(Void... params) {
                try {
                    String xml = Api.get(url);
                    return eventsMode ? AtomParser.parseEventFeed(xml) : AtomParser.parseVideoFeed(xml);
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
                    if (eventsMode) {
                        videos.addAll(feed.videos);
                        totalResults = videos.size();
                    } else {
                        totalResults = feed.totalResults;
                        videos.addAll(feed.videos);
                    }
                    adapter.notifyDataSetChanged();
                    if (videos.isEmpty()) {
                        footer.setText("Nothing here yet.");
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        footer.setVisibility(View.GONE);
                    }
                } else {
                    failed = true;
                    String msg = error != null ? error.getMessage() : "Could not load videos.";
                    if (error != null && error.status == 401 && authRequired) {
                        Prefs.clearLogin(FeedActivity.this);
                        showSignIn("Your sign-in expired. Sign in again.");
                    } else if (videos.isEmpty()) {
                        footer.setText(msg);
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        Toast.makeText(FeedActivity.this, msg, Toast.LENGTH_LONG).show();
                        footer.setVisibility(View.GONE);
                    }
                }
            }
        }.execute();
    }
}
