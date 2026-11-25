package com.expenseflow.clone.ui;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Db;
import com.expenseflow.clone.data.Exporter;
import com.expenseflow.clone.data.Fmt;
import com.expenseflow.clone.data.Tx;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.datepicker.MaterialDatePicker;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Library of generated PDF/Excel reports: generate, search, sort, open, share, rename, delete. */
public class ReportsFragment extends Fragment implements Refreshable {
    public static ReportsFragment make(boolean autoStart) {
        ReportsFragment f = new ReportsFragment(); Bundle b = new Bundle(); b.putBoolean("auto", autoStart); f.setArguments(b); return f;
    }

    private View root;
    private String query = "";
    private boolean newestFirst = true;
    private final List<File> shown = new ArrayList<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;

    private File dir() { File d = new File(requireContext().getFilesDir(), "reports"); d.mkdirs(); return d; }

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle b) {
        root = i.inflate(R.layout.fragment_reports, c, false);
        RecyclerView rv = root.findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int t) {
                TextView tv = new TextView(requireContext());
                int pd = Ui.dp(requireContext(), 14);
                tv.setPadding(pd, pd, pd, pd); tv.setTextSize(15);
                RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2); lp.topMargin = Ui.dp(requireContext(), 8);
                tv.setLayoutParams(lp);
                tv.setBackgroundResource(R.drawable.chip_bg);
                return new RecyclerView.ViewHolder(tv) {};
            }
            @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
                File f = shown.get(p); boolean pdf = f.getName().endsWith(".pdf");
                TextView tv = (TextView) h.itemView;
                tv.setText((pdf ? "📕 PDF   " : "📗 Excel   ") + f.getName() + "\n" + Fmt.dateTime(f.lastModified()) + "  •  " + Math.max(1, f.length() / 1024) + " KB\n(tap for options)");
                tv.setOnClickListener(v -> menu(v, f, pdf));
            }
            @Override public int getItemCount() { return shown.size(); }
        };
        rv.setAdapter(adapter);
        root.findViewById(R.id.generate).setOnClickListener(v -> generate());
        ((EditText) root.findViewById(R.id.search)).addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { query = s.toString().trim().toLowerCase(Locale.getDefault()); refresh(); }
        });
        root.findViewById(R.id.sort).setOnClickListener(v -> { newestFirst = !newestFirst; Ui.toast(requireContext(), newestFirst ? "Newest first" : "Oldest first"); refresh(); });
        refresh();
        if (getArguments() != null && getArguments().getBoolean("auto")) { getArguments().putBoolean("auto", false); root.post(this::generate); }
        return root;
    }

    @Override public void refresh() {
        if (root == null) return;
        File[] fs = dir().listFiles();
        shown.clear();
        if (fs != null) for (File f : fs) if (f.getName().toLowerCase(Locale.getDefault()).contains(query)) shown.add(f);
        Collections.sort(shown, (a, b) -> newestFirst ? Long.compare(b.lastModified(), a.lastModified()) : Long.compare(a.lastModified(), b.lastModified()));
        adapter.notifyDataSetChanged();
        TextView e = root.findViewById(R.id.empty);
        boolean any = fs != null && fs.length > 0;
        e.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        e.setText(any ? "No matching reports" : "No reports yet\nTap “Generate Report” above");
    }

    @Override public void onResume() { super.onResume(); refresh(); }

    private void generate() {
        List<Tx> all = Db.get(requireContext()).transactions(0);
        if (all.isEmpty()) { Ui.toast(requireContext(), "No transactions to export yet"); return; }
        MaterialDatePicker<androidx.core.util.Pair<Long, Long>> mp = MaterialDatePicker.Builder.dateRangePicker().setTitleText("Report period").build();
        mp.addOnPositiveButtonClickListener(sel -> {
            TimeZone z = TimeZone.getDefault();
            long from = Fmt.startOfDay(sel.first - z.getOffset(sel.first)), to = Fmt.addDays(Fmt.startOfDay(sel.second - z.getOffset(sel.second)), 1);
            List<Tx> in = new ArrayList<>();
            for (Tx t : all) if (t.date >= from && t.date < to) in.add(t);
            if (in.isEmpty()) { Ui.toast(requireContext(), "No transactions in that period"); return; }
            formatSheet(in, from, to - 1);
        });
        mp.show(getChildFragmentManager(), "period");
    }

    private void formatSheet(List<Tx> txs, long from, long to) {
        BottomSheetDialog d = new BottomSheetDialog(requireContext());
        android.widget.LinearLayout l = new android.widget.LinearLayout(requireContext());
        l.setOrientation(android.widget.LinearLayout.VERTICAL);
        int p = Ui.dp(requireContext(), 20); l.setPadding(p, p, p, p);
        TextView h = new TextView(requireContext()); h.setText("Export transactions\n" + txs.size() + " records"); h.setTextSize(18); h.setTypeface(null, android.graphics.Typeface.BOLD);
        l.addView(h);
        l.addView(opt("📕  PDF", "Formatted report with summary, ready to print or share", () -> { d.dismiss(); run(txs, from, to, true); }));
        l.addView(opt("📗  Excel", "Spreadsheet (.xlsx) with raw data you can filter and sum", () -> { d.dismiss(); run(txs, from, to, false); }));
        l.addView(opt("Cancel", "", d::dismiss));
        d.setContentView(l); d.show();
    }

    private TextView opt(String t, String sub, Runnable r) {
        TextView v = new TextView(requireContext()); v.setText(sub.isEmpty() ? t : t + "\n" + sub); v.setTextSize(16);
        v.setPadding(0, Ui.dp(requireContext(), 12), 0, Ui.dp(requireContext(), 12)); v.setOnClickListener(x -> r.run()); return v;
    }

    private void run(List<Tx> txs, long from, long to, boolean pdf) {
        ProgressDialog pd = new ProgressDialog(requireContext());
        pd.setMessage("Preparing " + (pdf ? "PDF" : "Excel") + "…"); pd.setCancelable(false); pd.show();
        File out = new File(dir(), "ExpenseFlow_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis()) + (pdf ? ".pdf" : ".xlsx"));
        new Thread(() -> {
            String err = null;
            try { if (pdf) Exporter.pdf(txs, from, to, out); else Exporter.xlsx(txs, out); } catch (Exception e) { err = e.getMessage(); }
            String fe = err;
            Ui.main().post(() -> {
                if (!isAdded()) return;
                pd.dismiss();
                if (fe != null) Ui.toast(requireContext(), "Export failed: " + fe); else { Ui.toast(requireContext(), "Report saved"); refresh(); }
            });
        }).start();
    }

    private static String mime(boolean pdf) { return pdf ? "application/pdf" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"; }

    private void menu(View v, File f, boolean pdf) {
        PopupMenu m = new PopupMenu(requireContext(), v);
        for (String s : new String[]{"Open", "Share", "Rename", "Delete"}) m.getMenu().add(s);
        m.setOnMenuItemClickListener(it -> {
            switch (it.getTitle().toString()) {
                case "Open": Ui.openFile(requireActivity(), f, mime(pdf)); break;
                case "Share": Ui.shareFile(requireActivity(), f, mime(pdf)); break;
                case "Rename": rename(f); break;
                default: new AlertDialog.Builder(requireContext()).setTitle("Delete report?").setMessage(f.getName())
                        .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> { f.delete(); refresh(); }).show();
            }
            return true;
        });
        m.show();
    }

    private void rename(File f) {
        String ext = f.getName().substring(f.getName().lastIndexOf('.'));
        EditText e = new EditText(requireContext()); e.setText(f.getName().replace(ext, ""));
        new AlertDialog.Builder(requireContext()).setTitle("Rename report").setView(e).setNegativeButton("Cancel", null)
                .setPositiveButton("Rename", (d, w) -> {
                    String n = e.getText().toString().trim().replaceAll("[\\\\/:*?\"<>|]", "_");
                    if (n.isEmpty()) return;
                    if (!f.renameTo(new File(f.getParentFile(), n + ext))) Ui.toast(requireContext(), "Couldn't rename");
                    refresh();
                }).show();
    }
}
