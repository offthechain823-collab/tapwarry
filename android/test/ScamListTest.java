import app.tapwary.firewall.ScamList;
import java.io.File;
import java.nio.file.Files;

/** Argument: a folder holding a list written by update_list.py, served over HTTP at the second argument. */
public class ScamListTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) throws Exception {
        String base = System.getenv("LIST_URL");
        if (base == null) { System.out.println("list test skipped"); return; }
        File folder = Files.createTempDirectory("list").toFile();
        ScamList list = new ScamList(folder);
        check(!list.contains("scam7.example") && list.count() == 0, "empty at first");
        list.update(base + "good/");
        check(list.count() == 3000, "count");
        check(list.contains("tapwary-test.example"), "test address");
        check(list.contains("scam7.example") && list.contains("www.scam2999.example") && list.contains("a.b.scam1.example"), "listed");
        check(!list.contains("wikipedia.org") && !list.contains("notscam7.example"), "clean");
        for (String bad : new String[] {"short/", "missing/"}) {
            try { list.update(base + bad); check(false, bad + " accepted"); }
            catch (java.io.IOException expected) { }
            check(list.count() == 3000 && list.contains("scam7.example"), "old copy kept after " + bad);
        }
        System.out.println("list tests passed");
    }
}
