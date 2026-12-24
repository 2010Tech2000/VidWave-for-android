package me.vidwave.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class SearchActivity extends DrawerActivity {
    private static final String[] ORDER_IDS = {"relevance", "published", "viewCount", "rating"};
    private static final String[] ORDER_NAMES = {"Relevance", "Newest", "Most viewed", "Top rated"};
    private static final int PAGE_SIZE = 20;

    private final List<Video> videos = new ArrayList<Video>();
    private VideoAdapter adapter;
    private ListView list;
    private TextView footer;
    private EditText queryInput;
    private TextView[] orderTabs;
    private HorizontalScrollView orderTabsScroll;
    private String query = "";
    private String orderBy = ORDER_IDS[0];
    private int totalResults = -1;
    private boolean loading;
    private boolean failed;
    private int generation;
    private LinearLayout suggestionsBox;
    private final Handler handler = new Handler();
    private Runnable suggestionTask;
    private int suggestionGen;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.init(this);
        ThumbLoader.init(this);
        setDrawerContentView(R.layout.search);

        queryInput = (EditText) findViewById(R.id.query);
        suggestionsBox = (LinearLayout) findViewById(R.id.suggestions);
        queryInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence s, int start, int before, int count) {
                onQueryChanged(s != null ? s.toString() : "");
            }

            public void afterTextChanged(Editable s) {
            }
        });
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

        orderTabsScroll = (HorizontalScrollView) findViewById(R.id.orderTabsScroll);
        LinearLayout orderBar = (LinearLayout) findViewById(R.id.orderTabs);
        orderTabs = new TextView[ORDER_IDS.length];
        for (int i = 0; i < ORDER_IDS.length; i++) {
            final int index = i;
            orderTabs[i] = Tabs.add(this, orderBar, ORDER_NAMES[i], false);
            orderTabs[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    selectOrder(index);
                }
            });
        }
        Tabs.select(orderTabs, 0);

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
                    Intent i = new Intent(SearchActivity.this, VideoActivity.class);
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

    private void selectOrder(int index) {
        if (index < 0 || index >= ORDER_IDS.length) return;
        Tabs.select(orderTabs, index);
        final int x = Math.max(0, orderTabs[index].getLeft() - Util.dp(this, 12));
        orderTabsScroll.post(new Runnable() {
            public void run() {
                orderTabsScroll.smoothScrollTo(x, 0);
            }
        });
        if (ORDER_IDS[index].equals(orderBy)) return;
        orderBy = ORDER_IDS[index];
        if (query.length() > 0) loadFirst();
    }

    private void startSearch() {
        String q = queryInput.getText().toString().trim();
        if (q.length() == 0) {
            Toast.makeText(this, "Type something to search for.", Toast.LENGTH_SHORT).show();
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(queryInput.getWindowToken(), 0);
        hideSuggestions();
        query = q;
        loadFirst();
    }

    private void onQueryChanged(String text) {
        final String q = text.trim();
        suggestionGen++;
        if (suggestionTask != null) handler.removeCallbacks(suggestionTask);
        suggestionTask = null;
        if (q.length() < 2) {
            hideSuggestions();
            return;
        }
        final int gen = suggestionGen;
        suggestionTask = new Runnable() {
            public void run() {
                fetchSuggestions(q, gen);
            }
        };
        handler.postDelayed(suggestionTask, 250);
    }

    private void fetchSuggestions(final String q, final int gen) {
        final String url = Api.url("/complete/search", "q", q);
        new AsyncTask<Void, Void, List<String>>() {
            protected List<String> doInBackground(Void... params) {
                try {
                    return AtomParser.parseSuggestions(Api.get(url));
                } catch (Exception e) {
                    return null;
                }
            }

            protected void onPostExecute(List<String> list) {
                if (isFinishing() || gen != suggestionGen) return;
                if (list == null || list.isEmpty() || !queryInput.hasFocus()) {
                    hideSuggestions();
                    return;
                }
                showSuggestions(list);
            }
        }.execute();
    }

    private void showSuggestions(List<String> list) {
        suggestionsBox.removeAllViews();
        int max = Math.min(6, list.size());
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < max; i++) {
            final String text = list.get(i);
            TextView tv = new TextView(this);
            tv.setText(text);
            tv.setTextColor(getResources().getColor(R.color.text));
            tv.setTextSize(14);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setPadding(Util.dp(this, 12), Util.dp(this, 9), Util.dp(this, 12), Util.dp(this, 9));
            tv.setBackgroundResource(R.drawable.row_selector);
            tv.setClickable(true);
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    queryInput.setText(text);
                    queryInput.setSelection(text.length());
                    hideSuggestions();
                    query = text;
                    loadFirst();
                }
            });
            suggestionsBox.addView(tv);
        }
        suggestionsBox.setVisibility(View.VISIBLE);
    }

    private void hideSuggestions() {
        suggestionGen++;
        if (suggestionTask != null) handler.removeCallbacks(suggestionTask);
        suggestionTask = null;
        suggestionsBox.setVisibility(View.GONE);
        suggestionsBox.removeAllViews();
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
        footer.setText("Searching...");
        footer.setVisibility(View.VISIBLE);
        final int gen = generation;
        final String path = Api.url("/feeds/api/videos",
                "q", query,
                "orderby", orderBy,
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
                        footer.setText("No videos found for \"" + query + "\".");
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        footer.setVisibility(View.GONE);
                    }
                } else {
                    failed = true;
                    String msg = error != null ? error.getMessage() : "Could not search.";
                    if (videos.isEmpty()) {
                        footer.setText(msg);
                        footer.setVisibility(View.VISIBLE);
                    } else {
                        Toast.makeText(SearchActivity.this, msg, Toast.LENGTH_LONG).show();
                        footer.setVisibility(View.GONE);
                    }
                }
            }
        }.execute();
    }
}
