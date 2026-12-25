package me.vidwave.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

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
        Header.addText(this, "New", new View.OnClickListener() {
            public void onClick(View v) {
                if (!Prefs.signedIn(PlaylistsActivity.this)) {
                    startActivity(new Intent(PlaylistsActivity.this, LoginActivity.class));
                } else {
                    promptNewPlaylist();
                }
            }
        });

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
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < items.size()) confirmDelete(items.get(position));
                return true;
            }
        });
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
        final String xml = "<entry xmlns=\"" + XmlNode.ATOM + "\"><title>" + Util.esc(name)
                + "</title><summary></summary></entry>";
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    return Api.post("/feeds/api/users/default/playlists", xml);
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String result) {
                if (isFinishing()) return;
                if (result != null) {
                    Toast.makeText(PlaylistsActivity.this, "Playlist created.", Toast.LENGTH_SHORT).show();
                    loaded = false;
                    generation++;
                    load();
                } else {
                    showError(error, "Could not create the playlist.");
                }
            }
        }.execute();
    }

    private void confirmDelete(final Playlist p) {
        new AlertDialog.Builder(this)
                .setTitle("Delete playlist")
                .setMessage("Delete \"" + p.title + "\"? The videos stay on VidWave.")
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        deletePlaylist(p);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deletePlaylist(final Playlist p) {
        final String path = "/feeds/api/users/default/playlists/" + Api.seg(p.id);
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
                    items.remove(p);
                    adapter.notifyDataSetChanged();
                    Toast.makeText(PlaylistsActivity.this, "Playlist deleted.", Toast.LENGTH_SHORT).show();
                    if (items.isEmpty()) {
                        status.setText("No playlists yet.");
                        status.setVisibility(View.VISIBLE);
                        list.setVisibility(View.GONE);
                    }
                } else {
                    showError(error, "Could not delete the playlist.");
                }
            }
        }.execute();
    }

    private void showError(ApiException error, String fallback) {
        if (error != null && error.status == 401) {
            Prefs.clearLogin(PlaylistsActivity.this);
            items.clear();
            adapter.notifyDataSetChanged();
            showSignIn("Your sign-in expired. Sign in again.");
            Toast.makeText(PlaylistsActivity.this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(PlaylistsActivity.this, error != null ? error.getMessage() : fallback,
                    Toast.LENGTH_LONG).show();
        }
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
            showLoginGate("You must log in to see your playlists.");
            return;
        }
        hideLoginGate();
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
