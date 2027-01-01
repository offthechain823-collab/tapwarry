package app.tapwary.firewall;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Blocked sites, each listed once, newest last. Kept only in memory. A browser asks many times for one visit, so
 * lookups less than a minute apart count as one try. Five tries within ten minutes means something keeps trying.
 */
public final class Recent {
    private static final long SAME_TRY = 60_000, WINDOW = 600_000;
    private static final int TRIES = 5, KEEP = 100;

    private static final class Site { long last; final ArrayDeque<Long> tries = new ArrayDeque<>(); }

    private final LinkedHashMap<String, Site> sites = new LinkedHashMap<>(16, .75f, true);

    public synchronized void add(String name, long now) {
        Site s = sites.get(name);
        if (s == null) {
            sites.put(name, s = new Site());
            if (sites.size() > KEEP) sites.remove(sites.keySet().iterator().next());
        }
        if (s.tries.isEmpty() || now - s.last >= SAME_TRY) s.tries.add(now);
        s.last = now;
        while (s.tries.size() > TRIES || now - s.tries.peekFirst() > WINDOW) {
            if (s.tries.size() == 1) break;
            s.tries.removeFirst();
        }
    }

    /** Up to five lines, newest first. */
    public synchronized String text() {
        String out = "";
        int skip = sites.size() - 5;
        Iterator<Map.Entry<String, Site>> all = sites.entrySet().iterator();
        while (all.hasNext()) {
            Map.Entry<String, Site> e = all.next(); // reading through the iterator does not reorder
            if (skip-- > 0) continue;
            String line = e.getKey() + (e.getValue().tries.size() >= TRIES ? "  (keeps trying)" : "");
            out = "\n" + line + out;
        }
        return out;
    }
}
