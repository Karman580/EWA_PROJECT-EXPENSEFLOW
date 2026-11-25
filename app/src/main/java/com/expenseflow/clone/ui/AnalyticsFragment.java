package com.expenseflow.clone.ui;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Cats;
import com.expenseflow.clone.data.Db;
import com.expenseflow.clone.data.Fmt;
import com.expenseflow.clone.data.Tx;
import com.expenseflow.clone.view.BarChartView;
import com.expenseflow.clone.view.DonutView;
import com.expenseflow.clone.view.LineChartView;
import com.google.android.material.button.MaterialButtonToggleGroup;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Compare any two days/weeks/months, category movers, and four dashboard charts. */
public class AnalyticsFragment extends Fragment {
    public static AnalyticsFragment make(long eventId) {
        AnalyticsFragment f = new AnalyticsFragment(); Bundle b = new Bundle(); b.putLong("eventId", eventId); f.setArguments(b); return f;
    }

    private View root;
    private List<Tx> all;
    private int period = 0; // 0 day, 1 week, 2 month
    private long a, b;      // bucket starts of the two compared periods

    private long start(int p, long t) { return p == 0 ? Fmt.startOfDay(t) : p == 1 ? Fmt.startOfWeek(t) : Fmt.startOfMonth(t); }
    private long next(int p, long s) { return p == 0 ? Fmt.addDays(s, 1) : p == 1 ? Fmt.addDays(s, 7) : Fmt.addMonths(s, 1); }
    private long prev(int p, long s) { return p == 0 ? Fmt.addDays(s, -1) : p == 1 ? Fmt.addDays(s, -7) : Fmt.addMonths(s, -1); }
    private String unit() { return new String[]{"day", "week", "month"}[period]; }

