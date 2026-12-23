package me.vidwave.app;

import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class PlaylistsActivity extends DrawerActivity {
    private final List<Playlist> items = new ArrayList<Playlist>();
    private PlaylistAdapter adapter;
    private ListView list;
    private TextView status;
    private Button signInButton;
    private boolean loading;
    private boolean loaded;
    private int generation;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        ThumbLoader.init(this);
        setDrawerContentView(R.layout.playlists);

        TextView tab = Tabs.add(this, (LinearLayout) findViewById(R.id.playlistTabs), "Playlists", true);
        tab.setSelected(true);

        status = (TextView) findViewById(R.id.status);
        signInButton = (Button) findViewById(R.id.signInButton);
        signInButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(PlaylistsActivity.this, LoginActivity.class));
            }
        });

        list = (ListView) findViewById(R.id.list);
        adapter = new PlaylistAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < items.size()) {
                    Playlist p = items.get(position);
                    FeedActivity.start(PlaylistsActivity.this, p.title,
                            "/feeds/api/playlists/" + Api.seg(p.id));
                }
            }
        });
    }

    protected void onResume() {
        super.onResume();
        if (!Prefs.signedIn(this)) {
            generation++;
            loading = false;
            loaded = false;
            items.clear();
            adapter.notifyDataSetChanged();
            showSignIn("Sign in to see your playlists.");
            return;
        }
        signInButton.setVisibility(View.GONE);
        if (!loaded && !loading) {
            generation++;
            load();
        } else if (loaded) {
            list.setVisibility(View.VISIBLE);
            status.setVisibility(View.GONE);
        }
    }

    private void showSignIn(String msg) {
        status.setText(msg);
        status.setVisibility(View.VISIBLE);
        signInButton.setVisibility(View.VISIBLE);
        list.setVisibility(View.GONE);
    }

    private void load() {
        loading = true;
        status.setText("Loading playlists...");
        status.setVisibility(View.VISIBLE);
        signInButton.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
        final int gen = generation;
        final String url = Api.url("/feeds/api/users/default/playlists",
                "start-index", "1", "max-results", "50", "v", "2");
        new AsyncTask<Void, Void, List<Playlist>>() {
            private ApiException error;

            protected List<Playlist> doInBackground(Void... params) {
                try {
                    return AtomParser.parsePlaylistFeed(Api.get(url));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not read your playlists.");
                    return null;
                }
            }

            protected void onPostExecute(List<Playlist> result) {
                if (isFinishing() || gen != generation) return;
                loading = false;
                if (result != null) {
                    loaded = true;
                    items.clear();
                    items.addAll(result);
                    adapter.notifyDataSetChanged();
                    if (items.isEmpty()) {
                        status.setText("No playlists yet.");
                        status.setVisibility(View.VISIBLE);
                        list.setVisibility(View.GONE);
                    } else {
                        status.setVisibility(View.GONE);
                        list.setVisibility(View.VISIBLE);
                    }
                } else {
                    loaded = false;
                    if (error != null && error.status == 401) {
                        Prefs.clearLogin(PlaylistsActivity.this);
                        items.clear();
                        adapter.notifyDataSetChanged();
                        showSignIn("Your sign-in expired. Sign in again.");
                    } else {
                        status.setText(error != null ? error.getMessage() : "Could not load playlists.");
                        status.setVisibility(View.VISIBLE);
                        list.setVisibility(View.GONE);
                    }
                }
            }
        }.execute();
    }

    private class PlaylistAdapter extends BaseAdapter {
        private final LayoutInflater inflater = LayoutInflater.from(PlaylistsActivity.this);

        public int getCount() {
            return items.size();
        }

        public Object getItem(int position) {
            return items.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) row = inflater.inflate(R.layout.row_playlist, parent, false);
            Playlist p = items.get(position);
            ((TextView) row.findViewById(R.id.title)).setText(p.title.length() > 0 ? p.title : "Untitled playlist");
            StringBuilder sb = new StringBuilder();
            sb.append(p.count).append(p.count == 1 ? " video" : " videos");
            if (p.summary.length() > 0) {
                sb.append("  |  ").append(p.summary.replace('\n', ' ').replace('\r', ' '));
            }
            ((TextView) row.findViewById(R.id.meta)).setText(sb.toString());
            return row;
        }
    }
}
