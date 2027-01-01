package app.tapwary.firewall;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A local VPN that carries only name lookups. Sites on the scam list get "no such site"; everything else is passed
 * to the phone's usual name server. No other traffic enters it and nothing is logged.
 */
public class FirewallService extends VpnService {
    static final String STOP = "stop";
    // One harmless reserved site, always blocked, so you can check that blocking works.
    static final Set<String> BLOCKED = Collections.singleton("example.com");
    static final AtomicInteger blockedCount = new AtomicInteger();
    static volatile boolean running;
    static final Recent recentBlocks = new Recent();
    static volatile String listProblem = "";
    static volatile boolean updating;
    private static final String LIST = "https://offthechain823-collab.github.io/tapwarry/list/";
    private static ScamList shared;
    private ScheduledExecutorService daily;
    private volatile InetAddress upstream;
    private volatile long upstreamChecked;

    static synchronized ScamList list(Context context) {
        if (shared == null) shared = new ScamList(context.getApplicationContext().getFilesDir());
        return shared;
    }

    /** Whether the person left the firewall on, so a restart or update can bring it back. */
    static boolean wanted(Context context) {
        return context.getSharedPreferences("firewall", MODE_PRIVATE).getBoolean("on", false);
    }

    private void want(boolean on) {
        getSharedPreferences("firewall", MODE_PRIVATE).edit().putBoolean("on", on).apply();
    }

    private void showNotice() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(
                new NotificationChannel("on", "Firewall is on", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "on")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("Tapwary firewall is on")
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE))
                .build());
    }

    private ParcelFileDescriptor tunnel;
    private ExecutorService workers;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            want(false);
            close();
            stopSelf();
            return START_NOT_STICKY;
        }
        showNotice(); // without it Android stops a service started after a restart
        if (tunnel == null) open();
        return tunnel == null ? START_NOT_STICKY : START_STICKY;
    }

    private void open() {
        upstreamChecked = 0;
        try {
            tunnel = new Builder().setSession("Tapwary Firewall Test")
                    .addAddress("10.111.0.1", 32)
                    .addDnsServer("10.111.0.2")
                    .addRoute("10.111.0.2", 32)
                    .setBlocking(true)
                    .establish();
        } catch (Exception e) {
            tunnel = null;
        }
        if (tunnel == null) {
            close();
            stopSelf();
            return;
        }
        workers = new ThreadPoolExecutor(8, 8, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64),
                new ThreadPoolExecutor.DiscardOldestPolicy());
        running = true;
        want(true);
        final ParcelFileDescriptor fd = tunnel;
        final ExecutorService pool = workers;
        new Thread(() -> read(fd, pool), "tapwary-dns").start();
        ScamList list = list(this);
        daily = Executors.newSingleThreadScheduledExecutor();
        // Look hourly; download when the copy is a day old or missing.
        daily.scheduleWithFixedDelay(() -> {
            if (list.age() < TimeUnit.HOURS.toMillis(24)) return;
            updating = true;
            try {
                list.update(LIST);
                listProblem = "";
            } catch (IOException | RuntimeException e) {
                listProblem = "Could not update the list. Will try again within an hour.";
            } finally {
                updating = false;
            }
        }, 1, 3600, TimeUnit.SECONDS);
    }

    private void read(ParcelFileDescriptor fd, ExecutorService pool) {
        byte[] buffer = new byte[32767];
        try (FileInputStream in = new FileInputStream(fd.getFileDescriptor());
             FileOutputStream out = new FileOutputStream(fd.getFileDescriptor())) {
            while (running && fd == tunnel) {
                int n = in.read(buffer);
                if (n <= 0) continue;
                byte[] query = Dns.query(buffer, n);
                if (query == null) continue;
                String name = Dns.name(query);
                if (name == null) continue;
                byte[] request = Arrays.copyOf(buffer, n);
                if (Dns.blocked(name, BLOCKED) || list(this).contains(name)) {
                    blockedCount.incrementAndGet();
                    recentBlocks.add(name, SystemClock.elapsedRealtime());
                    write(out, Dns.reply(request, Dns.refuse(query)));
                } else {
                    InetAddress server = nameServer();
                    if (server != null) pool.execute(() -> forward(out, request, query, server));
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // The tunnel was closed.
        }
    }

    private void forward(FileOutputStream out, byte[] request, byte[] query, InetAddress upstream) {
        try (DatagramSocket socket = new DatagramSocket()) {
            if (!protect(socket)) return;
            socket.setSoTimeout(4000);
            socket.connect(upstream, 53);
            socket.send(new DatagramPacket(query, query.length));
            byte[] answer = new byte[4096];
            DatagramPacket packet = new DatagramPacket(answer, answer.length);
            socket.receive(packet);
            write(out, Dns.reply(request, Arrays.copyOf(answer, packet.getLength())));
        } catch (IOException ignored) {
            // The app that asked will simply try again.
        }
    }

    private static synchronized void write(FileOutputStream out, byte[] packet) {
        try { out.write(packet); } catch (IOException ignored) { }
    }

    /** The name server of the Wi-Fi or mobile network in use now; it changes when the phone switches. */
    private InetAddress nameServer() {
        long now = System.currentTimeMillis();
        if (upstream != null && now - upstreamChecked < 3000) return upstream;
        upstreamChecked = now;
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        InetAddress best = null;
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities can = manager.getNetworkCapabilities(network);
            LinkProperties link = manager.getLinkProperties(network);
            if (can == null || link == null || can.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    || !can.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue;
            for (InetAddress a : link.getDnsServers()) {
                if (a instanceof Inet4Address && (best == null || can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))) {
                    best = a;
                    break;
                }
            }
        }
        if (best == null)
            try { best = InetAddress.getByName("1.1.1.1"); } catch (IOException ignored) { }
        upstream = best;
        return best;
    }

    private void close() {
        running = false;
        if (daily != null) daily.shutdownNow();
        daily = null;
        if (workers != null) workers.shutdownNow();
        workers = null;
        try { if (tunnel != null) tunnel.close(); } catch (IOException ignored) { }
        tunnel = null;
    }

    @Override public void onRevoke() { want(false); close(); stopSelf(); }

    @Override public void onDestroy() { close(); super.onDestroy(); }
}
