package me.vidwave.app;

import android.app.Activity;
import android.content.Intent;
import android.os.AsyncTask;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Fills the side panel: account row, browse rows, What to watch, Subscriptions,
 * the list of channels the user follows and a Subscribe button for 2010Tech.
 */
public class Drawer {
    private final Activity activity;
    private final DrawerHost host;
    private final ImageView avatar;
    private final TextView accountName;
    private final TextView accountSub;
    private final LinearLayout channelsBox;
    private final TextView channelsStatus;
    private final TextView tagView;
    private final Button footerButton;

    private static final long CHANNEL_CACHE_MS = 5L * 60L * 1000L;

    private int channelsGen;
    private boolean loadingChannels;
    private boolean creatorSubscribed;
    private boolean footerBusy;
    private String channelsForUser;
    private long channelsLoadedAt;

    public Drawer(final Activity activity, View root, final DrawerHost host) {
        this.activity = activity;
        this.host = host;
        avatar = (ImageView) root.findViewById(R.id.drawerAvatar);
        accountName = (TextView) root.findViewById(R.id.drawerAccountName);
        accountSub = (TextView) root.findViewById(R.id.drawerAccountSub);
        channelsBox = (LinearLayout) root.findViewById(R.id.drawerChannels);
        channelsStatus = (TextView) root.findViewById(R.id.drawerChannelsStatus);
        tagView = (TextView) root.findViewById(R.id.drawerTag);
        footerButton = (Button) root.findViewById(R.id.drawerSubButton);

        if (tagView != null) {
            tagView.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    host.closeDrawer();
                    Intent i = new Intent(activity, ChannelActivity.class);
                    i.putExtra(ChannelActivity.EXTRA_NAME, Subscriptions.CREATOR);
                    activity.startActivity(i);
                }
            });
        }

        root.findViewById(R.id.drawerAccount).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                Prefs.init(activity);
                String user = Prefs.username(activity);
                if (Prefs.signedIn(activity) && user != null && user.length() > 0) {
                    Intent i = new Intent(activity, ChannelActivity.class);
                    i.putExtra(ChannelActivity.EXTRA_NAME, user);
                    activity.startActivity(i);
                } else {
                    activity.startActivity(new Intent(activity, LoginActivity.class));
                }
            }
        });

        LinearLayout items = (LinearLayout) root.findViewById(R.id.drawerItems);
        addRow(items, R.drawable.ic_upload_video, "Upload video", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                if (!(activity instanceof UploadActivity)) {
                    activity.startActivity(new Intent(activity, UploadActivity.class));
                }
            }
        });
        addRow(items, R.drawable.ic_upload, "My uploads", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                FeedActivity.start(activity, "My uploads", "/feeds/api/users/default/uploads");
            }
        });
        addRow(items, R.drawable.ic_playlist, "Playlists", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                if (!(activity instanceof PlaylistsActivity)) {
                    activity.startActivity(new Intent(activity, PlaylistsActivity.class));
                }
            }
        });
        addRow(items, R.drawable.ic_history, "History", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                FeedActivity.startHistory(activity);
            }
        });
        addRow(items, R.drawable.ic_star, "Favorites", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                if (!(activity instanceof FavoritesActivity)) {
                    activity.startActivity(new Intent(activity, FavoritesActivity.class));
                }
            }
        });
        addRow(items, R.drawable.ic_settings, "Settings", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                if (!(activity instanceof SettingsActivity)) {
                    activity.startActivity(new Intent(activity, SettingsActivity.class));
                }
            }
        });
        addRow(items, R.drawable.ic_add_channel, "Add channels", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                if (!(activity instanceof AddChannelsActivity)) {
                    activity.startActivity(new Intent(activity, AddChannelsActivity.class));
                }
            }
        });

        LinearLayout sections = (LinearLayout) root.findViewById(R.id.drawerSections);
        addRow(sections, R.drawable.ic_watch, "What to watch", new View.OnClickListener() {
            public void onClick(View v) {
                openWhatToWatch();
            }
        });
        addRow(sections, R.drawable.ic_subs, "Subscriptions", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                FeedActivity.start(activity, "Subscriptions", "/feeds/api/users/default/newsubscriptionvideos");
            }
        });
        addRow(sections, R.drawable.ic_history, "Activity", new View.OnClickListener() {
            public void onClick(View v) {
                host.closeDrawer();
                FeedActivity.startEvents(activity, "Activity", "/feeds/api/users/default/events", true);
            }
        });

        footerButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onFooterClick();
            }
        });
    }

    private View addRow(LinearLayout parent, int iconRes, String label, View.OnClickListener listener) {
        View row = LayoutInflater.from(activity).inflate(R.layout.drawer_row, parent, false);
        ((ImageView) row.findViewById(R.id.drawerRowIcon)).setImageResource(iconRes);
        ((TextView) row.findViewById(R.id.drawerRowText)).setText(label);
        row.setOnClickListener(listener);
        parent.addView(row);
        return row;
    }

    private void openWhatToWatch() {
        host.closeDrawer();
        String feed = HomeActivity.FEED_IDS[0];
        if (activity instanceof HomeActivity) {
            ((HomeActivity) activity).showFeed(feed);
        } else {
            Intent i = new Intent(activity, HomeActivity.class);
            i.putExtra(HomeActivity.EXTRA_FEED, feed);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(i);
        }
    }

    /** Updates the account row and, when signed out, clears the channel list. */
    public void refreshAccount() {
        Prefs.init(activity);
        boolean signed = Prefs.signedIn(activity);
        String user = Prefs.username(activity);
        if (signed && user != null && user.length() > 0) {
            accountName.setText(user);
            accountSub.setText("View account");
            ThumbLoader.load(avatar, Api.BASE + "/avatar/" + Api.seg(user) + ".jpg",
                    96, 96, R.drawable.avatar_default);
        } else {
            accountName.setText("Sign in");
            accountSub.setText("Tap to sign in");
            avatar.setTag(null);
            avatar.setImageResource(R.drawable.avatar_default);
            channelsGen++;
            loadingChannels = false;
            channelsForUser = null;
            channelsLoadedAt = 0;
            creatorSubscribed = false;
            channelsBox.removeAllViews();
            channelsStatus.setText("Sign in to see your subscriptions.");
            channelsStatus.setVisibility(View.VISIBLE);
        }
        updateFooter();
    }

    /** Reloads the subscribed channels; called when the panel opens. */
    public void refreshChannels() {
        refreshChannels(false);
    }

    private void refreshChannels(boolean force) {
        Prefs.init(activity);
        if (!Prefs.signedIn(activity)) {
            refreshAccount();
            return;
        }
        final String user = Prefs.username(activity);
        if (!force && !loadingChannels && channelsForUser != null
                && channelsForUser.equals(user)
                && System.currentTimeMillis() - channelsLoadedAt < CHANNEL_CACHE_MS) {
            return;
        }
        if (loadingChannels) return;
        loadingChannels = true;
        final int gen = ++channelsGen;
        channelsStatus.setText("Loading subscriptions...");
        channelsStatus.setVisibility(View.VISIBLE);
        final String path = Api.url("/feeds/api/users/default/subscriptions",
                "start-index", "1", "max-results", "50", "v", "2");
        new AsyncTask<Void, Void, List<Channel>>() {
            private ApiException error;

            protected List<Channel> doInBackground(Void... params) {
                try {
                    return AtomParser.parseChannelFeed(Api.get(path));
                } catch (ApiException e) {
                    error = e;
                    return null;
                } catch (Exception e) {
                    error = new ApiException(-1, "Could not read your subscriptions.");
                    return null;
                }
            }

            protected void onPostExecute(List<Channel> list) {
                loadingChannels = false;
                if (activity.isFinishing() || gen != channelsGen) return;
                channelsBox.removeAllViews();
                if (list == null) {
                    if (error != null && error.status == 401) {
                        Prefs.clearLogin(activity);
                        refreshAccount();
                        return;
                    }
                    channelsStatus.setText(error != null ? error.getMessage() : "Could not load subscriptions.");
                    channelsStatus.setVisibility(View.VISIBLE);
                    updateFooter();
                    return;
                }
                channelsForUser = user;
                channelsLoadedAt = System.currentTimeMillis();
                creatorSubscribed = false;
                for (int i = 0; i < list.size(); i++) {
                    if (Subscriptions.CREATOR.equalsIgnoreCase(list.get(i).name)) {
                        creatorSubscribed = true;
                    }
                }
                if (list.isEmpty()) {
                    channelsStatus.setText("No subscriptions yet. Use Add channels to follow one.");
                    channelsStatus.setVisibility(View.VISIBLE);
                    updateFooter();
                    return;
                }
                channelsStatus.setVisibility(View.GONE);
                LayoutInflater inflater = LayoutInflater.from(activity);
                for (int i = 0; i < list.size(); i++) {
                    final Channel ch = list.get(i);
                    if (ch.name.length() == 0) continue;
                    View row = inflater.inflate(R.layout.drawer_channel_row, channelsBox, false);
                    ImageView icon = (ImageView) row.findViewById(R.id.drawerRowIcon);
                    ThumbLoader.load(icon, ch.avatarUrl, 64, 64, R.drawable.avatar_default);
                    TextView tv = (TextView) row.findViewById(R.id.drawerRowText);
                    tv.setText(ch.name.length() > 0 ? ch.name : ch.title);
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            host.closeDrawer();
                            Intent i = new Intent(activity, ChannelActivity.class);
                            i.putExtra(ChannelActivity.EXTRA_NAME, ch.name);
                            activity.startActivity(i);
                        }
                    });
                    channelsBox.addView(row);
                }
                updateFooter();
            }
        }.execute();
    }

    private void updateFooter() {
        if (footerButton == null || footerBusy) return;
        if (!Prefs.signedIn(activity)) {
            footerButton.setVisibility(View.GONE);
            return;
        }
        footerButton.setVisibility(View.VISIBLE);
        if (creatorSubscribed) {
            footerButton.setText("Subscribed");
            footerButton.setTextColor(0xFFFFFFFF);
            footerButton.setBackgroundResource(R.drawable.btn);
        } else {
            footerButton.setText("Subscribe");
            footerButton.setTextColor(0xFF994700);
            footerButton.setBackgroundResource(R.drawable.btn_yellow);
        }
    }

    private void onFooterClick() {
        Prefs.init(activity);
        if (!Prefs.signedIn(activity)) {
            host.closeDrawer();
            activity.startActivity(new Intent(activity, LoginActivity.class));
            return;
        }
        if (footerBusy) return;
        final boolean subscribe = !creatorSubscribed;
        footerBusy = true;
        footerButton.setEnabled(false);
        footerButton.setText("...");
        new AsyncTask<Void, Void, String>() {
            private ApiException error;

            protected String doInBackground(Void... params) {
                try {
                    if (subscribe) Subscriptions.subscribe(Subscriptions.CREATOR);
                    else Subscriptions.unsubscribe(Subscriptions.CREATOR);
                    return "ok";
                } catch (ApiException e) {
                    error = e;
                    return null;
                }
            }

            protected void onPostExecute(String result) {
                footerBusy = false;
                footerButton.setEnabled(true);
                if (activity.isFinishing()) return;
                if (result != null) {
                    creatorSubscribed = subscribe;
                    Toast.makeText(activity, subscribe
                            ? "Subscribed to " + Subscriptions.CREATOR + "."
                            : "Unsubscribed from " + Subscriptions.CREATOR + ".", Toast.LENGTH_SHORT).show();
                    updateFooter();
                    refreshChannels(true);
                } else if (error != null) {
                    if (error.status == 401) {
                        Prefs.clearLogin(activity);
                        refreshAccount();
                        Toast.makeText(activity, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(activity, error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                    updateFooter();
                }
            }
        }.execute();
    }
}
