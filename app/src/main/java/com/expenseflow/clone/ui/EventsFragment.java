package com.expenseflow.clone.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Db;
import com.expenseflow.clone.data.Ev;
import com.expenseflow.clone.data.Fmt;

import java.util.ArrayList;
import java.util.List;

/** List of events; tapping one opens its workspace. */
public class EventsFragment extends Fragment {
    private View root;
    private final List<Ev> items = new ArrayList<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle b) {
        root = i.inflate(R.layout.fragment_events, c, false);
        RecyclerView rv = root.findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int t) {
                com.google.android.material.card.MaterialCardView cv = new com.google.android.material.card.MaterialCardView(requireContext(), null, 0);
                cv.setRadius(Ui.dp(requireContext(), 18)); cv.setCardElevation(Ui.dp(requireContext(), 2));
                RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2); lp.bottomMargin = Ui.dp(requireContext(), 10);
                cv.setLayoutParams(lp);
                TextView tv = new TextView(requireContext()); tv.setPadding(Ui.dp(requireContext(), 18), Ui.dp(requireContext(), 16), Ui.dp(requireContext(), 18), Ui.dp(requireContext(), 16));
                tv.setTextSize(16); cv.addView(tv);
                return new RecyclerView.ViewHolder(cv) {};
            }
            @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
                Ev e = items.get(p);
                TextView tv = (TextView) ((ViewGroup) h.itemView).getChildAt(0);
                tv.setText("🗂  " + e.name + "\n" + e.count + " txns • " + Fmt.money(e.spent, Prefs.currency(requireContext())) + " spent");
                h.itemView.setOnClickListener(v -> startActivity(HostActivity.intent(requireContext(), "event", e.id)));
            }
            @Override public int getItemCount() { return items.size(); }
        };
        rv.setAdapter(adapter);
        root.findViewById(R.id.fab).setOnClickListener(v -> {
            EditText e = new EditText(requireContext()); e.setHint("e.g. Goa Trip, Wedding");
            e.setPadding(Ui.dp(requireContext(), 24), Ui.dp(requireContext(), 16), Ui.dp(requireContext(), 24), Ui.dp(requireContext(), 8));
            new AlertDialog.Builder(requireContext()).setTitle("New Event").setView(e).setNegativeButton("Cancel", null)
                    .setPositiveButton("Create", (d, w) -> {
                        String n = e.getText().toString().trim();
                        if (n.isEmpty()) return;
                        long id = Db.get(requireContext()).addEvent(n);
                        startActivity(HostActivity.intent(requireContext(), "event", id));
                    }).show();
        });
        return root;
    }

    @Override public void onResume() {
        super.onResume();
        items.clear(); items.addAll(Db.get(requireContext()).events());
        adapter.notifyDataSetChanged();
        root.findViewById(R.id.empty).setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
