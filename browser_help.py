"""Emergency help, address comparison and status, in a phone-sized window."""
import pathlib
from playwright.sync_api import sync_playwright, expect

HERE = pathlib.Path(__file__).parent
with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={"width": 360, "height": 780})
    errors = []
    pg.on("pageerror", lambda e: errors.append(str(e)))
    pg.goto((HERE / "link-checker.html").as_uri())
    expect(pg.locator("#status")).to_contain_text("does not watch or scan")
    pg.screenshot(path=str(HERE / "home-new.png"))
    pg.click("text=HELP! Something is wrong")
    pg.click("text=I sent money or gave card details")
    expect(pg.get_by_text("reportfraud.ftc.gov and")).to_be_visible()
    pg.click("text=Money shield")
    A, E = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh", "0x52908400098527886E0F7030069857D2E4169EE7"
    words = "apple banana cherry dog egg fig goat hat ice jam kite lion"
    wif = "5HueCGU8rMjxEXxiPuD5BDku4MkFqeZyd4dZ1jvhTVqvbTLvyTJ"
    for x, y, want in [(A, A, "They match"), (A, A[:-1] + "q", "different"), (E, E.lower(), "capital letters"), ("", A, "both boxes"),
                       ("abc", "abc", "whole crypto address"), (wif, wif, "private key"), (words.replace(" ", ", "), "", "recovery words"), (words, A, "recovery words")]:
        pg.fill("#a1", x); pg.fill("#a2", y); pg.click("#compare")
        expect(pg.locator("#match")).to_contain_text(want)
    assert pg.input_value("#a1") == "", "secret not cleared"
    assert pg.evaluate("document.documentElement.scrollWidth") <= 360
    assert not errors, errors
    b.close()
print("help and money shield test passed")
