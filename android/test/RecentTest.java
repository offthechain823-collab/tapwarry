import app.tapwary.firewall.Recent;

public class RecentTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) {
        Recent r = new Recent();
        for (int i = 0; i < 40; i++) r.add("one.example", i * 500);
        check(r.text().equals("\none.example"), "one visit is listed once, not flagged");
        for (int i = 0; i < 5; i++) r.add("beacon.example", i * 90_000L);
        check(r.text().startsWith("\nbeacon.example  (keeps trying)"), "repeats flagged, newest first");
        Recent slow = new Recent();
        for (int i = 0; i < 8; i++) slow.add("slow.example", i * 700_000L);
        check(!slow.text().contains("keeps"), "spread out is not flagged");
        for (int i = 0; i < 500; i++) r.add("n" + i + ".example", 1_000_000);
        check(r.text().split("\n").length == 6 && r.text().startsWith("\nn499."), "only five shown");
        System.out.println("recent tests passed");
    }
}
