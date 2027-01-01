package com.td.tappytv;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The grid of channel logos. */
final class Cards extends RecyclerView.Adapter<Cards.Holder> {
    interface Action { void on(Playlist.Channel channel, int position); }

    static final class Holder extends RecyclerView.ViewHolder {
        final View tile;
        final ImageView logo;
        final TextView initials, title, star, info, now;
        Holder(View v) {
            super(v);
            tile = v.findViewById(R.id.tile);
            logo = v.findViewById(R.id.logo);
            initials = v.findViewById(R.id.initials);
            title = v.findViewById(R.id.title);
            star = v.findViewById(R.id.star);
            info = v.findViewById(R.id.info);
            now = v.findViewById(R.id.now);
        }
    }

    List<Playlist.Channel> channels = new ArrayList<>();
    Guide guide = new Guide();
    private final Set<String> favorites;
    private final Action clicked, held;

    Cards(Set<String> favorites, Action clicked, Action held) { this.favorites = favorites; this.clicked = clicked; this.held = held; }

    void show(List<Playlist.Channel> next) {
        channels = next;
        notifyDataSetChanged();
    }

    @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
        Holder h = new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.card, parent, false));
        h.itemView.setOnFocusChangeListener((v, has) -> {
            v.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f).setDuration(120).start();
            h.title.setEllipsize(has ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);      // a long name scrolls past
            h.title.setSelected(has);
            h.now.setEllipsize(h.title.getEllipsize());
            h.now.setSelected(has);
        });
        h.itemView.setOnClickListener(v -> {
            int p = h.getBindingAdapterPosition();
            if (p >= 0) clicked.on(channels.get(p), p);
        });
        h.itemView.setOnLongClickListener(v -> {
            int p = h.getBindingAdapterPosition();
            if (p >= 0) held.on(channels.get(p), p);
            return true;
        });
        return h;
    }

    /** Refreshes the "Now" lines on screen without touching the logos or the remote's place. */
    void clockMoved() { notifyItemRangeChanged(0, channels.size(), "now"); }

    @Override public void onBindViewHolder(Holder h, int position, List<Object> only) {
        if (only.isEmpty()) onBindViewHolder(h, position); else showNow(h, channels.get(position));
    }

    private void showNow(Holder h, Playlist.Channel c) {
        Guide.Show show = guide.on(c, System.currentTimeMillis());
        String text = show == null ? "" : "Now: " + show.title;
        if (!text.contentEquals(h.now.getText())) h.now.setText(text);
    }

    @Override public void onBindViewHolder(Holder h, int position) {
        Playlist.Channel c = channels.get(position);
        h.title.setText(c.title);
        h.star.setVisibility(favorites.contains(c.key) ? View.VISIBLE : View.GONE);
        h.info.setText(describe(c));
        showNow(h, c);
        h.initials.setText(c.title);
        h.initials.setVisibility(View.VISIBLE);
        h.tile.setBackgroundResource(R.drawable.tile);
        if (c.logo.isEmpty()) {
            Glide.with(h.logo).clear(h.logo);
            h.logo.setImageDrawable(null);
            return;
        }
        Glide.with(h.logo).asBitmap().load(new Logos.Logo(c.logo, c.home)).override(300, 150).fitCenter().listener(new RequestListener<Bitmap>() {
            @Override public boolean onLoadFailed(GlideException e, Object model, Target<Bitmap> target, boolean first) { return false; }
            @Override public boolean onResourceReady(Bitmap logo, Object model, Target<Bitmap> target, DataSource source, boolean first) {
                h.initials.setVisibility(View.GONE);
                h.tile.setBackgroundResource(isDark(logo) ? R.drawable.tile_light : R.drawable.tile);
                return false;
            }
        }).into(h.logo);
    }

    /** A dark logo gets a light tile, otherwise it cannot be seen. */
    private static boolean isDark(Bitmap b) {
        if (b.getConfig() == Bitmap.Config.HARDWARE) b = b.copy(Bitmap.Config.ARGB_8888, false);
        if (b == null) return false;
        long dark = 0, solid = 0;
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int p = b.getPixel(x * b.getWidth() / 24, y * b.getHeight() / 24);
            if (Color.alpha(p) < 128) continue;
            solid++;
            if (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11 < 7000) dark++;
        }
        return solid > 0 && solid < 560 && dark * 100 > solid * 40;      // a picture that fills its frame brings its own background
    }

    static String describe(Playlist.Channel c) {
        StringBuilder s = new StringBuilder(c.quality());
        if (!c.country.isEmpty()) s.append(s.length() > 0 ? "  ·  " : "").append(country(c.country));
        if (c.geoBlocked) s.append(s.length() > 0 ? "  ·  " : "").append("Region locked");
        return s.toString();
    }

    static String country(String code) { return new Locale("", code).getDisplayCountry(Locale.ENGLISH); }

    @Override public int getItemCount() { return channels.size(); }
}
