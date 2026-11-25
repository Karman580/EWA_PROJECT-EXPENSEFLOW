package com.expenseflow.clone.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Cats;
import com.expenseflow.clone.data.Db;
import com.expenseflow.clone.data.Fmt;
import com.expenseflow.clone.data.Tx;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.MaterialDatePicker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Searchable, filterable, sortable transaction history. Also embedded in an event workspace. */
public class HistoryFragment extends Fragment implements Refreshable {
    public static HistoryFragment make(long eventId) {
        HistoryFragment f = new HistoryFragment(); Bundle b = new Bundle(); b.putLong("eventId", eventId); f.setArguments(b); return f;
    }

    private View root;
    private long eventId;
    private TxAdapter adapter;
    private String query = "";
    private int type = 0;            // 0 any, 1 expense, 2 income
    private Long from, to;           // date range (millis, inclusive days)
    private final Set<String> cats = new HashSet<>();
    private Double min, max;
    private int sort = 0;            // 0 newest, 1 oldest, 2 highest, 3 lowest

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle b) {
        eventId = getArguments() == null ? 0 : getArguments().getLong("eventId");
        root = i.inflate(R.layout.fragment_history, c, false);
        if (eventId > 0) root.findViewById(R.id.title).setVisibility(View.GONE); // embedded: no title
        adapter = new TxAdapter(t -> Ui.txActions(requireActivity(), t, root, this::refresh));
        RecyclerView rv = root.findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        rv.setAdapter(adapter);
        ((EditText) root.findViewById(R.id.search)).addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { query = s.toString().trim(); refresh(); }
        });
        root.findViewById(R.id.filterBtn).setOnClickListener(v -> filterSheet());
        root.findViewById(R.id.sortBtn).setOnClickListener(v -> {
            PopupMenu m = new PopupMenu(requireContext(), v);
            String[] n = {"Newest first", "Oldest first", "Highest amount", "Lowest amount"};
            for (int k = 0; k < n.length; k++) m.getMenu().add(0, k, k, (k == sort ? "✓ " : "    ") + n[k]);
            m.setOnMenuItemClickListener(it -> { sort = it.getItemId(); refresh(); return true; });
            m.show();
        });
        root.findViewById(R.id.clearAll).setOnClickListener(v -> clearFilters());
        refresh();
        return root;
    }

    @Override public void onResume() { super.onResume(); if (root != null) refresh(); }

    private int activeGroups() {
        return (type != 0 ? 1 : 0) + (from != null ? 1 : 0) + (!cats.isEmpty() ? 1 : 0) + (min != null || max != null ? 1 : 0);
    }

    private void clearFilters() {
        type = 0; from = to = null; cats.clear(); min = max = null; query = "";
        ((EditText) root.findViewById(R.id.search)).setText("");
        refresh();
    }

    @Override public void refresh() {
        if (root == null) return;
        List<Tx> all = Db.get(requireContext()).transactions(eventId);
        String q = query.toLowerCase(Locale.getDefault());
        List<Tx> out = new ArrayList<>();
        for (Tx t : all) {
            if (type == 1 && !t.expense || type == 2 && t.expense) continue;
            if (from != null && (t.date < from || t.date >= Fmt.addDays(to, 1))) continue;
            if (!cats.isEmpty() && !cats.contains(t.category)) continue;
            if (min != null && t.amount < min || max != null && t.amount > max) continue;
            if (!q.isEmpty() && !(t.category.toLowerCase().contains(q) || t.note.toLowerCase().contains(q)
                    || String.valueOf(t.amount).contains(q) || String.format(Locale.US, "%.0f", t.amount).contains(q))) continue;
            out.add(t);
        }
        Comparator<Tx> cmp = sort == 0 ? (a, b) -> Long.compare(b.date, a.date) : sort == 1 ? (a, b) -> Long.compare(a.date, b.date)
                : sort == 2 ? (a, b) -> Double.compare(b.amount, a.amount) : (a, b) -> Double.compare(a.amount, b.amount);
        Collections.sort(out, cmp);
        adapter.set(out, sort < 2);

        double inc = 0, exp = 0;
        for (Tx t : out) if (t.expense) exp += t.amount; else inc += t.amount;
        String cur = Prefs.currency(requireContext());
        ((TextView) root.findViewById(R.id.totals)).setText("Income " + Fmt.money(inc, cur) + "   •   Expense " + Fmt.money(exp, cur)
                + "   •   " + out.size() + " txns");

        TextView badge = root.findViewById(R.id.badge);
        badge.setVisibility(activeGroups() > 0 ? View.VISIBLE : View.GONE);
        badge.setText("" + activeGroups());
        chips();

        boolean none = out.isEmpty(), filtered = activeGroups() > 0 || !query.isEmpty();
        root.findViewById(R.id.empty).setVisibility(none ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.list).setVisibility(none ? View.GONE : View.VISIBLE);
        ((TextView) root.findViewById(R.id.emptyIcon)).setText(filtered ? "🔍" : "🧾");
        ((TextView) root.findViewById(R.id.emptyTitle)).setText(filtered ? "No matching transactions" : "No transactions yet");
        ((TextView) root.findViewById(R.id.emptyMsg)).setText(filtered ? "Try changing or clearing your filters." : "Add one from the + tab.");
        root.findViewById(R.id.clearAll).setVisibility(filtered ? View.VISIBLE : View.GONE);
    }

    private void chips() {
        LinearLayout row = root.findViewById(R.id.chips);
        row.removeAllViews();
        if (type != 0) row.addView(chip(type == 1 ? "Expenses" : "Income", () -> { type = 0; refresh(); }));
        if (from != null) row.addView(chip(Fmt.date(from) + " – " + Fmt.date(to), () -> { from = to = null; refresh(); }));
        if (!cats.isEmpty()) row.addView(chip(cats.size() == 1 ? cats.iterator().next() : cats.size() + " categories", () -> { cats.clear(); refresh(); }));
        if (min != null || max != null) row.addView(chip((min == null ? "Up to " : Fmt.symbol("INR") + String.format(Locale.US, "%.0f", min) + " – ")
                + (max == null ? "" : Fmt.symbol("INR") + String.format(Locale.US, "%.0f", max)), () -> { min = max = null; refresh(); }));
        root.findViewById(R.id.chipScroll).setVisibility(row.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        if (row.getChildCount() > 0) {
            Chip clear = new Chip(requireContext()); clear.setText("Clear all"); clear.setOnClickListener(v -> clearFilters()); row.addView(clear);
        }
    }

    private Chip chip(String text, Runnable onClose) {
        Chip c = new Chip(requireContext());
        c.setText(text); c.setCloseIconVisible(true); c.setOnCloseIconClickListener(v -> onClose.run());
        return c;
    }

    private void filterSheet() {
        BottomSheetDialog d = new BottomSheetDialog(requireContext());
        android.widget.ScrollView sv = new android.widget.ScrollView(requireContext());
        LinearLayout l = new LinearLayout(requireContext());
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(requireContext(), 20);
        l.setPadding(p, p, p, p);
        sv.addView(l);
        l.addView(label("Type"));
        android.widget.RadioGroup rg = new android.widget.RadioGroup(requireContext());
        rg.setOrientation(LinearLayout.HORIZONTAL);
        String[] tn = {"Any", "Expense", "Income"};
        for (int k = 0; k < 3; k++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(requireContext());
            rb.setText(tn[k]); rb.setId(100 + k); rg.addView(rb);
        }
        int[] t = {type}; rg.check(100 + type);
        rg.setOnCheckedChangeListener((g, id) -> t[0] = id - 100);
        l.addView(rg);

        l.addView(label("Date range"));
        Long[] fr = {from, to};
        Button db = new Button(requireContext());
        db.setText(from == null ? "Pick range" : Fmt.date(from) + " – " + Fmt.date(to));
        db.setOnClickListener(v -> {
            MaterialDatePicker<androidx.core.util.Pair<Long, Long>> mp = MaterialDatePicker.Builder.dateRangePicker().build();
            mp.addOnPositiveButtonClickListener(sel -> {
                // picker returns UTC midnights; shift to local day start
                java.util.TimeZone z = java.util.TimeZone.getDefault();
                fr[0] = Fmt.startOfDay(sel.first - z.getOffset(sel.first)); fr[1] = Fmt.startOfDay(sel.second - z.getOffset(sel.second));
                db.setText(Fmt.date(fr[0]) + " – " + Fmt.date(fr[1]));
            });
            mp.show(getChildFragmentManager(), "range");
        });
        l.addView(db);

        l.addView(label("Categories"));
        Set<String> sel = new HashSet<>(cats);
        com.google.android.material.chip.ChipGroup cg = new com.google.android.material.chip.ChipGroup(requireContext());
        Set<String> names = new java.util.LinkedHashSet<>(java.util.Arrays.asList(Cats.BUILTIN));
        names.addAll(Db.get(requireContext()).customCategories());
        names.add("Income");
        for (String n : names) {
            Chip c = new Chip(requireContext()); c.setText(Cats.emoji(n) + " " + n); c.setCheckable(true); c.setChecked(sel.contains(n));
            c.setOnCheckedChangeListener((b, on) -> { if (on) sel.add(n); else sel.remove(n); });
            cg.addView(c);
        }
        l.addView(cg);

        l.addView(label("Amount"));
        LinearLayout ar = new LinearLayout(requireContext());
        EditText mn = num("Min", min), mx = num("Max", max);
        ar.addView(mn, new LinearLayout.LayoutParams(0, -2, 1)); ar.addView(mx, new LinearLayout.LayoutParams(0, -2, 1));
        l.addView(ar);

        LinearLayout br = new LinearLayout(requireContext());
        Button reset = new Button(requireContext()); reset.setText("Reset");
        Button apply = new Button(requireContext()); apply.setText("Apply");
        reset.setOnClickListener(v -> { type = 0; from = to = null; cats.clear(); min = max = null; d.dismiss(); refresh(); });
        apply.setOnClickListener(v -> {
            type = t[0]; from = fr[0]; to = fr[1]; cats.clear(); cats.addAll(sel);
            min = parse(mn); max = parse(mx);
            d.dismiss(); refresh();
        });
        br.addView(reset, new LinearLayout.LayoutParams(0, -2, 1)); br.addView(apply, new LinearLayout.LayoutParams(0, -2, 1));
        l.addView(br);
        d.setContentView(sv);
        d.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        d.show();
    }

    private TextView label(String s) {
        TextView v = new TextView(requireContext()); v.setText(s); v.setTypeface(null, android.graphics.Typeface.BOLD); v.setPadding(0, Ui.dp(requireContext(), 14), 0, Ui.dp(requireContext(), 4));
        return v;
    }

    private EditText num(String hint, Double v) {
        EditText e = new EditText(requireContext()); e.setHint(hint);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (v != null) e.setText(String.format(Locale.US, "%.0f", v));
        return e;
    }

    private static Double parse(EditText e) {
        try { return Double.parseDouble(e.getText().toString().trim()); } catch (Exception x) { return null; }
    }
}
