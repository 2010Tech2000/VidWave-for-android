package me.vidwave.app;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import me.vidwave.app.Channel;

public class SettingsActivity extends DrawerActivity {
    private static final String RELEASE_DATE = "24 December 2026";

    private TextView accountView;
    private TextView versionView;
    private Button authButton;
    private Button subButton;
    private boolean creatorSubscribed;
    private boolean subBusy;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        ThumbLoader.init(this);
        setDrawerContentView(R.layout.settings);

        TextView tab = Tabs.add(this, (LinearLayout) findViewById(R.id.settingsTabs), "Settings", true);
        tab.setSelected(true);

        accountView = (TextView) findViewById(R.id.settingsAccount);
        authButton = (Button) findViewById(R.id.settingsAuthButton);
        versionView = (TextView) findViewById(R.id.settingsVersion);
        String version = "0.7.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        if (versionView != null) {
            versionView.setText("VidWave for Android v" + version + " - " + RELEASE_DATE);
        }
        View tag = findViewById(R.id.settingsTag);
        if (tag != null) {
            tag.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i = new Intent(SettingsActivity.this, ChannelActivity.class);
                    i.putExtra(ChannelActivity.EXTRA_NAME, Subscriptions.CREATOR);
                    startActivity(i);
                }
            });
        }
        subButton = (Button) findViewById(R.id.settingsSubButton);
        subButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onSubClick();
            }
        });
        authButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (Prefs.signedIn(SettingsActivity.this)) confirmSignOut();
                else startActivity(new Intent(SettingsActivity.this, LoginActivity.class));
            }
        });

        findViewById(R.id.clearCacheButton).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ThumbLoader.clearCache(SettingsActivity.this);
                Toast.makeText(SettingsActivity.this, "Image cache cleared.", Toast.LENGTH_SHORT).show();
            }
        });

        CheckBox signature = (CheckBox) findViewById(R.id.settingsSignature);
        signature.setChecked(Prefs.signatureEnabled(this));
        signature.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                Prefs.setSignatureEnabled(SettingsActivity.this, isChecked);
            }
        });

        updateAccount();
    }

    protected void onResume() {
        super.onResume();
        updateAccount();
    }

    private void updateAccount() {
        if (Prefs.signedIn(this)) {
            String user = Prefs.username(this);
            accountView.setText("Signed in as " + (user != null ? user : "your account") + ".");
            authButton.setText("Sign out");
            authButton.setBackgroundResource(R.drawable.btn);
            loadSubscriptionStatus();
        } else {
            accountView.setText("You are not signed in. Sign in with your user name and an app password to use uploads, playlists, subscriptions and favorites.");
            authButton.setText("Sign in");
            authButton.setBackgroundResource(R.drawable.btn_primary);
            creatorSubscribed = false;
            updateSubButton();
        }
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setTitle("Sign out")
                .setMessage("Sign out of VidWave on this device?")
                .setPositiveButton("Sign out", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        Prefs.clearLogin(SettingsActivity.this);
                        updateAccount();
                        Toast.makeText(SettingsActivity.this, "Signed out.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loadSubscriptionStatus() {
        if (subBusy) return;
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
                    error = new ApiException(-1, "Could not read subscriptions.");
                    return null;
                }
            }
            protected void onPostExecute(List<Channel> list) {
                if (isFinishing()) return;
                creatorSubscribed = false;
                if (list != null) {
                    for (int i = 0; i < list.size(); i++) {
                        if (Subscriptions.CREATOR.equalsIgnoreCase(list.get(i).name)) {
                            creatorSubscribed = true;
                        }
                    }
                }
                updateSubButton();
            }
        }.execute();
    }

    private void updateSubButton() {
        if (subButton == null || subBusy) return;
        if (!Prefs.signedIn(this)) {
            subButton.setVisibility(View.GONE);
            return;
        }
        subButton.setVisibility(View.VISIBLE);
        if (creatorSubscribed) {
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
            startActivity(new Intent(this, LoginActivity.class));
            return;
        }
        if (subBusy) return;
        final boolean subscribe = !creatorSubscribed;
        subBusy = true;
        subButton.setEnabled(false);
        subButton.setText("...");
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
                subBusy = false;
                subButton.setEnabled(true);
                if (isFinishing()) return;
                if (result != null) {
                    creatorSubscribed = subscribe;
                    Toast.makeText(SettingsActivity.this, subscribe
                            ? "Subscribed to " + Subscriptions.CREATOR + "."
                            : "Unsubscribed from " + Subscriptions.CREATOR + ".", Toast.LENGTH_SHORT).show();
                    updateSubButton();
                } else if (error != null) {
                    if (error.status == 401) {
                        Prefs.clearLogin(SettingsActivity.this);
                        updateAccount();
                        Toast.makeText(SettingsActivity.this, "Your sign-in expired. Sign in again.", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(SettingsActivity.this, error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                    updateSubButton();
                }
            }
        }.execute();
    }
}
