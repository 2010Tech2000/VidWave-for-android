package me.vidwave.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Search channels and follow or unfollow them. */
public class AddChannelsActivity extends DrawerActivity {
    private final List<Channel> channels = new ArrayList<Channel>();
    private final List<String> subscribed = new ArrayList<String>();
    private ChannelAdapter adapter;
    private EditText queryInput;
    private ListView list;
    private TextView status;
    private Button signInButton;
    private TextView tab;
    private boolean loadingSubs;
    private boolean subsLoaded;
    private boolean loading;
    private int generation;
    private String busyName;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        ThumbLoader.init(this);
        setDrawerContentView(R.layout.add_channels);

        tab = Tabs.add(this, (LinearLayout) findViewById(R.id.channelTabs), "Suggested channels", true);
        tab.setSelected(true);

        queryInput = (EditText) findViewById(R.id.query);
        queryInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    startSearch();
                    return true;
                }
                return false;
            }
        });
        findViewById(R.id.goButton).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startSearch();
            }
        });

        status = (TextView) findViewById(R.id.status);
        signInButton = (Button) findViewById(R.id.signInButton);
        signInButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(AddChannelsActivity.this, LoginActivity.class));
            }
        });

        list = (ListView) findViewById(R.id.list);
        adapter = new ChannelAdapter();
        list.setAdapter(adapter);
    }

    protected void onResume() {
        super.onResume();
        if (!Prefs.signedIn(this)) {
            generation++;
            loading = false;
            loadingSubs = false;
            subsLoaded = false;
            subscribed.clear();
            channels.clear();
            adapter.notifyDataSetChanged();
            status.setText("Sign in to follow channels.");
            status.setVisibility(View.VISIBLE);
            signInButton.setVisibility(View.VISIBLE);
            list.setVisibility(View.GONE);
            return;
        }
        signInButton.setVisibility(View.GONE);
        if (!subsLoaded && !loadingSubs) loadSubscribed();
        if (channels.isEmpty() && !loading) {
            loadSuggestions();
        } else if (!channels.isEmpty()) {
            status.setVisibility(View.GONE);
            list.setVisibility(View.VISIBLE);
        }
    }

    private void loadSubscribed() {
        loadingSubs = true;
        final String url = Api.url("/feeds/api/users/default/subscriptions",
                "start-index", "1", "max-results", "50", "v", "2");
        new AsyncTask<Void, Void, List<Channel>>() {
            private ApiException error;

            protected List<Channel> doInBackground(Void... params) {
                try {
                    return AtomParser.parseChannelFeed(Api.get(url));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not read your subscriptions.");
                    return null;
                }
            }

            protected void onPostExecute(List<Channel> result) {
                loadingSubs = false;
                if (isFinishing()) return;
                if (result != null) {
                    subsLoaded = true;
                    subscribed.clear();
                    for (int i = 0; i < result.size(); i++) {
                        Channel ch = result.get(i);
                        if (ch.name.length() > 0) subscribed.add(ch.name);
                    }
                    for (int i = 0; i < channels.size(); i++) {
                        channels.get(i).subscribed = subscribed.contains(channels.get(i).name);
                    }
                    adapter.notifyDataSetChanged();
                } else if (error != null && error.status == 401) {
                    Prefs.clearLogin(AddChannelsActivity.this);
                    onResume();
                }
            }
        }.execute();
    }

    private void loadSuggestions() {
        loading = true;
        tab.setText("Suggested channels");
        status.setText("Loading suggested channels...");
        status.setVisibility(View.VISIBLE);
        list.setVisibility(View.GONE);
        final int gen = ++generation;
        final String url = Api.url("/feeds/api/users/default/suggestion",
                "type", "channel", "max-results", "25", "v", "2");
        runLoad(url, gen, "Could not load suggested channels.",
                "No suggestions right now. Search for a channel above.");
    }

    private void startSearch() {
        final String q = queryInput.getText().toString().trim();
        if (q.length() == 0) {
            Toast.makeText(this, "Type a channel name.", Toast.LENGTH_SHORT).show();
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(queryInput.getWindowToken(), 0);
        loading = true;
        tab.setText("Search results");
        status.setText("Searching...");
        status.setVisibility(View.VISIBLE);
        list.setVisibility(View.GONE);
        final int gen = ++generation;
        final String url = Api.url("/feeds/api/channels", "q", q, "max-results", "25", "v", "2");
        runLoad(url, gen, "Could not search channels.", "No channels found.");
    }

    private void runLoad(final String url, final int gen, final String errorMsg, final String emptyMsg) {
        new AsyncTask<Void, Void, List<Channel>>() {
            private ApiException error;

            protected List<Channel> doInBackground(Void... params) {
                try {
                    return AtomParser.parseChannelFeed(Api.get(url));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, errorMsg);
                    return null;
                }
            }

            protected void onPostExecute(List<Channel> result) {
                if (isFinishing() || gen != generation) return;
                loading = false;
                if (result != null) {
                    channels.clear();
                    for (int i = 0; i < result.size(); i++) {
                        Channel ch = result.get(i);
                        if (ch.name.length() == 0) continue;
                        ch.subscribed = subscribed.contains(ch.name);
                        channels.add(ch);
                    }
                    adapter.notifyDataSetChanged();
                    if (channels.isEmpty()) {
                        status.setText(emptyMsg);
                        status.setVisibility(View.VISIBLE);
                        list.setVisibility(View.GONE);
                    } else {
                        status.setVisibility(View.GONE);
                        list.setVisibility(View.VISIBLE);
                    }
                } else {
                    if (error != null && error.status == 401) {
                        Prefs.clearLogin(AddChannelsActivity.this);
                        onResume();
                        return;
                    }
                    channels.clear();
                    adapter.notifyDataSetChanged();
                    status.setText(error != null ? error.getMessage() : errorMsg);
                    status.setVisibility(View.VISIBLE);
                    list.setVisibility(View.GONE);
                }
            }
        }.execute();
    }

    private void toggle(final Channel ch) {
        if (!Prefs.signedIn(this)) {
            Toast.makeText(this, "Sign in to follow channels.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, LoginActivity.class));
            return;
        }
        if (ch.subscribed) {
            new AlertDialog.Builder(this)
                    .setTitle("Unsubscribe")
                    .setMessage("Unsubscribe from " + ch.title + "?")
                    .setPositiveButton("Unsubscribe", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int which) {
                            doUnsubscribe(ch);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            doSubscribe(ch);
        }
    }

    private void handleError(ApiException error, String fallback) {
        if (error != null && error.status == 401) {
            Prefs.clearLogin(AddChannelsActivity.this);
            Toast.makeText(this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
            onResume();
        } else {
            Toast.makeText(this, error != null ? error.getMessage() : fallback, Toast.LENGTH_LONG).show();
        }
    }

    private void doSubscribe(final Channel ch) {
        if (busyName != null) return;
        busyName = ch.name;
        adapter.notifyDataSetChanged();
        final String path = "/feeds/api/users/default/subscriptions";
        final String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\" xmlns:yt=\"" + XmlNode.YT
                + "\"><yt:username>" + Util.esc(ch.name) + "</yt:username></entry>";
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
                busyName = null;
                if (result != null) {
                    ch.subscribed = true;
                    if (!subscribed.contains(ch.name)) subscribed.add(ch.name);
                    Toast.makeText(AddChannelsActivity.this, "Subscribed to " + ch.title + ".", Toast.LENGTH_SHORT).show();
                } else {
                    handleError(error, "Could not subscribe.");
                }
                adapter.notifyDataSetChanged();
            }
        }.execute();
    }

    private void doUnsubscribe(final Channel ch) {
        if (busyName != null) return;
        busyName = ch.name;
        adapter.notifyDataSetChanged();
        final String path = "/feeds/api/users/default/subscriptions/" + Api.seg(ch.name);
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
                busyName = null;
                if (result != null) {
                    ch.subscribed = false;
                    subscribed.remove(ch.name);
                    Toast.makeText(AddChannelsActivity.this, "Unsubscribed from " + ch.title + ".", Toast.LENGTH_SHORT).show();
                } else {
                    handleError(error, "Could not unsubscribe.");
                }
                adapter.notifyDataSetChanged();
            }
        }.execute();
    }

    private class ChannelAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(AddChannelsActivity.this);

        public int getCount() {
            return channels.size();
        }

        public Object getItem(int position) {
            return channels.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) row = inflater.inflate(R.layout.row_channel, parent, false);
            final Channel ch = channels.get(position);

            ImageView avatar = (ImageView) row.findViewById(R.id.avatar);
            ThumbLoader.load(avatar, ch.avatarUrl, 96, 96, R.drawable.avatar_default);

            ((TextView) row.findViewById(R.id.name)).setText(ch.title);
            TextView meta = (TextView) row.findViewById(R.id.meta);
            StringBuilder sb = new StringBuilder();
            if (ch.subscribers >= 0) {
                sb.append(Util.formatCount(ch.subscribers))
                        .append(ch.subscribers == 1 ? " subscriber" : " subscribers");
            }
            if (ch.summary.length() > 0) {
                if (sb.length() > 0) sb.append("  |  ");
                sb.append(ch.summary.replace('\n', ' ').replace('\r', ' '));
            }
            meta.setText(sb.toString());

            Button btn = (Button) row.findViewById(R.id.subButton);
            btn.setVisibility(View.GONE);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i = new Intent(AddChannelsActivity.this, ChannelActivity.class);
                    i.putExtra(ChannelActivity.EXTRA_NAME, ch.name);
                    startActivity(i);
                }
            });
            return row;
        }
    }
}
