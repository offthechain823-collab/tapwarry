"""QR and forwarding-link checks. The QR reader is faked: this test computer has none."""
import pathlib
from playwright.sync_api import sync_playwright, expect

HERE = pathlib.Path(__file__).parent
FAKE = "window.codes=[];window.BarcodeDetector=class{async detect(){return window.codes.map(c=>({rawValue:c}))}};window.createImageBitmap=async()=>({});"
with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={"width": 360, "height": 780})
    pg.add_init_script(FAKE)
    pg.goto((HERE / "link-checker.html").as_uri())
    def scan(codes):
        pg.evaluate("c=>window.codes=c", codes)
        pg.set_input_files("#qrfile", files=[{"name": "q.png", "mimeType": "image/png", "buffer": b"x"}])
    for codes, cls, words in [(["https://paypa1.com"], "danger", "Don't open"), (["bitcoin:abc123"], "caution", "crypto"),
                              (["tel:+15550100"], "caution", "calls a phone"), ([], "unknown", "couldn't find"),
                              (["a.com", "b.com"], "unknown", "more than one")]:
        scan(codes)
        expect(pg.locator("#out")).to_contain_text(words)
        assert pg.get_attribute("#out", "class") == cls, codes
    for text, cls in [("https://www.google.com/url?q=https%3A%2F%2Fpaypa1.com%2Flogin", "danger"),
                      ("https://amazon.com/r?url=http://evil.example", "caution"),
                      ("https://amazon.com/r?url=https://evil.example", "caution"),
                      ("https://amazon.com/s?k=shoes", "official")]:
        pg.fill("#in", text); pg.click("#go")
        assert pg.get_attribute("#out", "class") == cls, (text, pg.inner_text("#out"))
    for text in ["Call us and install AnyDesk", "Please share your screen with our agent", "Turn on accessibility access",
                 "https://evil.example/update.apk", "https://paypa1.com remote support"]:
        pg.fill("#in", text); pg.click("#go")
        expect(pg.locator("#control")).to_contain_text("What could happen")
        assert pg.get_attribute("#out", "class") in ("caution", "danger"), text
    pg.click("#control button")
    expect(pg.locator("#control")).to_contain_text("say no")
    pg.fill("#in", "paypal.com"); pg.click("#go")
    assert pg.locator("#control").count() == 0
    for text, cls in [("Hello [Name], your parcel is waiting", "caution"), ("Dear customer, please see your file", "caution"),
                      ("Your p\u0430ssword has expired today", "caution"), ("Your acc\u200bount has a problem", "caution"),
                      ("Hi mom, I will be home for dinner at six", "invalid"), ("Nice work \U0001F468\u200D\U0001F469 see you", "invalid")]:
        pg.fill("#in", text); pg.click("#go")
        assert pg.get_attribute("#out", "class") == cls, (text, pg.inner_text("#out"))
        assert "a translator wrote this" in pg.inner_text("#out")
    b.close()
print("qr, forwarding and phone-control and wording test passed")
