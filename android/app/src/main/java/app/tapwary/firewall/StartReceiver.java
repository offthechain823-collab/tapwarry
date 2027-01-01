package app.tapwary.firewall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;

/** Turns the firewall back on after a restart or an app update, only if it was left on. */
public class StartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        // prepare() is null only while this app still has permission to be the VPN.
        if (FirewallService.wanted(context) && VpnService.prepare(context) == null)
            context.startForegroundService(new Intent(context, FirewallService.class));
    }
}
