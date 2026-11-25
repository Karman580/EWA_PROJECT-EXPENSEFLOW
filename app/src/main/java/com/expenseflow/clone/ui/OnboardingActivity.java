package com.expenseflow.clone.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.expenseflow.clone.R;

/** Three-step welcome shown on first launch only. */
public class OnboardingActivity extends AppCompatActivity {
    private static final String[][] PAGES = {
            {"👛", "Track every rupee", "Log expenses and income in seconds, with notes, receipts and voice dictation."},
            {"📊", "See where it goes", "Charts, history filters and period-vs-period analytics show your spending habits."},
            {"🔒", "Private by design", "Everything stays on this device. No accounts, no servers, no network."},
    };
    private int i;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Prefs.onboarded(this)) { go(); return; }
        setContentView(R.layout.activity_onboarding);
        findViewById(R.id.skip).setOnClickListener(v -> go());
        findViewById(R.id.next).setOnClickListener(v -> { if (i == PAGES.length - 1) go(); else { i++; show(); } });
        show();
    }

    private void show() {
        ((TextView) findViewById(R.id.emoji)).setText(PAGES[i][0]);
        ((TextView) findViewById(R.id.title)).setText(PAGES[i][1]);
        ((TextView) findViewById(R.id.body)).setText(PAGES[i][2]);
        StringBuilder d = new StringBuilder();
        for (int k = 0; k < PAGES.length; k++) d.append(k == i ? "●" : "○").append(' ');
        ((TextView) findViewById(R.id.dots)).setText(d.toString().trim());
        ((Button) findViewById(R.id.next)).setText(i == PAGES.length - 1 ? "Get Started" : "Next");
    }

    private void go() {
        Prefs.setOnboarded(this);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
