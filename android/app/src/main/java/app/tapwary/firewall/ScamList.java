package app.tapwary.firewall;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The same list the web page uses: 256 small files, one per group of addresses. It is kept on the phone,
 * so looking a site up sends nothing anywhere. No Android code, so it can be tested anywhere.
 */
public final class ScamList {
    /** A made-up address (.example never exists), added to the phone's copy to prove list blocking works. */
    static final String TEST = "tapwary-test.example";
    private final File folder;
    private final Map<String, Set<String>> recent = new LinkedHashMap<String, Set<String>>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Set<String>> e) { return size() > 48; }
    };

    public ScamList(File folder) { this.folder = folder; }

    static String bucket(String host) {
        int h = (int) 2166136261L;
        for (byte b : host.getBytes(StandardCharsets.UTF_8)) h = (h ^ (b & 255)) * 16777619;
        return String.format("%02x", h & 255);
    }

    private File current() { return new File(folder, "list"); }

    /** True if the name, or a site above it, is on the list. */
    public synchronized boolean contains(String name) {
        for (String d = name.startsWith("www.") ? name.substring(4) : name; d.indexOf('.') >= 0;
             d = d.substring(d.indexOf('.') + 1)) {
            String b = bucket(d);
            Set<String> group = recent.get(b);
            if (group == null) {
                try {
                    group = new HashSet<>(Files.readAllLines(new File(current(), b + ".txt").toPath()));
                } catch (IOException e) {
                    continue; // no list yet
                }
                recent.put(b, group);
            }
            if (group.contains(d)) return true;
        }
        return false;
    }

    private static int number(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(\\d+)").matcher(json);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private String meta() {
        try { return new String(Files.readAllBytes(new File(current(), "meta.json").toPath()), StandardCharsets.UTF_8); }
        catch (IOException e) { return ""; }
    }

    public int count() { return Math.max(0, number(meta(), "count")); }

    public String date() {
        Matcher m = Pattern.compile("\"updated\"\\s*:\\s*\"([0-9-]+)\"").matcher(meta());
        return m.find() ? m.group(1) : "never";
    }

    /** Milliseconds since the list was last fetched. */
    public long age() {
        File f = new File(current(), "meta.json");
        return f.exists() ? System.currentTimeMillis() - f.lastModified() : Long.MAX_VALUE;
    }

    private static byte[] fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        try {
            if (c.getResponseCode() != 200) throw new IOException("server said " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] part = new byte[8192];
                for (int n; (n = in.read(part)) > 0; ) {
                    out.write(part, 0, n);
                    if (out.size() > 5_000_000) throw new IOException("file too big");
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    /** Downloads a complete new copy. If anything is missing or short, the old copy stays. */
    public void update(String base) throws IOException {
        File next = new File(folder, "next"), old = new File(folder, "old");
        delete(next);
        delete(old);
        if (!next.mkdirs()) throw new IOException("cannot save");
        byte[] meta = fetch(base + "meta.json");
        int expected = number(new String(meta, StandardCharsets.UTF_8), "count"), found = 0;
        for (int i = 0; i < 256; i++) {
            String name = String.format("%02x.txt", i);
            byte[] data = fetch(base + name);
            for (String line : new String(data, StandardCharsets.UTF_8).split("\n"))
                if (!line.isEmpty()) found++;
            Files.write(new File(next, name).toPath(), data);
        }
        if (expected < 1000 || found != expected) throw new IOException("list was incomplete");
        Files.write(new File(next, bucket(TEST) + ".txt").toPath(), ("\n" + TEST + "\n").getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.APPEND);
        Files.write(new File(next, "meta.json").toPath(), meta);
        synchronized (this) {
            if (current().exists() && !current().renameTo(old)) throw new IOException("cannot replace");
            if (!next.renameTo(current())) {
                old.renameTo(current());
                throw new IOException("cannot replace");
            }
            recent.clear();
        }
        delete(old);
    }

    private static void delete(File f) {
        File[] inside = f.listFiles();
        if (inside != null) for (File child : inside) delete(child);
        f.delete();
    }
}
