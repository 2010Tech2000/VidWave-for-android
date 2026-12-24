package me.vidwave.app;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

public class VideoAdapter extends BaseAdapter {
    private static final int[] STAR_IDS = {
            R.id.star1, R.id.star2, R.id.star3, R.id.star4, R.id.star5
    };

    private final LayoutInflater inflater;
    private final List<Video> items;

    public VideoAdapter(Context ctx, List<Video> items) {
        this.inflater = LayoutInflater.from(ctx);
        this.items = items;
    }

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
        Holder h;
        if (row == null) {
            row = inflater.inflate(R.layout.row_video, parent, false);
            h = new Holder();
            h.thumb = (ImageView) row.findViewById(R.id.thumb);
            h.duration = (TextView) row.findViewById(R.id.duration);
            h.title = (TextView) row.findViewById(R.id.title);
            h.uploader = (TextView) row.findViewById(R.id.uploader);
            h.meta = (TextView) row.findViewById(R.id.meta);
            h.ratingRow = row.findViewById(R.id.ratingRow);
            h.ratingText = (TextView) row.findViewById(R.id.ratingText);
            h.stars = new ImageView[5];
            for (int i = 0; i < 5; i++) {
                h.stars[i] = (ImageView) row.findViewById(STAR_IDS[i]);
            }
            row.setTag(h);
        } else {
            h = (Holder) row.getTag();
        }

        Video v = items.get(position);
        h.title.setText(v.title);
        if (v.activityTitle.length() > 0) {
            h.uploader.setText(v.activityTitle);
            h.uploader.setVisibility(View.VISIBLE);
        } else if (v.uploader.length() > 0) {
            h.uploader.setText("by " + v.uploader);
            h.uploader.setVisibility(View.VISIBLE);
        } else {
            h.uploader.setVisibility(View.GONE);
        }

        if (v.ratingCount > 0) {
            int full = (int) Math.round(v.rating);
            if (full < 0) full = 0;
            if (full > 5) full = 5;
            for (int i = 0; i < 5; i++) {
                h.stars[i].setImageResource(i < full
                        ? R.drawable.ic_rating_star_full : R.drawable.ic_rating_star_empty);
            }
            h.ratingText.setText(Util.formatRating(v.rating) + "/5.0");
            h.ratingRow.setVisibility(View.VISIBLE);
        } else {
            h.ratingRow.setVisibility(View.GONE);
        }
        h.meta.setText(Util.formatViews(v.views));

        String dur = Util.formatDuration(v.duration);
        if (dur.length() > 0) {
            h.duration.setText(dur);
            h.duration.setVisibility(View.VISIBLE);
        } else {
            h.duration.setVisibility(View.GONE);
        }
        ThumbLoader.load(h.thumb, v.thumbSmall, 160, 120);
        return row;
    }

    static class Holder {
        ImageView thumb;
        TextView duration;
        TextView title;
        TextView uploader;
        TextView meta;
        View ratingRow;
        TextView ratingText;
        ImageView[] stars;
    }
}
