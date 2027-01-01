package app.tapwary.firewall;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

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
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A local VPN that carries only name lookups. Listed sites get "no such site"; everything else is passed
 * to the phone's usual name server. No other traffic enters it and nothing is logged.
 */
public class FirewallService extends VpnService {
    static final String STOP = "stop";
    // Test version: one harmless reserved site. The real scam list comes after this works.
    static final Set<String> BLOCKED = Collections.singleton("example.com");
    static final AtomicInteger blockedCount = new AtomicInteger();
    static volatile boolean running;

    private ParcelFileDescriptor tunnel;
    private ExecutorService workers;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            close();
            stopSelf();
        } else if (tunnel == null) {
            open();
        }
        return START_NOT_STICKY;
    }

    private void open() {
        InetAddress upstream = usualNameServer(); // read before the VPN becomes the active network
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
        if (tunnel == null || upstream == null) {
            close();
            stopSelf();
            return;
        }
        workers = new ThreadPoolExecutor(8, 8, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64),
                new ThreadPoolExecutor.DiscardOldestPolicy());
        running = true;
        final ParcelFileDescriptor fd = tunnel;
        final ExecutorService pool = workers;
        new Thread(() -> read(fd, pool, upstream), "tapwary-dns").start();
    }

    private void read(ParcelFileDescriptor fd, ExecutorService pool, InetAddress upstream) {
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
                if (Dns.blocked(name, BLOCKED)) {
                    blockedCount.incrementAndGet();
                    write(out, Dns.reply(request, Dns.refuse(query)));
                } else {
                    pool.execute(() -> forward(out, request, query, upstream));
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

    private InetAddress usualNameServer() {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        Network network = manager.getActiveNetwork();
        LinkProperties link = network == null ? null : manager.getLinkProperties(network);
        if (link != null)
            for (InetAddress a : link.getDnsServers())
                if (a instanceof Inet4Address) return a;
        try { return InetAddress.getByName("1.1.1.1"); } catch (IOException e) { return null; }
    }

    private void close() {
        running = false;
        if (workers != null) workers.shutdownNow();
        workers = null;
        try { if (tunnel != null) tunnel.close(); } catch (IOException ignored) { }
        tunnel = null;
    }

    @Override public void onRevoke() { close(); stopSelf(); }

    @Override public void onDestroy() { close(); super.onDestroy(); }
}
