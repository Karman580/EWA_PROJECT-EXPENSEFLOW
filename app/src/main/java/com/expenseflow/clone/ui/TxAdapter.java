package com.expenseflow.clone.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Cats;
import com.expenseflow.clone.data.Fmt;
import com.expenseflow.clone.data.Tx;

import java.util.ArrayList;
import java.util.List;

/** Transaction list with optional "Today / Yesterday / date" group headers. */
public class TxAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    public interface OnTap { void tap(Tx t); }

    private final List<Object> rows = new ArrayList<>(); // String header or Tx
    private final OnTap onTap;
    private boolean showDate;

    public TxAdapter(OnTap onTap) { this.onTap = onTap; }

    /** grouped=true: day headers; false: each tile shows its own date. */
    public void set(List<Tx> txs, boolean grouped) {
        rows.clear(); showDate = !grouped;
        String last = null;
        for (Tx t : txs) {
            if (grouped) {
                String h = Fmt.dayLabel(t.date);
                if (!h.equals(last)) { rows.add(h); last = h; }
            }
            rows.add(t);
        }
        notifyDataSetChanged();
    }

    @Override public int getItemViewType(int i) { return rows.get(i) instanceof String ? 0 : 1; }
    @Override public int getItemCount() { return rows.size(); }

    @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int type) {
        View v = LayoutInflater.from(p.getContext()).inflate(type == 0 ? R.layout.item_header : R.layout.item_tx, p, false);
        return new RecyclerView.ViewHolder(v) {};
    }

    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int i) {
        Object o = rows.get(i);
        if (o instanceof String) { ((TextView) h.itemView).setText((String) o); return; }
        Tx t = (Tx) o;
        View v = h.itemView;
        TextView av = v.findViewById(R.id.avatar);
        av.setText(Cats.emoji(t.category));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(15 * v.getResources().getDisplayMetrics().density);
        g.setColor(Cats.tint(t.category));
        av.setBackground(g);
        ((TextView) v.findViewById(R.id.title)).setText(t.category);
        StringBuilder sub = new StringBuilder();
        if (showDate) sub.append(Fmt.date(t.date));
        if (!t.note.isEmpty()) sub.append(sub.length() > 0 ? " • " : "").append(t.note);
        if (t.receipt != null) sub.append(sub.length() > 0 ? "  " : "").append("📎");
        TextView s = v.findViewById(R.id.sub);
        s.setText(sub); s.setVisibility(sub.length() == 0 ? View.GONE : View.VISIBLE);
        TextView a = v.findViewById(R.id.amount);
        a.setText((t.expense ? "-" : "+") + Fmt.money(t.amount, t.currency));
        a.setTextColor(v.getResources().getColor(t.expense ? R.color.expense : R.color.income, null));
        v.setOnClickListener(x -> onTap.tap(t));
    }
}
