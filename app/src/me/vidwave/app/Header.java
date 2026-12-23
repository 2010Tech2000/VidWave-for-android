package me.vidwave.app;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** Adds action buttons to the shared top bar. */
public class Header {
    private Header() {
    }

    /** Adds the menu button shown to the left of the logo. */
    public static ImageButton addNav(Activity a, int iconRes, View.OnClickListener listener) {
        View nav = a.findViewById(R.id.headerNav);
        if (!(nav instanceof LinearLayout)) return null;
        LinearLayout box = (LinearLayout) nav;
        ImageButton b = new ImageButton(a);
        b.setImageResource(iconRes);
        b.setBackgroundResource(R.drawable.btn_text);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = Util.dp(a, 6);
        b.setPadding(pad, pad, pad, pad);
        int size = Util.dp(a, 38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        if (listener != null) b.setOnClickListener(listener);
        box.addView(b, lp);
        return b;
    }

    public static ImageButton addIcon(Activity a, int iconRes, View.OnClickListener listener) {
        LinearLayout actions = (LinearLayout) a.findViewById(R.id.headerActions);
        ImageButton b = new ImageButton(a);
        b.setImageResource(iconRes);
        b.setBackgroundResource(R.drawable.btn_text);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = Util.dp(a, 7);
        b.setPadding(pad, pad, pad, pad);
        int size = Util.dp(a, 38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        if (listener != null) b.setOnClickListener(listener);
        actions.addView(b, lp);
        return b;
    }

    public static Button addText(Activity a, String text, View.OnClickListener listener) {
        LinearLayout actions = (LinearLayout) a.findViewById(R.id.headerActions);
        Button b = new Button(a);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13);
        b.setSingleLine(true);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setBackgroundResource(R.drawable.btn_text);
        int pad = Util.dp(a, 9);
        b.setPadding(pad, 0, pad, 0);
        int h = Util.dp(a, 38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, h);
        if (listener != null) b.setOnClickListener(listener);
        actions.addView(b, lp);
        return b;
    }
}
