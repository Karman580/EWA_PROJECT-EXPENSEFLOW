package com.expenseflow.clone.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Db;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/** Hosts pushed screens: analytics, events list, event workspace, edit transaction. */
public class HostActivity extends AppCompatActivity {
    public static Intent intent(Context c, String mode, long eventId) {
        return new Intent(c, HostActivity.class).putExtra("mode", mode).putExtra("eventId", eventId);
    }

    private long eventId;
    private String showing;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_host);
        String mode = getIntent().getStringExtra("mode");
        eventId = getIntent().getLongExtra("eventId", 0);
        MaterialToolbar tb = findViewById(R.id.toolbar);
        tb.setNavigationOnClickListener(v -> finish());
        if (b != null) { showing = b.getString("showing"); return; }
        switch (mode) {
            case "analytics": tb.setTitle("Advanced Analytics"); put(AnalyticsFragment.make(0), "an"); break;
            case "events": tb.setTitle("Events"); put(new EventsFragment(), "ev"); break;
            case "edit": tb.setTitle("Edit Transaction");
                put(AddFragment.make(eventId, getIntent().getLongExtra("txId", 0)), "edit"); break;
            case "event": workspace(tb); break;
        }
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putString("showing", showing); }

    /** A self-contained sub-app with its own bottom nav, scoped to one event. */
    private void workspace(MaterialToolbar tb) {
        tb.setTitle(Db.get(this).eventName(eventId));
        tb.setBackgroundColor(0xFF0F7A4A); tb.setTitleTextColor(0xFFFFFFFF);
        tb.setNavigationIconTint(0xFFFFFFFF);
        android.view.MenuItem del = tb.getMenu().add("Delete event").setIcon(R.drawable.ic_delete);
        del.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        del.setOnMenuItemClickListener(m -> {
            new AlertDialog.Builder(this).setTitle("Delete event?")
                    .setMessage("Its transactions stay in your main history but are no longer grouped under this event.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete", (d, w) -> { Db.get(this).deleteEvent(eventId); finish(); }).show();
            return true;
        });
        tb.getMenu().getItem(0).getIcon().setTint(0xFFFFFFFF);
        BottomNavigationView nav = findViewById(R.id.bottom);
        nav.setVisibility(View.VISIBLE);
        nav.setOnItemSelectedListener(it -> {
            int id = it.getItemId();
            if (id == R.id.ev_tx) put(HistoryFragment.make(eventId), "tx");
            else if (id == R.id.ev_an) put(AnalyticsFragment.make(eventId), "an");
            else put(AddFragment.make(eventId, 0), "add");
            return true;
        });
        put(HistoryFragment.make(eventId), "tx");
    }

    private void put(Fragment f, String tag) {
        showing = tag;
        getSupportFragmentManager().beginTransaction().replace(R.id.container, f, tag).commit();
    }

    /** Embedded AddFragment in the event workspace: after saving, go to its Transactions tab. */
    public void afterSave() {
        BottomNavigationView nav = findViewById(R.id.bottom);
        if (nav.getVisibility() == View.VISIBLE) nav.setSelectedItemId(R.id.ev_tx); else finish();
    }
}
