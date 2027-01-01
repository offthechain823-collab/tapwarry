"""Message wording checks. Scam lines are subject/preview text from a real spam folder, name changed."""
import json, pathlib, sys
from playwright.sync_api import sync_playwright

HERE = pathlib.Path(__file__).parent
cases = json.loads((HERE / "messages.json").read_text("utf-8"))
with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page()
    pg.goto((HERE / "link-checker.html").as_uri())
    def flagged(t):
        pg.fill("#in", t); pg.click("#go")
        return pg.get_attribute("#out", "class") in ("caution", "danger")
    missed = [t for t in cases["scam"] if not flagged(t)]
    false = [t for t in cases["normal"] if flagged(t)]
    assert flagged("sites.google.com/view/ffor25/freshsingle"), "user page link"
    b.close()
print(f"flagged {len(cases['scam']) - len(missed)}/{len(cases['scam'])}, false alarms {len(false)}/{len(cases['normal'])}")
if "-v" in sys.argv:
    print("missed:", missed, "\nfalse alarms:", false)
