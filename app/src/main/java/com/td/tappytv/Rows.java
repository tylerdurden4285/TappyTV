package com.td.tappytv;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

/** One-line rows: the category rail, the country list and the channel list over the video. */
final class Rows extends RecyclerView.Adapter<Rows.Holder> {
    static final class Row {
        final String id, label, count;
        boolean on;              // coloured like the chosen row
        Row(String id, String label, String count) { this.id = id; this.label = label; this.count = count; }
    }

    interface Action { void on(Row row, int position); }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView label, count;
        Holder(View v) { super(v); label = v.findViewById(R.id.label); count = v.findViewById(R.id.count); }
    }

    List<Row> rows = new ArrayList<>();
    private String chosen = "";
    private final Action focused, clicked;
    Action held;

    Rows(Action focused, Action clicked) { this.focused = focused; this.clicked = clicked; }

    void show(List<Row> next, String chosen) {
        rows = next;
        this.chosen = chosen;
        notifyDataSetChanged();
    }

    /** Recolours the rows on screen without rebuilding them, so the remote never loses its place. */
    void choose(String id, RecyclerView list) {
        chosen = id;
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            int p = list.getChildAdapterPosition(v);
            if (p >= 0) v.setActivated(rows.get(p).id.equals(id));
        }
    }

    int indexOf(String id) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id.equals(id)) return i;
        return 0;
    }

    @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
        Holder h = new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.row, parent, false));
        h.itemView.setOnFocusChangeListener((v, has) -> {
            int p = h.getBindingAdapterPosition();
            if (has && p >= 0 && focused != null) focused.on(rows.get(p), p);
        });
        h.itemView.setOnClickListener(v -> {
            int p = h.getBindingAdapterPosition();
            if (p >= 0) clicked.on(rows.get(p), p);
        });
        h.itemView.setOnLongClickListener(v -> {
            int p = h.getBindingAdapterPosition();
            if (held == null || p < 0) return false;
            held.on(rows.get(p), p);
            return true;
        });
        return h;
    }

    @Override public void onBindViewHolder(Holder h, int position) {
        Row r = rows.get(position);
        h.label.setText(r.label);
        h.itemView.setActivated(r.on || r.id.equals(chosen));
        h.count.setText(r.count);
    }

    @Override public int getItemCount() { return rows.size(); }
}
