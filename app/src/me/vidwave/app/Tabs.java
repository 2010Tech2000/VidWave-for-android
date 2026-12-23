package me.vidwave.app;

import android.app.Activity;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Builds the old style tab strip (grey tabs, red underline on the selected one). */
public class Tabs {
    private Tabs() {
    }

    public static TextView add(Activity a, LinearLayout parent, String text, boolean weighted) {
        TextView tv = new TextView(a);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setBackgroundResource(R.drawable.tab_og);
        tv.setTextColor(a.getResources().getColorStateList(R.color.tab_text));
        tv.setClickable(true);
        tv.setFocusable(true);
        int h = Util.dp(a, 38);
        LinearLayout.LayoutParams lp;
        if (weighted) {
            lp = new LinearLayout.LayoutParams(0, h, 1f);
            tv.setPadding(Util.dp(a, 2), 0, Util.dp(a, 2), 0);
            tv.setTextSize(12);
        } else {
            lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, h);
            tv.setPadding(Util.dp(a, 12), 0, Util.dp(a, 12), 0);
            tv.setMinWidth(Util.dp(a, 88));
            tv.setTextSize(13);
        }
        parent.addView(tv, lp);
        return tv;
    }

    public static void select(TextView[] tabs, int active) {
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setSelected(i == active);
        }
    }
}
