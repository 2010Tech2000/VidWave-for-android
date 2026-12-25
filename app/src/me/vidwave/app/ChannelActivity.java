package me.vidwave.app;

import android.app.Activity;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class ChannelActivity extends DrawerActivity {
    public static final String EXTRA_NAME = "channelName";
    private static final int PAGE_SIZE = 20;
    private static final int TAB_UPLOADS = 0;
    private static final int TAB_ACTIVITY = 1;

    private String channelName;
    private final List<Video> videos = new ArrayList<Video>();
    private VideoAdapter adapter;
    private ListView list;
    private TextView footer;
    private TextView nameView;
    private TextView metaView;
    private TextView summaryView;
    private TextView uploadsTab;
    private TextView[] channelTabs;
    private int activeTab = TAB_UPLOADS;
    private ImageView avatar;
    private Button subButton;
    private String canonicalName = "";
    private boolean subscribed;
    private boolean subBusy;
    private boolean isSelf;
    private boolean subStatusLoaded;
    private int totalResults = -1;
    private boolean loading;
    private boolean failed;
    private int generation;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        channelName = getIntent().getStringExtra(EXTRA_NAME);
        if (channelName == null || channelName.length() == 0) {
            finish();
            return;
        }
        Prefs.init(this);
        ThumbLoader.init(this);
        setDrawerContentView(R.layout.channel);

        nameView = (TextView) findViewById(R.id.name);
        metaView = (TextView) findViewById(R.id.channelMeta);
        summaryView = (TextView) findViewById(R.id.summary);
        avatar = (ImageView) findViewById(R.id.avatar);
        nameView.setText(channelName);
        canonicalName = channelName;
        subButton = (Button) findViewById(R.id.subButton);
        subButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onSubClick();
            }
        });
        updateSubButton();

        LinearLayout tabBar = (LinearLayout) findViewById(R.id.channelTabs);
        channelTabs = new TextView[2];
        String[] tabNames = {"Uploads", "Activity"};
        for (int i = 0; i < tabNames.length; i++) {
            final int index = i;
            channelTabs[i] = Tabs.add(this, tabBar, tabNames[i], true);
            channelTabs[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    selectChannelTab(index);
                }
            });
        }
        Tabs.select(channelTabs, TAB_UPLOADS);
        uploadsTab = channelTabs[TAB_UPLOADS];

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
                    Intent i = new Intent(ChannelActivity.this, VideoActivity.class);
                    i.putExtra(VideoActivity.EXTRA_ID, videos.get(position).id);
                    startActivity(i);
                }
            }
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView view, int scrollState) {
            }

            public void onScroll(AbsListView view, int firstVisible, int visibleCount, int totalCount) {
                if (activeTab != TAB_UPLOADS) return;
                int last = firstVisible + visibleCount;
                if (!loading && !failed && totalResults > videos.size()
                        && last >= adapter.getCount() - 3) {
                    loadPage(videos.size() + 1);
                }
            }
        });

        loadProfile();
        loadPage(1);
    }

    private void loadProfile() {
        final String path = Api.url("/feeds/api/channels/" + Api.seg(channelName), "v", "2");
        new AsyncTask<Void, Void, Channel>() {
            protected Channel doInBackground(Void... params) {
                try {
                    return AtomParser.parseChannel(Api.get(path));
                } catch (Exception e) {
                    // Older channels may only have the users profile.
                    try {
                        String oldPath = Api.url("/feeds/api/users/" + Api.seg(channelName), "v", "2");
                        return AtomParser.parseChannel(Api.get(oldPath));
                    } catch (Exception ex) {
                        return null;
                    }
                }
            }

            protected void onPostExecute(Channel ch) {
                if (isFinishing() || ch == null) return;
                nameView.setText(ch.title);
                summaryView.setText(ch.summary.length() > 0 ? ch.summary : "No channel description.");
                ThumbLoader.load(avatar, ch.avatarUrl, 144, 144);
                StringBuilder meta = new StringBuilder();
                if (ch.subscribers >= 0) {
                    meta.append(Util.formatCount(ch.subscribers))
                            .append(ch.subscribers == 1 ? " subscriber" : " subscribers");
                }
                if (ch.views >= 0) {
                    if (meta.length() > 0) meta.append("  |  ");
                    meta.append(Util.formatCount(ch.views)).append(" channel views");
                }
                if (meta.length() > 0) {
                    metaView.setText(meta.toString());
                    metaView.setVisibility(View.VISIBLE);
                } else {
                    metaView.setVisibility(View.GONE);
                }
                if (ch.uploadsCount >= 0) uploadsTab.setText("Uploads (" + ch.uploadsCount + ")");
                if (ch.name.length() > 0) canonicalName = ch.name;
                isSelf = Prefs.signedIn(ChannelActivity.this)
                        && canonicalName.equalsIgnoreCase(Prefs.username(ChannelActivity.this));
                updateSubButton();
            }
        }.execute();
    }

    protected void onResume() {
        super.onResume();
        Prefs.init(this);
        isSelf = Prefs.signedIn(this)
                && canonicalName.equalsIgnoreCase(Prefs.username(this));
        updateSubButton();
        loadSubStatus();
    }

    private void loadSubStatus() {
        if (!Prefs.signedIn(this) || isSelf) {
            subStatusLoaded = false;
            subscribed = false;
            updateSubButton();
            return;
        }
        final String name = canonicalName;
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
                if (isFinishing() || subBusy) return;
                if (result != null) {
                    subStatusLoaded = true;
                    subscribed = result.booleanValue();
                } else if (error != null && error.status == 401) {
                    Prefs.clearLogin(ChannelActivity.this);
                }
                updateSubButton();
            }
        }.execute();
    }

    private void updateSubButton() {
        if (subButton == null) return;
        if (isSelf) {
            subButton.setVisibility(View.GONE);
            return;
        }
        subButton.setVisibility(View.VISIBLE);
        if (subBusy) {
            subButton.setText("...");
            return;
        }
        if (Prefs.signedIn(this) && subscribed) {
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
        if (isSelf || subBusy) return;
        final boolean subscribe = !subscribed;
        final String name = canonicalName;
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
                if (isFinishing()) return;
                subBusy = false;
                if (result != null) {
                    subscribed = subscribe;
                    Toast.makeText(ChannelActivity.this, subscribe
                            ? "Subscribed." : "Unsubscribed.", Toast.LENGTH_SHORT).show();
                } else if (error != null) {
                    if (error.status == 401) {
                        Prefs.clearLogin(ChannelActivity.this);
                        Toast.makeText(ChannelActivity.this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(ChannelActivity.this, LoginActivity.class));
                    } else {
                        Toast.makeText(ChannelActivity.this, error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }
                updateSubButton();
            }
        }.execute();
    }

    private void selectChannelTab(int index) {
        if (index == activeTab || index < 0 || index >= channelTabs.length) return;
        activeTab = index;
        Tabs.select(channelTabs, index);
        generation++;
        loading = false;
        failed = false;
        totalResults = -1;
        videos.clear();
        adapter.notifyDataSetChanged();
        list.setSelection(0);
        loadPage(1);
    }

    private void loadPage(int startIndex) {
        loading = true;
        failed = false;
        final boolean activity = activeTab == TAB_ACTIVITY;
        footer.setText(activity ? "Loading activity..." : "Loading uploads...");
        footer.setVisibility(View.VISIBLE);
        final int gen = generation;
        final String name = canonicalName.length() > 0 ? canonicalName : channelName;
        final String path = activity
                ? Api.url("/feeds/api/events", "author", name,
                        "start-index", String.valueOf(startIndex),
                        "max-results", String.valueOf(PAGE_SIZE), "v", "2")
                : Api.url("/feeds/api/users/" + Api.seg(channelName) + "/uploads",
                        "start-index", String.valueOf(startIndex),
                        "max-results", String.valueOf(PAGE_SIZE), "v", "2");
        new AsyncTask<Void, Void, Feed>() {
            private ApiException error;

            protected Feed doInBackground(Void... params) {
                try {
                    String xml = Api.get(path);
                    return activity ? AtomParser.parseEventFeed(xml) : AtomParser.parseVideoFeed(xml);
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, activity
                            ? "Could not read the activity." : "Could not read the uploads.");
                    return null;
                }
            }

            protected void onPostExecute(Feed feed) {
                if (isFinishing() || gen != generation) return;
                loading = false;
                if (feed != null) {
                    if (activity) {
                        videos.addAll(feed.videos);
                        totalResults = videos.size();
                    } else {
                        totalResults = feed.totalResults;
                        videos.addAll(feed.videos);
                    }
                    adapter.notifyDataSetChanged();
                    if (videos.isEmpty()) {
                        footer.setText(activity ? "No recent activity." : "No public uploads.");
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        footer.setVisibility(View.GONE);
                    }
                } else {
                    failed = true;
                    String msg = error != null ? error.getMessage()
                            : (activity ? "Could not load activity." : "Could not load uploads.");
                    if (videos.isEmpty()) {
                        footer.setText(msg);
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        Toast.makeText(ChannelActivity.this, msg, Toast.LENGTH_LONG).show();
                        footer.setVisibility(View.GONE);
                    }
                }
            }
        }.execute();
    }
}
