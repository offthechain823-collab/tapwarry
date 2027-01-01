package app.tapwary.firewall;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/** Reads and builds the few packet bytes the firewall needs. No Android code, so it can be tested anywhere. */
public final class Dns {
    private Dns() {}

    /** The name lookup inside an IPv4 UDP packet to port 53, or null if the packet is anything else. */
    public static byte[] query(byte[] p, int length) {
        if (length < 28 || (p[0] >> 4) != 4 || p[9] != 17) return null;
        int ip = (p[0] & 15) * 4;
        if (ip < 20 || length < ip + 8 || u16(p, ip + 2) != 53) return null;
        if ((u16(p, 6) & 0x3fff) != 0) return null; // fragments
        int udp = u16(p, ip + 4);
        if (udp < 8 + 12 || ip + udp > length) return null;
        return Arrays.copyOfRange(p, ip + 8, ip + udp);
    }

    /** The first name asked about, lower case, or null if unreadable. */
    public static String name(byte[] q) {
        if (q.length < 17 || u16(q, 4) < 1) return null;
        StringBuilder out = new StringBuilder();
        int i = 12;
        while (i < q.length) {
            int n = q[i++] & 255;
            if (n == 0) return out.length() == 0 || i + 4 > q.length ? null : out.toString().toLowerCase(Locale.ROOT);
            if (n > 63 || i + n > q.length || out.length() + n > 253) return null;
            if (out.length() > 0) out.append('.');
            for (int k = 0; k < n; k++) out.append((char) (q[i++] & 255));
        }
        return null;
    }

    /** True for a listed site or anything under it. */
    public static boolean blocked(String name, Set<String> list) {
        for (String d = name; d.indexOf('.') >= 0; d = d.substring(d.indexOf('.') + 1))
            if (list.contains(d)) return true;
        return false;
    }

    /** A "no such site" answer to the query. */
    public static byte[] refuse(byte[] q) {
        int i = 12;
        while (i < q.length && q[i] != 0) i += (q[i] & 255) + 1;
        byte[] a = Arrays.copyOf(q, i + 5);
        a[2] = (byte) (0x80 | (q[2] & 1)); // reply, same "recursion wanted" bit
        a[3] = (byte) 0x83;                // recursion available, name does not exist
        a[4] = 0; a[5] = 1;
        Arrays.fill(a, 6, 12, (byte) 0);
        return a;
    }

    /** Wraps an answer in a packet going back to whoever sent the request. */
    public static byte[] reply(byte[] request, byte[] answer) {
        int ip = (request[0] & 15) * 4;
        byte[] r = new byte[28 + answer.length];
        r[0] = 0x45;
        put16(r, 2, r.length);
        r[8] = 64;
        r[9] = 17;
        System.arraycopy(request, 16, r, 12, 4);
        System.arraycopy(request, 12, r, 16, 4);
        put16(r, 10, checksum(r, 20));
        put16(r, 20, u16(request, ip + 2));
        put16(r, 22, u16(request, ip));
        put16(r, 24, 8 + answer.length); // UDP checksum 0 is allowed over IPv4
        System.arraycopy(answer, 0, r, 28, answer.length);
        return r;
    }

    static int checksum(byte[] b, int length) {
        int sum = 0;
        for (int i = 0; i < length; i += 2) sum += u16(b, i);
        while ((sum >> 16) != 0) sum = (sum & 0xffff) + (sum >> 16);
        return ~sum & 0xffff;
    }

    static int u16(byte[] b, int i) { return ((b[i] & 255) << 8) | (b[i + 1] & 255); }

    static void put16(byte[] b, int i, int v) { b[i] = (byte) (v >> 8); b[i + 1] = (byte) v; }
}
