package me.vidwave.app;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class UploadActivity extends DrawerActivity {
    private static final int REQ_PICK = 1;
    private static final long MAX_SIZE = Uploader.MAX_SIZE;

    private static final String[] CATEGORY_LABELS = {
            "Arts & Animation", "Autos & Vehicles", "Education & Instructional",
            "Entertainment", "Events & Weddings", "Family", "For Sale & Auctions",
            "Hobbies & Interests", "Humor", "Music", "News & Politics",
            "Odd & Outragous", "People", "Personals & Dating", "Pets & Animals",
            "Science & Technology", "Short Movies", "Sports", "Travel & Places",
            "Video Games", "Videoblogging"
    };
    private static final String[] CATEGORY_TERMS = {
            "ArtsAnimation", "AutosVehicles", "EducationInstructional",
            "Entertainment", "EventsWeddings", "Family", "ForSaleAuctions",
            "HobbiesInterests", "Humor", "Music", "NewsPolitics",
            "OddOutragous", "People", "PersonalsDating", "PetsAnimals",
            "ScienceTechnology", "ShortMovies", "Sports", "TravelPlaces",
            "VideoGames", "Videoblogging"
    };
    private static final String[] PRIVACY_LABELS = {"Public", "Unlisted", "Private"};
    private static final String[] PRIVACY_HINTS = {
            "Anyone can watch it.",
            "Only people with the link can watch it.",
            "Only you can watch it."
    };

    private TextView accountText;
    private TextView fileNameText;
    private TextView fileMetaText;
    private TextView fileErrorText;
    private TextView statusText;
    private TextView privacyHint;
    private EditText titleInput;
    private EditText descriptionInput;
    private EditText tagsInput;
    private Spinner categorySpinner;
    private Spinner privacySpinner;
    private Button pickButton;
    private Button uploadButton;
    private Button cancelButton;
    private ProgressBar progressBar;

    private String selectedPath;
    private long selectedSize;
    private String selectedName = "";
    private String selectedMime = "video/mp4";
    private boolean selectedTemp;
    private String autoTitle = "";
    private boolean resolving;
    private boolean uploading;
    private UploadTask uploadTask;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        Prefs.init(this);
        setDrawerContentView(R.layout.upload);

        View uploadRoot = findViewById(R.id.uploadRoot);
        if (uploadRoot != null) {
            uploadRoot.setFocusableInTouchMode(true);
            uploadRoot.requestFocus();
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(drawerHost.getWindowToken(), 0);
        }

        TextView tab = Tabs.add(this, (LinearLayout) findViewById(R.id.uploadTabs), "Upload", true);
        tab.setSelected(true);

        accountText = (TextView) findViewById(R.id.uploadAccount);
        fileNameText = (TextView) findViewById(R.id.uploadFileName);
        fileMetaText = (TextView) findViewById(R.id.uploadFileMeta);
        fileErrorText = (TextView) findViewById(R.id.uploadFileError);
        statusText = (TextView) findViewById(R.id.uploadStatus);
        privacyHint = (TextView) findViewById(R.id.uploadPrivacyHint);
        titleInput = (EditText) findViewById(R.id.uploadTitle);
        descriptionInput = (EditText) findViewById(R.id.uploadDescription);
        tagsInput = (EditText) findViewById(R.id.uploadTags);
        categorySpinner = (Spinner) findViewById(R.id.uploadCategory);
        privacySpinner = (Spinner) findViewById(R.id.uploadPrivacy);
        pickButton = (Button) findViewById(R.id.pickVideoButton);
        uploadButton = (Button) findViewById(R.id.uploadButton);
        cancelButton = (Button) findViewById(R.id.cancelUploadButton);
        progressBar = (ProgressBar) findViewById(R.id.uploadProgress);

        ArrayAdapter<String> catAdapter = new ArrayAdapter<String>(
                this, R.layout.spinner_item, CATEGORY_LABELS);
        catAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item);
        categorySpinner.setAdapter(catAdapter);
        categorySpinner.setSelection(3);

        ArrayAdapter<String> privAdapter = new ArrayAdapter<String>(
                this, R.layout.spinner_item, PRIVACY_LABELS);
        privAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item);
        privacySpinner.setAdapter(privAdapter);
        privacySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < PRIVACY_HINTS.length) {
                    privacyHint.setText(PRIVACY_HINTS[position]);
                }
            }

            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        pickButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickVideo();
            }
        });
        uploadButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                doUpload();
            }
        });
        cancelButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                confirmCancelUpload();
            }
        });
    }

    protected void onResume() {
        super.onResume();
        Prefs.init(this);
        updateAccount();
        if (Prefs.signedIn(this)) hideLoginGate();
        else showLoginGate("You must log in to upload videos.");
    }

    private void updateAccount() {
        if (Prefs.signedIn(this)) {
            String user = Prefs.username(this);
            accountText.setText("Signed in as " + (user != null ? user : "your account") + ".");
            accountText.setVisibility(View.VISIBLE);
        } else {
            // The log-in notice already says it.
            accountText.setVisibility(View.GONE);
        }
    }

    private void pickVideo() {
        if (uploading || resolving) return;
        fileErrorText.setVisibility(View.GONE);
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("video/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "Choose a video"), REQ_PICK);
        } catch (ActivityNotFoundException e) {
            showFileError("No file picker was found on this device.");
        } catch (Exception e) {
            showFileError("Could not open the file picker.");
        }
    }

    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) startResolve(uri);
        }
    }

    private void startResolve(Uri uri) {
        resolving = true;
        pickButton.setEnabled(false);
        pickButton.setText("Reading...");
        fileErrorText.setVisibility(View.GONE);
        clearFileSelection(true);
        fileNameText.setText("Reading video...");
        fileMetaText.setText("");
        new ResolveTask().execute(uri);
    }

    private class ResolveTask extends AsyncTask<Uri, Void, Selected> {
        protected Selected doInBackground(Uri... params) {
            return resolveVideo(params[0]);
        }

        protected void onPostExecute(Selected s) {
            resolving = false;
            if (isFinishing()) {
                if (s != null && s.temp && s.path != null) new File(s.path).delete();
                return;
            }
            pickButton.setEnabled(true);
            pickButton.setText("Choose");
            if (s == null) {
                clearFileSelection(true);
                showFileError("Could not read the selected video.");
                return;
            }
            if (s.error != null) {
                clearFileSelection(true);
                showFileError(s.error);
                return;
            }
            selectedPath = s.path;
            selectedSize = s.size;
            selectedName = s.name;
            selectedMime = s.mime;
            selectedTemp = s.temp;
            fileNameText.setText(s.name);
            fileMetaText.setText(formatSize(s.size) + " - " + (s.mime.indexOf("quicktime") >= 0 ? "MOV" : "MP4"));
            String base = s.name;
            int dot = base.lastIndexOf('.');
            if (dot > 0) base = base.substring(0, dot);
            base = base.trim();
            if (base.length() == 0) base = "Untitled video";
            if (base.length() > 100) base = base.substring(0, 100);
            String currentTitle = titleInput.getText().toString().trim();
            if (currentTitle.length() == 0 || currentTitle.equals(autoTitle)) {
                titleInput.setText(base);
            }
            autoTitle = base;
        }
    }

    private static class Selected {
        String path;
        String name = "";
        long size;
        String mime = "video/mp4";
        boolean temp;
        String error;
    }

    private Selected resolveVideo(Uri uri) {
        Selected s = new Selected();
        String name = null;
        String path = null;
        String mime = null;
        long querySize = -1;
        Cursor cur = null;
        try {
            cur = getContentResolver().query(uri, null, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                int idx = cur.getColumnIndex("_display_name");
                if (idx >= 0 && !cur.isNull(idx)) name = cur.getString(idx);
                idx = cur.getColumnIndex("_size");
                if (idx >= 0 && !cur.isNull(idx)) querySize = cur.getLong(idx);
                idx = cur.getColumnIndex("_data");
                if (idx >= 0 && !cur.isNull(idx)) path = cur.getString(idx);
                idx = cur.getColumnIndex("mime_type");
                if (idx >= 0 && !cur.isNull(idx)) mime = cur.getString(idx);
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) {
                try {
                    cur.close();
                } catch (Exception ignored) {
                }
            }
        }
        if (name == null || name.length() == 0) {
            String last = uri.getLastPathSegment();
            if (last != null && last.length() > 0) {
                int slash = last.lastIndexOf('/');
                if (slash >= 0) last = last.substring(slash + 1);
                name = Uri.decode(last);
            }
            if (name == null || name.length() == 0) name = "video.mp4";
        }
        if (mime == null || mime.length() == 0) {
            try {
                mime = getContentResolver().getType(uri);
            } catch (Exception ignored) {
            }
        }

        if (path != null && path.length() > 0) {
            File f = new File(path);
            if (f.isFile() && f.canRead() && f.length() > 0) {
                s.path = path;
                s.size = f.length();
                s.temp = false;
            }
        }

        if (s.path == null) {
            // The picker gave a content address without a file path. Copy it to
            // the app cache so the uploader can seek to any byte for resume.
            File tmp = new File(getCacheDir(), "upload_source.tmp");
            try {
                tmp.delete();
            } catch (Exception ignored) {
            }
            InputStream is = null;
            FileOutputStream fos = null;
            long total = 0;
            try {
                is = getContentResolver().openInputStream(uri);
                if (is == null) throw new Exception("empty stream");
                fos = new FileOutputStream(tmp);
                byte[] buf = new byte[32768];
                int n;
                while ((n = is.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_SIZE) {
                        s.error = "The video is too large. The limit is 200 MB.";
                        break;
                    }
                    fos.write(buf, 0, n);
                }
                if (s.error == null) {
                    s.path = tmp.getAbsolutePath();
                    s.size = total;
                    s.temp = true;
                }
            } catch (Exception e) {
                if (s.error == null) s.error = "Could not read the selected video.";
            } finally {
                if (is != null) {
                    try {
                        is.close();
                    } catch (Exception ignored) {
                    }
                }
                if (fos != null) {
                    try {
                        fos.close();
                    } catch (Exception ignored) {
                    }
                }
            }
            if (s.error != null) {
                tmp.delete();
                return s;
            }
        }

        s.name = name;
        String lowerName = name.toLowerCase();
        String lowerMime = mime == null ? "" : mime.toLowerCase();
        String outMime;
        if (lowerName.endsWith(".mp4")) outMime = "video/mp4";
        else if (lowerName.endsWith(".mov")) outMime = "video/quicktime";
        else if (lowerMime.indexOf("mp4") >= 0) outMime = "video/mp4";
        else if (lowerMime.indexOf("quicktime") >= 0 || lowerMime.endsWith("/mov")) outMime = "video/quicktime";
        else {
            s.error = "Choose an MP4 or MOV video.";
            if (s.temp && s.path != null) new File(s.path).delete();
            return s;
        }
        if (s.size <= 0) {
            s.error = "The selected file is empty.";
            if (s.temp && s.path != null) new File(s.path).delete();
            return s;
        }
        if (s.size > MAX_SIZE) {
            s.error = "The video is too large. The limit is 200 MB.";
            if (s.temp && s.path != null) new File(s.path).delete();
            return s;
        }
        s.mime = outMime;
        return s;
    }

    private void doUpload() {
        if (uploading || resolving) return;
        Prefs.init(this);
        if (!Prefs.signedIn(this)) {
            Toast.makeText(this, "Sign in to upload a video.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, LoginActivity.class));
            return;
        }
        if (selectedPath == null || selectedPath.length() == 0) {
            showFileError("Choose a video file first.");
            return;
        }
        File f = new File(selectedPath);
        if (!f.isFile() || f.length() <= 0) {
            showFileError("The selected file is no longer available. Choose it again.");
            clearFileSelection(false);
            return;
        }
        selectedSize = f.length();
        if (selectedSize > MAX_SIZE) {
            showFileError("The video is too large. The limit is 200 MB.");
            return;
        }
        String title = titleInput.getText().toString().trim();
        if (title.length() == 0) {
            titleInput.requestFocus();
            Toast.makeText(this, "Enter a title for the video.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (title.length() > 100) title = title.substring(0, 100);
        String desc = descriptionInput.getText().toString().trim();
        if (desc.length() > 500) desc = desc.substring(0, 500);
        String tags = tagsInput.getText().toString().trim();
        if (tags.length() > 128) tags = tags.substring(0, 128);

        int catPos = categorySpinner.getSelectedItemPosition();
        if (catPos < 0 || catPos >= CATEGORY_TERMS.length) catPos = 3;
        int privPos = privacySpinner.getSelectedItemPosition();
        if (privPos < 0 || privPos > 2) privPos = 0;

        Uploader.Input in = new Uploader.Input();
        in.filePath = selectedPath;
        in.fileName = selectedName;
        in.size = selectedSize;
        in.mime = selectedMime;
        in.title = title;
        in.description = desc;
        in.keywords = tags;
        in.category = CATEGORY_TERMS[catPos];
        in.isPrivate = privPos == 2;
        in.unlisted = privPos == 1;

        startUpload(in);
    }

    private void startUpload(Uploader.Input in) {
        uploading = true;
        fileErrorText.setVisibility(View.GONE);
        statusText.setTextColor(getResources().getColor(R.color.light));
        statusText.setText("Starting upload...");
        statusText.setVisibility(View.VISIBLE);
        progressBar.setProgress(0);
        progressBar.setVisibility(View.VISIBLE);
        cancelButton.setEnabled(true);
        cancelButton.setVisibility(View.VISIBLE);
        uploadButton.setEnabled(false);
        uploadButton.setText("Uploading...");
        setFormEnabled(false);

        uploadTask = new UploadTask(in);
        uploadTask.execute();
    }

    private class UploadUpdate {
        final String status;
        final long sent;
        final long total;

        UploadUpdate(String status, long sent, long total) {
            this.status = status;
            this.sent = sent;
            this.total = total;
        }
    }

    private class UploadTask extends AsyncTask<Void, UploadUpdate, Uploader.Result>
            implements Uploader.Listener {
        private final Uploader uploader;

        UploadTask(Uploader.Input in) {
            uploader = new Uploader(UploadActivity.this, in, this);
        }

        void cancelUpload() {
            uploader.cancel();
        }

        public void onStatus(String text) {
            publishProgress(new UploadUpdate(text, -1, 0));
        }

        public void onProgress(long sent, long total) {
            publishProgress(new UploadUpdate(null, sent, total));
        }

        protected Uploader.Result doInBackground(Void... params) {
            return uploader.upload();
        }

        protected void onProgressUpdate(UploadUpdate... values) {
            if (isFinishing() || values == null || values.length == 0) return;
            UploadUpdate u = values[0];
            if (u.status != null) {
                statusText.setText(u.status);
            }
            if (u.sent >= 0) {
                long total = u.total;
                int pct = total > 0 ? (int) (u.sent * 100L / total) : 0;
                if (pct < 0) pct = 0;
                if (pct > 100) pct = 100;
                progressBar.setProgress(pct);
                statusText.setText("Uploading... " + pct + "% ("
                        + formatSize(u.sent) + " of " + formatSize(total) + ")");
            }
        }

        protected void onPostExecute(Uploader.Result result) {
            if (isFinishing()) return;
            finishUpload(result);
        }
    }

    private void finishUpload(Uploader.Result r) {
        uploading = false;
        uploadTask = null;
        cancelButton.setVisibility(View.GONE);
        cancelButton.setEnabled(true);
        setFormEnabled(true);
        uploadButton.setEnabled(true);
        uploadButton.setText("Upload");
        if (r == null) {
            statusText.setTextColor(getResources().getColor(R.color.danger));
            statusText.setText("Upload failed. Try again.");
            return;
        }
        if (r.cancelled) {
            statusText.setTextColor(getResources().getColor(R.color.light));
            statusText.setText("Upload cancelled.");
            progressBar.setVisibility(View.GONE);
            Toast.makeText(this, "Upload cancelled.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (r.ok) {
            progressBar.setProgress(100);
            progressBar.setVisibility(View.GONE);
            statusText.setTextColor(getResources().getColor(R.color.light));
            statusText.setText("Video uploaded. It can be watched after VidWave converts it.");
            clearFileSelection(true);
            titleInput.setText("");
            descriptionInput.setText("");
            tagsInput.setText("");
            autoTitle = "";
            String msg = "Your video was uploaded to VidWave.";
            if (r.videoId != null && r.videoId.length() > 0) {
                msg += "\n\nVideo ID: " + r.videoId;
            }
            msg += "\n\nIt can be watched after conversion.";
            new AlertDialog.Builder(this)
                    .setTitle("Upload complete")
                    .setMessage(msg)
                    .setPositiveButton("My uploads", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int which) {
                            FeedActivity.start(UploadActivity.this, "My uploads",
                                    "/feeds/api/users/default/uploads");
                            finish();
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
            return;
        }
        if (r.status == 401) {
            Prefs.clearLogin(this);
            updateAccount();
            r.error = "Your sign-in expired. Sign in again.";
        }
        statusText.setTextColor(getResources().getColor(R.color.danger));
        statusText.setText(r.error != null && r.error.length() > 0 ? r.error : "Upload failed. Try again.");
        if (selectedPath != null) uploadButton.setText("Retry upload");
        Toast.makeText(this, statusText.getText().toString(), Toast.LENGTH_LONG).show();
    }

    private void setFormEnabled(boolean enabled) {
        pickButton.setEnabled(enabled && !resolving);
        titleInput.setEnabled(enabled);
        descriptionInput.setEnabled(enabled);
        tagsInput.setEnabled(enabled);
        categorySpinner.setEnabled(enabled);
        privacySpinner.setEnabled(enabled);
    }

    private void confirmCancelUpload() {
        if (!uploading || uploadTask == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Cancel upload")
                .setMessage("Stop uploading this video? It will not finish.")
                .setPositiveButton("Stop upload", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        if (uploadTask != null) uploadTask.cancelUpload();
                        cancelButton.setEnabled(false);
                        statusText.setText("Cancelling...");
                    }
                })
                .setNegativeButton("Keep uploading", null)
                .show();
    }

    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && uploading) {
            if (isDrawerOpen()) return super.onKeyDown(keyCode, event);
            confirmCancelUpload();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void clearFileSelection(boolean deleteTemp) {
        if (deleteTemp && selectedTemp && selectedPath != null) {
            try {
                new File(selectedPath).delete();
            } catch (Exception ignored) {
            }
        }
        selectedPath = null;
        selectedSize = 0;
        selectedName = "";
        selectedMime = "video/mp4";
        selectedTemp = false;
        fileNameText.setText("No video chosen");
        fileMetaText.setText("MP4 or MOV, up to 200 MB and 30 minutes.");
        if (uploadButton != null && !uploading) uploadButton.setText("Upload");
    }

    private void showFileError(String msg) {
        fileErrorText.setText(msg);
        fileErrorText.setVisibility(View.VISIBLE);
    }

    private static String formatSize(long bytes) {
        if (bytes >= 1048576L) {
            long tenths = (bytes * 10L) / 1048576L;
            return (tenths / 10L) + "." + (tenths % 10L) + " MB";
        }
        if (bytes >= 1024L) return (bytes / 1024L) + " KB";
        return bytes + " B";
    }

    protected void onDestroy() {
        super.onDestroy();
        if (uploading && uploadTask != null) {
            uploadTask.cancelUpload();
        }
        if (!uploading && selectedTemp && selectedPath != null) {
            try {
                new File(selectedPath).delete();
            } catch (Exception ignored) {
            }
        }
    }
}
