package com.expenseflow.clone.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.expenseflow.clone.data.Db;
import com.expenseflow.clone.data.Fmt;
import com.expenseflow.clone.data.Tx;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;

/** Shared UI helpers: the transaction actions sheet, receipt viewer, dp. */
public final class Ui {
    private Ui() {}

    public static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    public static File receiptFile(Context c, String name) { return new File(new File(c.getFilesDir(), "receipts"), name); }

    /** Tap on any transaction: View Receipt / Modify / Delete (with undo). */
    public static void txActions(Activity a, Tx t, View snackAnchor, Runnable refresh) {
        BottomSheetDialog d = new BottomSheetDialog(a);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(a, 20), dp(a, 20), dp(a, 20), dp(a, 12));
        TextView h = new TextView(a);
        h.setText(t.category + "   " + (t.expense ? "-" : "+") + Fmt.money(t.amount, t.currency));
        h.setTextSize(18); h.setTypeface(null, android.graphics.Typeface.BOLD);
        h.setTextColor(t.expense ? 0xFFA33F22 : 0xFF0F7A4A);
        root.addView(h);
        if (!t.note.isEmpty()) {
            TextView n = new TextView(a); n.setText(t.note); n.setTextColor(0xFF6B736D); n.setPadding(0, dp(a, 4), 0, 0);
            root.addView(n);
        }
        if (t.receipt != null) root.addView(row(a, "🧾  View Receipt", 0xFF201E1D, () -> { d.dismiss(); viewReceipt(a, t.receipt); }));
        root.addView(row(a, "✏️  Modify", 0xFF201E1D, () -> {
            d.dismiss();
            a.startActivity(HostActivity.intent(a, "edit", t.eventId).putExtra("txId", t.id));
        }));
        root.addView(row(a, "🗑  Delete", 0xFFA33F22, () -> {
            d.dismiss();
            Db.get(a).delete(t.id);
            refresh.run();
            // Undo window: the receipt file is only removed once the snackbar closes without Undo.
            Snackbar sb = Snackbar.make(snackAnchor, "Transaction deleted", 4000);
            boolean[] undone = {false};
            sb.setAction("UNDO", v -> { undone[0] = true; Db.get(a).restore(t); refresh.run(); });
            sb.addCallback(new Snackbar.Callback() {
                @Override public void onDismissed(Snackbar s, int ev) {
                    if (!undone[0] && t.receipt != null) receiptFile(a, t.receipt).delete();
                }
            });
            sb.show();
        }));
        root.addView(row(a, "Cancel", 0xFF6B736D, d::dismiss));
        d.setContentView(root);
        d.show();
    }

    private static TextView row(Context c, String text, int color, Runnable r) {
        TextView v = new TextView(c);
        v.setText(text); v.setTextSize(16); v.setTextColor(color);
        v.setPadding(0, dp(c, 14), 0, dp(c, 14));
        v.setOnClickListener(x -> r.run());
        return v;
    }

    public static void viewReceipt(Activity a, String name) {
        File f = receiptFile(a, name);
        AlertDialog.Builder b = new AlertDialog.Builder(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        if (!f.exists()) { toast(a, "Receipt image not found"); return; }
        ImageView iv = new ImageView(a);
        iv.setBackgroundColor(Color.BLACK);
        iv.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath()));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        AlertDialog dlg = b.setView(iv).create();
        iv.setOnClickListener(v -> dlg.dismiss());
        dlg.show();
    }

    public static void toast(Context c, String m) { android.widget.Toast.makeText(c, m, android.widget.Toast.LENGTH_SHORT).show(); }

    public static void openFile(Activity a, File f, String mime) {
        Uri u = androidx.core.content.FileProvider.getUriForFile(a, "com.expenseflow.clone.files", f);
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { a.startActivity(i); } catch (Exception e) { toast(a, "No app found to open this file"); }
    }

    public static void shareFile(Activity a, File f, String mime) {
        Uri u = androidx.core.content.FileProvider.getUriForFile(a, "com.expenseflow.clone.files", f);
        Intent i = new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(i, "Share"));
    }

    public static Handler main() { return new Handler(Looper.getMainLooper()); }
}
