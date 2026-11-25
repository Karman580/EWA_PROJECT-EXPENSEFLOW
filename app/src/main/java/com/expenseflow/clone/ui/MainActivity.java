package com.expenseflow.clone.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.expenseflow.clone.R;
import com.expenseflow.clone.data.Db;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationView;

/** Five-tab shell (Home, History, Add, Reports, Backup) plus the navigation drawer. */
public class MainActivity extends AppCompatActivity {
    private BottomNavigationView bottom;
    private DrawerLayout drawer;
    private String current;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        drawer = findViewById(R.id.drawer);
        bottom = findViewById(R.id.bottom);
        bottom.setOnItemSelectedListener(it -> { show(it.getItemId(), false); return true; });
        ((NavigationView) findViewById(R.id.navView)).setNavigationItemSelectedListener(it -> {
            drawer.closeDrawers();
            int id = it.getItemId();
            if (id == R.id.d_analytics) startActivity(HostActivity.intent(this, "analytics", 0));
            else if (id == R.id.d_events) startActivity(HostActivity.intent(this, "events", 0));
            else if (id == R.id.d_reports) bottom.setSelectedItemId(R.id.nav_reports);
            else if (id == R.id.d_export) {
                if (Db.get(this).transactions(0).isEmpty()) Ui.toast(this, "No transactions to export yet");
                else show(R.id.nav_reports, true);
            } else if (id == R.id.d_about) new AlertDialog.Builder(this).setTitle("ExpenseFlow Clone")
                    .setMessage("Version 1.0\nA fully offline Java clone of ExpenseFlow. No accounts, no network.\nTrack. Compare. Save.")
                    .setPositiveButton("OK", null).show();
            return false;
        });
        if (b == null) show(R.id.nav_home, false);
    }

    public void openDrawer() { drawer.openDrawer(android.view.Gravity.START); }

    /** Called by AddFragment after saving: jump Home. */
    public void goHome() { bottom.setSelectedItemId(R.id.nav_home); }

    private void show(int id, boolean autoExport) {
        String tag = "t" + id;
        if (id == R.id.nav_reports && autoExport) { // fresh instance that starts the export flow
            Fragment old = getSupportFragmentManager().findFragmentByTag(tag);
            if (old != null) getSupportFragmentManager().beginTransaction().remove(old).commitNow();
        }
        FragmentTransaction t = getSupportFragmentManager().beginTransaction();
        if (current != null && getSupportFragmentManager().findFragmentByTag(current) != null)
            t.hide(getSupportFragmentManager().findFragmentByTag(current));
        Fragment f = getSupportFragmentManager().findFragmentByTag(tag);
        if (f == null) {
            f = id == R.id.nav_home ? new HomeFragment() : id == R.id.nav_history ? new HistoryFragment()
                    : id == R.id.nav_add ? new AddFragment() : id == R.id.nav_reports ? ReportsFragment.make(autoExport) : new BackupFragment();
            t.add(R.id.container, f, tag);
        } else {
            t.show(f);
            if (f instanceof Refreshable) ((Refreshable) f).refresh();
        }
        t.commitNow();
        current = tag;
        if (bottom.getSelectedItemId() != id) bottom.getMenu().findItem(id).setChecked(true);
    }
}
