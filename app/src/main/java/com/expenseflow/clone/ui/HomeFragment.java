package com.expenseflow.clone.ui;

import android.animation.ValueAnimator;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.expenseflow.clone.view.BarChartView;
import com.expenseflow.clone.view.DonutView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Dashboard: today's hero, week/month stats, category pie, weekly bars, recent list. */
public class HomeFragment extends Fragment implements Refreshable {
    private View root;
    private TxAdapter adapter;
    private double shownToday = 0;

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle b) {
        root = i.inflate(R.layout.fragment_home, c, false);
        adapter = new TxAdapter(t -> Ui.txActions(requireActivity(), t, root, this::refresh));
        RecyclerView rv = root.findViewById(R.id.recent);
        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        rv.setAdapter(adapter);
        root.findViewById(R.id.menu).setOnClickListener(v -> ((MainActivity) requireActivity()).openDrawer());
        root.findViewById(R.id.analyticsCta).setOnClickListener(v -> startActivity(HostActivity.intent(requireContext(), "analytics", 0)));
        root.findViewById(R.id.seeAll).setOnClickListener(v -> ((com.google.android.material.bottomnavigation.BottomNavigationView)
                requireActivity().findViewById(R.id.bottom)).setSelectedItemId(R.id.nav_history));
        root.findViewById(R.id.emptyAdd).setOnClickListener(v -> ((com.google.android.material.bottomnavigation.BottomNavigationView)
                requireActivity().findViewById(R.id.bottom)).setSelectedItemId(R.id.nav_add));
        refresh();
        return root;
    }

    @Override public void onResume() { super.onResume(); if (root != null) refresh(); }

    @Override public void refresh() {
        if (root == null) return;
        long now = System.currentTimeMillis();
        String cur = Prefs.currency(requireContext());
        List<Tx> all = Db.get(requireContext()).transactions(0);
        long today = Fmt.startOfDay(now), yest = Fmt.addDays(today, -1), tomorrow = Fmt.addDays(today, 1);
        long week = Fmt.startOfWeek(now), month = Fmt.startOfMonth(now), lastMonth = Fmt.addMonths(month, -1);
        double dToday = 0, dYest = 0, dWeek = 0, dMonth = 0, dLast = 0, bal = 0;
        double[] bars = new double[7];
        Map<String, Double> cats = new LinkedHashMap<>();
        for (Tx t : all) {
            bal += t.expense ? -t.amount : t.amount;
            if (!t.expense) continue;
            if (t.date >= today && t.date < tomorrow) dToday += t.amount;
            if (t.date >= yest && t.date < today) dYest += t.amount;
            if (t.date >= week) { dWeek += t.amount; int idx = (int) Math.round((Fmt.startOfDay(t.date) - week) / 86400000.0); if (idx >= 0 && idx < 7) bars[idx] += t.amount; }
            if (t.date >= month) { dMonth += t.amount; cats.merge(t.category, t.amount, Double::sum); }
            if (t.date >= lastMonth && t.date < month) dLast += t.amount;
        }
        ((TextView) root.findViewById(R.id.greeting)).setText(Fmt.greeting());
        ((TextView) root.findViewById(R.id.dateText)).setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now));
        animate((TextView) root.findViewById(R.id.heroAmount), dToday, cur);
        String delta;
        if (dYest <= 0 && dToday <= 0) delta = "Nothing spent yet today";
        else if (dYest <= 0) delta = "No spending yesterday";
        else { double pct = (dToday - dYest) / dYest * 100; delta = String.format(Locale.US, "%s%.0f%% vs yesterday", pct >= 0 ? "▲ " : "▼ ", Math.abs(pct)); }
        ((TextView) root.findViewById(R.id.heroDelta)).setText(delta);
        ((TextView) root.findViewById(R.id.balance)).setText("Total balance  " + Fmt.money(bal, cur));
        ((TextView) root.findViewById(R.id.weekAmount)).setText(Fmt.money(dWeek, cur));
        ((TextView) root.findViewById(R.id.monthAmount)).setText(Fmt.money(dMonth, cur));

        double[] cv = new double[cats.size()]; int[] cc = new int[cats.size()]; int k = 0; StringBuilder lg = new StringBuilder();
        for (Map.Entry<String, Double> e : cats.entrySet()) {
            cv[k] = e.getValue(); cc[k] = Cats.color(e.getKey()); k++;
            lg.append(Cats.emoji(e.getKey())).append(' ').append(e.getKey()).append(" ")
                    .append(Math.round(e.getValue() / dMonth * 100)).append("%   ");
        }
        ((DonutView) root.findViewById(R.id.pie)).set(cv, cc, cats.isEmpty() ? "No data" : Fmt.money(dMonth, cur));
        ((TextView) root.findViewById(R.id.legend)).setText(lg);
        ((BarChartView) root.findViewById(R.id.bars)).set(new String[]{"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}, bars);
        int hi = -1, lo = -1;
        for (int i = 0; i < 7; i++) { if (bars[i] > 0 && (hi < 0 || bars[i] > bars[hi])) hi = i; if (bars[i] > 0 && (lo < 0 || bars[i] < bars[lo])) lo = i; }
        String[] dn = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        ((TextView) root.findViewById(R.id.hiLo)).setText(hi < 0 ? "No spending this week" :
                "Highest: " + dn[hi] + " " + Fmt.money(bars[hi], cur) + "  •  Lowest: " + dn[lo] + " " + Fmt.money(bars[lo], cur));

        List<Tx> recent = new ArrayList<>(all.subList(0, Math.min(5, all.size())));
        adapter.set(recent, false);
        root.findViewById(R.id.empty).setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.recent).setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void animate(TextView tv, double to, String cur) {
        ValueAnimator a = ValueAnimator.ofFloat((float) shownToday, (float) to);
        a.setDuration(600);
        a.addUpdateListener(v -> tv.setText(Fmt.money((float) v.getAnimatedValue(), cur)));
        a.start();
        shownToday = to;
    }
}