    private String label(long s) {
        if (period == 2) return new SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(s);
        if (period == 1) return "Week of " + new SimpleDateFormat("d MMM", Locale.getDefault()).format(s);
        return Fmt.date(s);
    }

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        root = i.inflate(R.layout.fragment_analytics, c, false);
        long eventId = getArguments() == null ? 0 : getArguments().getLong("eventId");
        all = Db.get(requireContext()).transactions(eventId);
        long now = System.currentTimeMillis();
        b = start(period, now); a = prev(period, b);
        ((MaterialButtonToggleGroup) root.findViewById(R.id.period)).check(R.id.pDay);
        ((MaterialButtonToggleGroup) root.findViewById(R.id.period)).addOnButtonCheckedListener((g, id, on) -> {
            if (!on) return;
            period = id == R.id.pDay ? 0 : id == R.id.pWeek ? 1 : 2;
            b = start(period, System.currentTimeMillis()); a = prev(period, b); render();
        });
        root.findViewById(R.id.first).setOnClickListener(v -> pick(true));
        root.findViewById(R.id.second).setOnClickListener(v -> pick(false));
        render();
        return root;
    }

    private void pick(boolean first) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(first ? a : b);
        DatePickerDialog d = new DatePickerDialog(requireContext(), (dp, y, m, day) -> {
            c.set(y, m, day);
            if (first) a = start(period, c.getTimeInMillis()); else b = start(period, c.getTimeInMillis());
            render();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        d.setTitle("Pick any date in the " + unit());
        d.show();
    }

    private double total(long s, long e) {
        double t = 0; for (Tx x : all) if (x.expense && x.date >= s && x.date < e) t += x.amount; return t;
    }

    private Map<String, Double> catSums(long s, long e) {
        Map<String, Double> m = new LinkedHashMap<>();
        for (Tx x : all) if (x.expense && x.date >= s && x.date < e) m.merge(x.category, x.amount, Double::sum);
        return m;
    }

    private void render() {
        String cur = Prefs.currency(requireContext());
        boolean hasData = false; for (Tx x : all) if (x.expense) hasData = true;
        root.findViewById(R.id.empty).setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.dash).setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);

        ((TextView) root.findViewById(R.id.cmpTitle)).setText("Compare any two " + unit() + "s");
        ((TextView) root.findViewById(R.id.first)).setText("First: " + label(a));
        ((TextView) root.findViewById(R.id.second)).setText("Second: " + label(b));
        double ta = total(a, next(period, a)), tb = total(b, next(period, b)), diff = tb - ta;
        String pct = ta > 0 ? String.format(Locale.US, " (%+.0f%%)", diff / ta * 100) : "";
        ((TextView) root.findViewById(R.id.cmpCard)).setText(label(a) + ":  " + Fmt.money(ta, cur) + "\n" + label(b) + ":  " + Fmt.money(tb, cur)
                + "\n\n" + (diff > 0 ? "▲ Spent " + Fmt.money(diff, cur) + " more" : diff < 0 ? "▼ Spent " + Fmt.money(-diff, cur) + " less" : "No change") + pct);

        // category movers, biggest absolute change first
        Map<String, Double> ca = catSums(a, next(period, a)), cb = catSums(b, next(period, b));
        List<String> keys = new ArrayList<>(ca.keySet()); for (String k : cb.keySet()) if (!keys.contains(k)) keys.add(k);
        Collections.sort(keys, (x, y) -> Double.compare(Math.abs(cb.getOrDefault(y, 0.0) - ca.getOrDefault(y, 0.0)), Math.abs(cb.getOrDefault(x, 0.0) - ca.getOrDefault(x, 0.0))));
        android.widget.LinearLayout mv = root.findViewById(R.id.movers);
        mv.removeAllViews();
        if (keys.isEmpty()) mv.addView(line("No spending in either period.", 0xFF6B736D));
        for (String k : keys) {
            double d = cb.getOrDefault(k, 0.0) - ca.getOrDefault(k, 0.0);
            mv.addView(line(Cats.emoji(k) + " " + k + "   " + (d > 0 ? "▲ +" : d < 0 ? "▼ -" : "") + Fmt.money(Math.abs(d), cur), d > 0 ? 0xFFA33F22 : d < 0 ? 0xFF0F7A4A : 0xFF6B736D));
        }

        // dashboard
        double inc = 0, exp = 0; Map<String, Double> cs = new LinkedHashMap<>();
        for (Tx x : all) { if (x.expense) { exp += x.amount; cs.merge(x.category, x.amount, Double::sum); } else inc += x.amount; }
        ((DonutView) root.findViewById(R.id.dIE)).set(new double[]{inc, exp}, new int[]{0xFF0F7A4A, 0xFFE0A51C}, Fmt.money(inc - exp, cur));
        ((TextView) root.findViewById(R.id.lIE)).setText("Income " + Fmt.money(inc, cur) + "  •  Expense " + Fmt.money(exp, cur));
        double[] cv = new double[cs.size()]; int[] cc = new int[cs.size()]; int n = 0; StringBuilder lg = new StringBuilder();
        for (Map.Entry<String, Double> e : cs.entrySet()) { cv[n] = e.getValue(); cc[n++] = Cats.color(e.getKey());
            lg.append(e.getKey()).append(' ').append(Math.round(e.getValue() / exp * 100)).append("%  "); }
        ((DonutView) root.findViewById(R.id.dCat)).set(cv, cc, hasData ? Fmt.money(exp, cur) : "No expenses");
        ((TextView) root.findViewById(R.id.lCat)).setText(lg);

        String[] ml = new String[12]; double[] mvv = new double[12];
        long m0 = Fmt.addMonths(Fmt.startOfMonth(System.currentTimeMillis()), -11);
        for (int k = 0; k < 12; k++) { long s = Fmt.addMonths(m0, k); ml[k] = new SimpleDateFormat("MMM", Locale.getDefault()).format(s); mvv[k] = total(s, Fmt.addMonths(s, 1)); }
        ((BarChartView) root.findViewById(R.id.dTrend)).set(ml, mvv);

        List<Tx> asc = new ArrayList<>(all); Collections.reverse(asc);
        List<Double> run = new ArrayList<>(); List<String> rl = new ArrayList<>(); double sum = 0;
        for (Tx x : asc) if (x.expense) { sum += x.amount; run.add(sum); rl.add(new SimpleDateFormat("d MMM", Locale.getDefault()).format(x.date)); }
        double[] rv = new double[run.size()]; for (int k = 0; k < rv.length; k++) rv[k] = run.get(k);
        ((LineChartView) root.findViewById(R.id.dCum)).set(rl.toArray(new String[0]), rv);
    }

    private TextView line(String s, int color) {
        TextView t = new TextView(requireContext()); t.setText(s); t.setTextColor(color); t.setTextSize(15);
        t.setPadding(0, Ui.dp(requireContext(), 6), 0, Ui.dp(requireContext(), 6)); return t;
    }
}
