"""Serves the page with a made-up list on this computer and taps through it."""
import functools, http.server, pathlib, shutil, tempfile, threading
from playwright.sync_api import sync_playwright, expect
from update_list import write

HERE = pathlib.Path(__file__).parent
site = pathlib.Path(tempfile.mkdtemp())
shutil.copy(HERE / "link-checker.html", site / "index.html")
write({"bad-credit-union.example", "paket-track.example"}, site / "list")
handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(site))
handler.log_message = lambda *a: None
server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
threading.Thread(target=server.serve_forever, daemon=True).start()
with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={"width": 360, "height": 780})
    pg.goto(f"http://127.0.0.1:{server.server_port}/index.html")
    for text, cls, note in [("bad-credit-union.example", "danger", "reported as a scam"),
                            ("see https://login.paket-track.example/x now", "danger", "reported as a scam"),
                            ("paypal.com", "official", "Not on the scam list"),
                            ("something-else.example", "unknown", "Not on the scam list")]:
        pg.fill("#in", text); pg.click("#go")
        expect(pg.locator("#listnote")).to_contain_text(note)
        assert pg.get_attribute("#out", "class") == cls, text
        if cls == "danger":
            body = pg.inner_text("#out")
            assert "no warning signs" not in body and "didn't expect" not in body, body
            assert "list of reported scams" in body and "Delete the message" in body, body
            assert pg.locator("#report").count() == 0, text
    b.close()
server.shutdown()
print("list page test passed")
