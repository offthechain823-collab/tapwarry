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
            status.setText((FirewallService.running ? "ON" : "OFF")
                    + "\nLookups blocked: " + FirewallService.blockedCount.get());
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
        status = text(page, 28);
        button(page, "Turn on", v -> turnOn());
        button(page, "Turn off", v -> startService(new Intent(this, FirewallService.class).setAction(FirewallService.STOP)));
        text(page, 18).setText("Test version. It blocks only example.com, a harmless test site. "
                + "It does NOT protect you from scams yet.\n\nTo test: turn it on, then open example.com "
                + "in your browser. The page should fail to load and the count should go up.");
        ScrollView scroll = new ScrollView(this);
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
        else startService(new Intent(this, FirewallService.class));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == 1 && result == RESULT_OK) startService(new Intent(this, FirewallService.class));
    }

    @Override protected void onResume() { super.onResume(); handler.post(refresh); }

    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
}
