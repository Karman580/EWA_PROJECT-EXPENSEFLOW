package com.expenseflow.clone.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Db;
import com.expenseflow.clone.data.Ev;
import com.expenseflow.clone.data.Fmt;
import com.expenseflow.clone.data.Tx;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Offline backup (single JSON file incl. receipts) and restore. */
public class BackupFragment extends Fragment implements Refreshable {
    private View root;
    private ActivityResultLauncher<String> create;
    private ActivityResultLauncher<String[]> open;

    @Override public void onCreate(@Nullable Bundle b) {
        super.onCreate(b);
        create = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), this::writeBackup);
        open = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::confirmRestore);
    }

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle b) {
        root = i.inflate(R.layout.fragment_backup, c, false);
        root.findViewById(R.id.export).setOnClickListener(v -> create.launch("expenseflow_backup_" + new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(System.currentTimeMillis()) + ".json"));
        root.findViewById(R.id.restore).setOnClickListener(v -> open.launch(new String[]{"application/json", "*/*"}));
        refresh();
        return root;
    }

    @Override public void refresh() {
        if (root == null) return;
        long t = Prefs.lastBackup(requireContext());
        ((TextView) root.findViewById(R.id.status)).setText(t == 0 ? "No backup yet" : "Backed up");
        ((TextView) root.findViewById(R.id.last)).setText(t == 0 ? "Export a file to keep your data safe" : Fmt.dateTime(t));
    }

    private void busy(boolean on) {
        root.findViewById(R.id.export).setEnabled(!on); root.findViewById(R.id.restore).setEnabled(!on);
        root.findViewById(R.id.export).setAlpha(on ? .4f : 1); root.findViewById(R.id.restore).setAlpha(on ? .4f : 1);
    }

    private void writeBackup(Uri uri) {
        if (uri == null) return;
        busy(true);
        new Thread(() -> {
            String err = null;
            try {
                Db db = Db.get(requireContext());
                JSONObject o = new JSONObject(); o.put("version", 1);
                JSONArray ta = new JSONArray();
                for (Tx t : db.transactions(0)) {
                    JSONObject j = new JSONObject();
                    j.put("id", t.id).put("amount", t.amount).put("category", t.category).put("expense", t.expense).put("date", t.date)
                            .put("note", t.note).put("eventId", t.eventId).put("currency", t.currency);
                    if (t.receipt != null) {
                        File f = Ui.receiptFile(requireContext(), t.receipt);
                        if (f.exists()) j.put("receiptName", t.receipt).put("receiptData", Base64.encodeToString(Files.readAllBytes(f.toPath()), Base64.NO_WRAP));
                    }
                    ta.put(j);
                }
                o.put("transactions", ta);
                JSONArray ea = new JSONArray();
                for (Ev e : db.events()) ea.put(new JSONObject().put("id", e.id).put("name", e.name).put("createdAt", e.createdAt));
                o.put("events", ea);
                o.put("categories", new JSONArray(db.customCategories()));
                try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) { os.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            } catch (Exception e) { err = e.getMessage(); }
            String fe = err;
            Ui.main().post(() -> {
                if (!isAdded()) return;
                busy(false);
                if (fe == null) { Prefs.setLastBackup(requireContext(), System.currentTimeMillis()); refresh(); Ui.toast(requireContext(), "Backup saved"); }
                else Ui.toast(requireContext(), "Backup failed: " + fe);
            });
        }).start();
    }

    private void confirmRestore(Uri uri) {
        if (uri == null) return;
        new AlertDialog.Builder(requireContext()).setTitle("Restore backup?")
                .setMessage("All current transactions and receipts will be replaced with the contents of this file. This cannot be undone.")
                .setNegativeButton("Cancel", null).setPositiveButton("Restore", (d, w) -> restore(uri)).show();
    }

    private void restore(Uri uri) {
        busy(true);
        new Thread(() -> {
            String err = null;
            try {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try (InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
                    byte[] buf = new byte[8192]; int n; while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                }
                JSONObject o = new JSONObject(bo.toString("UTF-8"));
                JSONArray ta = o.getJSONArray("transactions");
                List<Tx> txs = new ArrayList<>(); List<Ev> evs = new ArrayList<>(); List<String> cats = new ArrayList<>();
                File rdir = new File(requireContext().getFilesDir(), "receipts"); rdir.mkdirs();
                for (File f : rdir.listFiles()) f.delete();
                for (int i = 0; i < ta.length(); i++) {
                    JSONObject j = ta.getJSONObject(i); Tx t = new Tx();
                    t.id = j.getLong("id"); t.amount = j.getDouble("amount"); t.category = j.getString("category"); t.expense = j.getBoolean("expense");
                    t.date = j.getLong("date"); t.note = j.optString("note", ""); t.eventId = j.optLong("eventId", 0); t.currency = j.optString("currency", "INR");
                    if (j.has("receiptData")) {
                        t.receipt = new File(j.getString("receiptName")).getName(); // strip any path: no traversal
                        Files.write(new File(rdir, t.receipt).toPath(), Base64.decode(j.getString("receiptData"), Base64.DEFAULT));
                    }
                    txs.add(t);
                }
                JSONArray ea = o.optJSONArray("events");
                if (ea != null) for (int i = 0; i < ea.length(); i++) {
                    JSONObject j = ea.getJSONObject(i); Ev e = new Ev(); e.id = j.getLong("id"); e.name = j.getString("name"); e.createdAt = j.optLong("createdAt"); evs.add(e);
                }
                JSONArray ca = o.optJSONArray("categories");
                if (ca != null) for (int i = 0; i < ca.length(); i++) cats.add(ca.getString(i));
                Db.get(requireContext()).replaceAll(txs, evs, cats);
            } catch (Exception e) { err = "not a valid ExpenseFlow backup"; }
            String fe = err;
            Ui.main().post(() -> {
                if (!isAdded()) return;
                busy(false);
                Ui.toast(requireContext(), fe == null ? "Backup restored" : "Restore failed: " + fe);
            });
        }).start();
    }
}
