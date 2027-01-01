import app.tapwary.firewall.Dns;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

public class DnsTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    static byte[] ask(String name) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.writeBytes(new byte[] {0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0});
        for (String label : name.split("\\.")) { o.write(label.length()); o.writeBytes(label.getBytes()); }
        o.writeBytes(new byte[] {0, 0, 1, 0, 1});
        return o.toByteArray();
    }

    static byte[] packet(byte[] dns) {
        byte[] p = new byte[28 + dns.length];
        p[0] = 0x45; p[3] = (byte) p.length; p[9] = 17;
        System.arraycopy(new byte[] {10, 111, 0, 1, 10, 111, 0, 2}, 0, p, 12, 8);
        p[20] = (byte) 0xC0; p[23] = 53; p[25] = (byte) (8 + dns.length);
        System.arraycopy(dns, 0, p, 28, dns.length);
        return p;
    }

    public static void main(String[] args) {
        byte[] q = ask("WWW.Example.com"), p = packet(q);
        check(Arrays.equals(Dns.query(p, p.length), q), "query");
        check("www.example.com".equals(Dns.name(q)), "name");
        check(Dns.blocked("www.example.com", Collections.singleton("example.com")), "subdomain");
        check(!Dns.blocked("notexample.com", Collections.singleton("example.com")), "lookalike");
        byte[] a = Dns.refuse(q);
        check(a[0] == 0x12 && a[1] == 0x34 && (a[3] & 15) == 3 && (a[2] & 0x80) != 0, "refusal");
        byte[] r = Dns.reply(p, a);
        check(r[15] == 2 && r[19] == 1 && r[21] == 53 && (r[22] & 255) == 0xC0, "reply direction");
        int sum = 0;
        for (int i = 0; i < 20; i += 2) sum += ((r[i] & 255) << 8) | (r[i + 1] & 255);
        check((sum & 0xffff) + (sum >> 16) == 0xffff, "checksum");
        Random random = new Random(1);
        for (int i = 0; i < 200000; i++) { // junk must never crash it
            byte[] junk = i % 2 == 0 ? new byte[random.nextInt(80)] : p.clone();
            if (i % 2 == 0) random.nextBytes(junk);
            else junk[random.nextInt(junk.length)] = (byte) random.nextInt();
            byte[] found = Dns.query(junk, junk.length);
            if (found != null && Dns.name(found) != null) Dns.reply(junk, Dns.refuse(found));
        }
        System.out.println("dns tests passed");
    }
}
