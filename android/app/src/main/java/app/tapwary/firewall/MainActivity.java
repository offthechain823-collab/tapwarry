package app.tapwary.firewall;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            ScamList list = FirewallService.list(MainActivity.this);
            int count = list.count();
            String text = (FirewallService.running ? "ON" : "OFF")
                    + "\nLookups blocked: " + FirewallService.blockedCount.get()
                    + (FirewallService.blockedCount.get() == 0 ? "" : "\nBlocked recently:" + FirewallService.recentBlocks.text())
                    + "\n\n" + (count == 0 ? "Scam list: not downloaded yet"
                        : String.format("Scam list: %,d sites, dated %s", count, list.date()))
                    + (FirewallService.updating ? "\nDownloading the list..." : "")
                    + (FirewallService.listProblem.isEmpty() ? "" : "\n" + FirewallService.listProblem);
            status.setText(text);
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int gap = (int) (24 * getResources().getDisplayMetrics().density);
        page.setPadding(gap, gap * 3, gap, gap);
        status = text(page, 22);
        button(page, "Turn on", v -> turnOn());
        button(page, "Turn off", v -> startService(new Intent(this, FirewallService.class).setAction(FirewallService.STOP)));
        text(page, 18).setText("Test version. It blocks sites on the scam list while it is ON. It cannot catch "
                + "every scam.\n\nWait until the scam list shows a number. To check the list, open "
                + "https://tapwary-test.example: it should fail to load and show below under Blocked recently.\n\nIt turns itself back on after a restart unless you turned it off. "
                + "If a site you trust will not load, turn this off.");
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true); // keep clear of the status bar
        scroll.addView(page);
        setContentView(scroll);
    }

    private TextView text(LinearLayout page, int size) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        page.addView(t);
        return t;
    }

    private void button(LinearLayout page, String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(action);
        page.addView(b);
    }

    private void turnOn() {
        Intent ask = VpnService.prepare(this); // Android shows its own permission box the first time
        if (ask != null) startActivityForResult(ask, 1);
        else startForegroundService(new Intent(this, FirewallService.class));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == 1 && result == RESULT_OK) startForegroundService(new Intent(this, FirewallService.class));
    }

    @Override protected void onResume() { super.onResume(); handler.post(refresh); }

    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
}
