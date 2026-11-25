package com.expenseflow.clone.ui;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Cats;
import com.expenseflow.clone.data.Db;
import com.expenseflow.clone.data.Ev;
import com.expenseflow.clone.data.Fmt;
import com.expenseflow.clone.data.Tx;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Add / Edit / embedded-in-event transaction form. */
public class AddFragment extends Fragment implements Refreshable {
    public static AddFragment make(long eventId, long txId) {
        AddFragment f = new AddFragment(); Bundle b = new Bundle();
        b.putLong("eventId", eventId); b.putLong("txId", txId); f.setArguments(b); return f;
    }

    private View root;
    private Tx tx = new Tx();
    private boolean embedded; // inside an event workspace (no title)
    private String selCat;
    private File camFile;
    private ActivityResultLauncher<Intent> pickImage, speech;
    private ActivityResultLauncher<Uri> takePhoto;
    private long eventChoice;
    private boolean saving;

    @Override public void onCreate(@Nullable Bundle b) {
        super.onCreate(b);
        pickImage = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            if (r.getResultCode() == android.app.Activity.RESULT_OK && r.getData() != null && r.getData().getData() != null) importReceipt(r.getData().getData());
        });
        takePhoto = registerForActivityResult(new ActivityResultContracts.TakePicture(), ok -> {
            if (ok && camFile != null) importReceipt(Uri.fromFile(camFile));
        });
        speech = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            if (r.getResultCode() == android.app.Activity.RESULT_OK && r.getData() != null) {
                ArrayList<String> res = r.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (res != null && !res.isEmpty()) {
                    EditText n = root.findViewById(R.id.note);
                    String cur = n.getText().toString().trim();
                    n.setText(cur.isEmpty() ? res.get(0) : cur + " " + res.get(0));
                }
            }
        });
    }

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle b) {
        root = i.inflate(R.layout.fragment_add, c, false);
        long eventId = getArguments() == null ? 0 : getArguments().getLong("eventId");
        long txId = getArguments() == null ? 0 : getArguments().getLong("txId");
        embedded = eventId > 0 || txId > 0;
        if (embedded) root.findViewById(R.id.title).setVisibility(View.GONE);
        if (txId > 0) { for (Tx t : Db.get(requireContext()).transactions(0)) if (t.id == txId) tx = t; }
        else { tx.eventId = eventId; tx.date = System.currentTimeMillis(); tx.currency = Prefs.currency(requireContext()); }
        eventChoice = tx.eventId;
        selCat = tx.id > 0 ? tx.category : null;
        ((EditText) root.findViewById(R.id.note)).setText(tx.note);
        if (tx.id > 0) ((EditText) root.findViewById(R.id.amount)).setText(trim(tx.amount));

        root.findViewById(R.id.tExpense).setOnClickListener(v -> { tx.expense = true; selCat = null; paint(); });
        root.findViewById(R.id.tIncome).setOnClickListener(v -> { tx.expense = false; selCat = "Income"; paint(); });
        root.findViewById(R.id.currency).setOnClickListener(v -> new AlertDialog.Builder(requireContext()).setTitle("Currency for this transaction")
                .setItems(currencyLabels(), (d, w) -> { tx.currency = Fmt.CODES[w]; Prefs.setCurrency(requireContext(), tx.currency); paint(); }).show());
        root.findViewById(R.id.dateBtn).setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance(); cal.setTimeInMillis(tx.date);
            new DatePickerDialog(requireContext(), (dp, y, m, d) -> { cal.set(y, m, d); tx.date = cal.getTimeInMillis(); paint(); },
                    cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });
        root.findViewById(R.id.timeBtn).setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance(); cal.setTimeInMillis(tx.date);
            new TimePickerDialog(requireContext(), (tp, h, m) -> { cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, m); tx.date = cal.getTimeInMillis(); paint(); },
                    cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show();
        });
        Button ev = root.findViewById(R.id.eventBtn);
        ev.setVisibility(embedded && txId == 0 ? View.GONE : View.VISIBLE);
        ev.setOnClickListener(v -> chooseEvent());
        root.findViewById(R.id.mic).setOnClickListener(v -> dictate());
        root.findViewById(R.id.attach).setOnClickListener(v -> new AlertDialog.Builder(requireContext()).setItems(new String[]{"Take Photo", "Choose from Gallery", "Cancel"}, (d, w) -> {
            if (w == 0) takePhotoNow();
            else if (w == 1) pickImage.launch(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"));
        }).show());
        root.findViewById(R.id.removeReceipt).setOnClickListener(v -> { tx.receipt = null; paint(); });
        root.findViewById(R.id.save).setOnClickListener(v -> save());
        if (tx.id > 0) ((Button) root.findViewById(R.id.save)).setText("Update Transaction");
        paint();
        return root;
    }

    @Override public void refresh() { if (root != null) paint(); }

    @Override public void onHiddenChanged(boolean hidden) { super.onHiddenChanged(hidden); }

    private String[] currencyLabels() {
        String[] s = new String[Fmt.CODES.length];
        for (int i = 0; i < s.length; i++) s[i] = Fmt.CODES[i] + "  " + Fmt.SYMBOLS[i];
        return s;
    }

    private static String trim(double v) { return v == Math.floor(v) ? String.format(Locale.US, "%.0f", v) : String.valueOf(v); }

    /** Repaint everything driven by state: accent colour, chips, buttons, receipt. */
    private void paint() {
        int accent = tx.expense ? 0xFFA33F22 : 0xFF0F7A4A;
        TextView te = root.findViewById(R.id.tExpense), ti = root.findViewById(R.id.tIncome);
        style(te, tx.expense, 0xFFA33F22); style(ti, !tx.expense, 0xFF0F7A4A);
        TextView cur = root.findViewById(R.id.currency);
        cur.setText(Fmt.symbol(tx.currency)); cur.setTextColor(accent);
        ((EditText) root.findViewById(R.id.amount)).setTextColor(accent);
        ((Button) root.findViewById(R.id.dateBtn)).setText("📅 " + Fmt.date(tx.date));
        ((Button) root.findViewById(R.id.timeBtn)).setText("🕒 " + Fmt.time(tx.date));
        ((Button) root.findViewById(R.id.eventBtn)).setText("Event: " + (eventChoice > 0 ? Db.get(requireContext()).eventName(eventChoice) : "none"));
        chips();
        ImageView th = root.findViewById(R.id.thumb);
        boolean has = tx.receipt != null && Ui.receiptFile(requireContext(), tx.receipt).exists();
        th.setVisibility(has ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.removeReceipt).setVisibility(has ? View.VISIBLE : View.GONE);
        if (has) { th.setImageBitmap(BitmapFactory.decodeFile(Ui.receiptFile(requireContext(), tx.receipt).getAbsolutePath(), thumbOpts()));
            th.setOnClickListener(v -> Ui.viewReceipt(requireActivity(), tx.receipt)); }
    }

    private static BitmapFactory.Options thumbOpts() { BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 8; return o; }

    private void style(TextView v, boolean on, int color) {
        v.setTextColor(on ? 0xFFFFFFFF : 0xFF6B736D);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(Ui.dp(requireContext(), 20)); g.setColor(on ? color : 0x00000000);
        v.setBackground(g);
    }

    private void chips() {
        ChipGroup g = root.findViewById(R.id.cats);
        g.removeAllViews();
        List<String> names = new ArrayList<>();
        if (tx.expense) {
            for (int i = 0; i < Cats.BUILTIN.length - 1; i++) names.add(Cats.BUILTIN[i]);
            for (String n : Db.get(requireContext()).customCategories()) if (!names.contains(n)) names.add(n);
            if (selCat != null && !names.contains(selCat) && !selCat.equals("Others")) names.add(selCat); // category of an edited old tx
        } else names.add("Income");
        for (String n : names) {
            Chip c = new Chip(requireContext());
            c.setText(Cats.emoji(n) + " " + n); c.setCheckable(true); c.setChecked(n.equals(selCat));
            c.setChipBackgroundColor(android.content.res.ColorStateList.valueOf(n.equals(selCat) ? Cats.tint(n) | 0x40000000 : 0xFFFFFFFF));
            c.setOnClickListener(v -> { selCat = n; chips(); });
            if (tx.expense && !java.util.Arrays.asList(Cats.BUILTIN).contains(n)) c.setOnLongClickListener(v -> {
                new AlertDialog.Builder(requireContext()).setTitle("Delete category?")
                        .setMessage("Remove " + n + " from your categories? Existing transactions keep it.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (d, w) -> { Db.get(requireContext()).deleteCategory(n); if (n.equals(selCat)) selCat = null; chips(); }).show();
                return true;
            });
            g.addView(c);
        }
        if (tx.expense) {
            Chip nc = new Chip(requireContext()); nc.setText("＋ New Category");
            nc.setOnClickListener(v -> newCategory());
            g.addView(nc);
        }
    }

    private void newCategory() {
        EditText e = new EditText(requireContext()); e.setHint("New category name (optional)");
        e.setPadding(Ui.dp(requireContext(), 24), Ui.dp(requireContext(), 16), Ui.dp(requireContext(), 24), Ui.dp(requireContext(), 8));
        new AlertDialog.Builder(requireContext()).setTitle("New Category").setView(e).setNegativeButton("Cancel", null)
                .setPositiveButton("Add", (d, w) -> {
                    String n = e.getText().toString().trim();
                    if (n.isEmpty()) return;
                    Db.get(requireContext()).addCategory(n); selCat = n; chips();
                }).show();
        e.requestFocus();
    }

    private void chooseEvent() {
        List<Ev> evs = Db.get(requireContext()).events();
        String[] n = new String[evs.size() + 1]; n[0] = "No event";
        for (int i = 0; i < evs.size(); i++) n[i + 1] = evs.get(i).name;
        new AlertDialog.Builder(requireContext()).setTitle("Event").setItems(n, (d, w) -> { eventChoice = w == 0 ? 0 : evs.get(w - 1).id; paint(); }).show();
    }

    private void dictate() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say your note");
        try { speech.launch(i); } catch (Exception e) { Ui.toast(requireContext(), "Voice dictation isn't available on this device"); }
    }

    private void takePhotoNow() {
        try {
            File dir = new File(requireContext().getFilesDir(), "tmp"); dir.mkdirs();
            camFile = new File(dir, "cam_" + System.currentTimeMillis() + ".jpg");
            takePhoto.launch(FileProvider.getUriForFile(requireContext(), "com.expenseflow.clone.files", camFile));
        } catch (Exception e) { Ui.toast(requireContext(), "Camera unavailable"); }
    }

    /** Copy the picked/captured image into app storage and attach it. */
    private void importReceipt(Uri src) {
        try (InputStream in = requireContext().getContentResolver().openInputStream(src)) {
            File dir = new File(requireContext().getFilesDir(), "receipts"); dir.mkdirs();
            String name = "receipt_" + System.currentTimeMillis() + ".jpg";
            try (OutputStream out = new java.io.FileOutputStream(new File(dir, name))) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            tx.receipt = name; paint();
        } catch (Exception e) { Ui.toast(requireContext(), "Couldn't attach that image"); }
    }

    private void save() {
        if (saving) return; // guard double tap
        double amt;
        try { amt = Double.parseDouble(((EditText) root.findViewById(R.id.amount)).getText().toString().trim()); } catch (Exception e) { amt = 0; }
        if (amt <= 0) { snack("Please enter an amount greater than 0"); return; }
        if (selCat == null) { snack("Please select a category"); return; }
        saving = true;
        tx.amount = amt; tx.category = selCat; tx.note = ((EditText) root.findViewById(R.id.note)).getText().toString().trim();
        tx.eventId = eventChoice;
        boolean editing = tx.id > 0;
        Db.get(requireContext()).save(tx);
        saving = false;
        Ui.toast(requireContext(), editing ? "Transaction updated" : "Transaction saved successfully!");
        if (editing) { requireActivity().finish(); return; }
        tx = new Tx(); tx.date = System.currentTimeMillis(); tx.currency = Prefs.currency(requireContext());
        tx.eventId = getArguments() == null ? 0 : getArguments().getLong("eventId");
        eventChoice = tx.eventId; selCat = null;
        ((EditText) root.findViewById(R.id.amount)).setText(""); ((EditText) root.findViewById(R.id.note)).setText("");
        paint();
        if (requireActivity() instanceof MainActivity) ((MainActivity) requireActivity()).goHome();
        else if (requireActivity() instanceof HostActivity) ((HostActivity) requireActivity()).afterSave();
    }

    private void snack(String m) { Snackbar.make(root, m, Snackbar.LENGTH_SHORT).show(); }
}
