"""Financial Shield link checker. Reads the address text only; never opens it.
Standard library only. Verdicts: danger, caution, official, unknown, invalid."""
import re, sys, unicodedata
from urllib.parse import unquote

BRANDS = {  # official registrable domains; extend via config, verify before adding
    "paypal": ["paypal.com", "paypal.me"], "chase": ["chase.com", "chase.co.uk"],
    "bankofamerica": ["bankofamerica.com"], "wellsfargo": ["wellsfargo.com"],
    "citibank": ["citibank.com", "citi.com"], "capitalone": ["capitalone.com"],
    "americanexpress": ["americanexpress.com", "americanexpress.co.uk"], "fidelity": ["fidelity.com", "fidelity.co.uk"],
    "vanguard": ["vanguard.com"], "schwab": ["schwab.com"],
    "coinbase": ["coinbase.com"], "binance": ["binance.com", "binance.us"],
    "kraken": ["kraken.com"], "venmo": ["venmo.com"], "cashapp": ["cash.app"],
    "zellepay": ["zellepay.com"],
    "apple": ["apple.com", "icloud.com"], "icloud": ["icloud.com"],
    "microsoft": ["microsoft.com", "microsoftonline.com", "live.com", "office.com", "outlook.com"],
    "google": ["google.com", "gmail.com", "youtube.com"], "netflix": ["netflix.com"],
    "facebook": ["facebook.com", "fb.com"], "instagram": ["instagram.com"], "metamask": ["metamask.io"],
    "usps": ["usps.com"], "ups": ["ups.com"], "fedex": ["fedex.com"], "dhl": ["dhl.com"],
    "irs": ["irs.gov"], "walmart": ["walmart.com"], "amazon": ["amazon.com", "amazon.co.uk", "amazon.de", "amazon.ca", "amazon.in", "amazon.com.au", "amazon.co.jp"],
}
TWO_PART = {"co.uk", "org.uk", "com.au", "co.jp", "com.br", "co.in", "co.nz", "com.mx"}
SHORTENERS = {"bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "cutt.ly", "rb.gy",
              "bit.do", "t.ly", "rebrand.ly", "shorturl.at", "tiny.cc", "lnkd.in", "s.id", "v.gd"}
CONFUSABLE = str.maketrans({"а": "a", "е": "e", "о": "o", "р": "p", "с": "c", "х": "x",
    "у": "y", "і": "i", "ѕ": "s", "ԁ": "d", "ո": "n", "ɑ": "a", "ı": "i", "ӏ": "l",
    "α": "a", "ο": "o", "0": "o", "4": "a", "1": "l", "3": "e", "5": "s"})

LURES = re.compile(r"log|secur|verif|account|support|update|help|sign|bank|card|alert")
ALIASES = {"citi": "citibank", "amex": "americanexpress", "bofa": "bankofamerica", "zelle": "zellepay"}
COMMON = {"apple", "ups", "irs", "dhl"}  # ordinary words: need a bait word beside them
BAIT = r"login|signin|verify|verification|secure|security|account|alert|billing|update|support|refund|claim|fee|delivery|redelivery|track|tracking|parcel|package|reward|gift|locked"
USER_PAGES = {"sites.google.com", "docs.google.com", "drive.google.com", "forms.google.com", "script.google.com", "onedrive.live.com", "forms.office.com"}
# Sites where anyone can publish.
FREE_HOSTS = ["github.io", "web.app", "firebaseapp.com", "pages.dev", "workers.dev", "vercel.app", "netlify.app",
    "herokuapp.com", "blogspot.com", "weebly.com", "wixsite.com", "r2.dev", "azurewebsites.net", "amazonaws.com",
    "storage.googleapis.com", "glitch.me", "repl.co", "replit.app", "onrender.com", "surge.sh",
    "trycloudflare.com", "ngrok.io", "ngrok-free.app", "webflow.io"]
JOINERS = r"(?:id|claim|delivery|redelivery|track|tracking|package|parcel|fee|find|online|bank|banking|pay|prime|rewards?|refund|gift|my|secure|login|verify|security|support|alerts?)"
BAD_CHARS = r"[\s\x00-\x20\x7f-\x9f\u2028\u2029\ufeff]"

def skeleton(s):
    s = "".join(c for c in unicodedata.normalize("NFKD", s) if not unicodedata.combining(c))
    return s.translate(CONFUSABLE).replace("rn", "m").replace("vv", "w")

def one_edit(a, b):
    """True if a and b differ by one insert, delete, change or adjacent swap."""
    if a == b or abs(len(a) - len(b)) > 1:
        return False
    i = 0
    while i < min(len(a), len(b)) and a[i] == b[i]:
        i += 1
    if len(a) == len(b):
        return a[i+1:] == b[i+1:] or (a[i:i+2] == b[i:i+2][::-1] and a[i+2:] == b[i+2:])
    long, short = (a, b) if len(a) > len(b) else (b, a)
    return long[i+1:] == short[i:]

def parse(text):
    """Return (scheme, host, had_at_sign) or None."""
    s = unicodedata.normalize("NFKC", text or "").strip(" \t\r\n\ufeff").replace("\u3002", ".")
    s = s.replace("\\", "/")
    s, hidden = re.subn(r"[\u00ad\u034f\u115f\u1160\u17b4\u17b5\u180b-\u180f\u200b-\u200f\u2060-\u2064\ufe00-\ufe0f]", "", s)
    if not s or re.search(BAD_CHARS, s) or len(s) > 2000:
        return None
    m = re.match(r"^([a-zA-Z][a-zA-Z0-9+.-]*)://+", s)
    scheme = m.group(1).lower() if m else ""
    if scheme not in ("", "http", "https"):
        return None
    rest = s[m.end():] if m else s
    auth = re.split(r"[/?#]", rest)[0]
    had_at = "@" in auth
    host = auth.split("@")[-1]
    host = re.sub(r":\d*$", "", host)
    if "%" in host:
        host, hidden = unicodedata.normalize("NFKC", unquote(host)), hidden + 1
    host = host.lower().rstrip(".")
    number = bool(scheme) and re.fullmatch(r"0x[0-9a-f]+|\d{8,10}", host)
    if ("." not in host and not number) or ".." in host or host.startswith("."):
        return None
    if re.search(r"[^\w.\-]", host):
        return None
    return scheme, host, had_at, rest[len(auth):], hidden > 0

def registrable(host):
    p = host.split(".")
    n = 3 if len(p) > 2 and ".".join(p[-2:]) in TWO_PART else 2
    return ".".join(p[-n:])

def decode_label(label):
    if label.startswith("xn--") and label.isascii():
        try:
            return label[4:].encode("ascii").decode("punycode")
        except (UnicodeError, ValueError):
            return label
    return label

def imitated(host):
    """(brand, sure) for a non-official host that looks like a brand, else None."""
    labels = [decode_label(l) for l in host.split(".")]
    main = decode_label(registrable(host).split(".")[0])
    joined = skeleton(main.replace("-", ""))
    words = [w for l in labels for w in re.split(r"[-_]", l)] + labels
    words += [l.replace("-", "") for l in labels]
    maybe = None
    for w in words:
        if w in ALIASES:
            return ALIASES[w], True
    for brand in BRANDS:
        target = skeleton(brand)
        if any(skeleton(w) == target for w in words) and (
                brand not in COMMON or any(re.fullmatch(BAIT, w) for w in words)):
            return brand, True
        j = JOINERS
        if re.fullmatch(f"{j}+{brand}{j}*|{brand}{j}+", main.replace("-", "")):
            return brand, True
        if len(brand) >= 6:
            if target in joined and LURES.search(joined.replace(target, "")):
                return brand, True
            if any(one_edit(skeleton(w), target) for w in words) or (len(brand) >= 8 and target in joined):
                maybe = (brand, False)
    return maybe

def check(text):
    """Return {verdict, host, reasons}."""
    parsed = parse(text)
    if not parsed:
        return {"verdict": "invalid", "host": "", "reasons": []}
    scheme, host, had_at, path, hidden = parsed
    reasons, danger = [], False
    official = any(registrable(host) in d for d in BRANDS.values())
    if had_at:
        danger = True; reasons.append("at_sign")
    if not official:
        brand = imitated(host)
        if brand:
            name, sure = brand
            danger = danger or sure
            reasons.append(("copies:" if sure else "similar:") + name)
        if re.fullmatch(r"[0-9.]+|0x[0-9a-f.x]+", host):
            reasons.append("number_address")
        if not host.isascii() or any(l.startswith("xn--") for l in host.split(".")):
            reasons.append("disguised_letters")
        if registrable(host) in SHORTENERS:
            reasons.append("short_link")
    reg = registrable(host)
    if not official and any(host.endswith("." + h) for h in FREE_HOSTS) and not any(
            x.startswith(("copies:", "similar:")) for x in reasons):
        words = re.split(r"[^a-z0-9]+", re.split(r"[?#]", path)[0].lower())
        brand = next((w for w in words if w in BRANDS and w not in COMMON), None)
        if brand and any(re.fullmatch(BAIT, w) for w in words):
            danger = True
            reasons.append("copies:" + brand)
    if host in USER_PAGES:
        reasons.append("user_page")
    if not official:
        if len({w for w in re.split(r"[-.]", host) if re.fullmatch(BAIT, w)}) >= 2:
            reasons.append("bait_words")
        if re.search(r"\.(apk|exe|scr|msi|bat)$", re.split(r"[?#]", path)[0], re.I):
            reasons.append("program_file")
    if ((reg == "paypal.me" and len(path) > 1) or (reg == "cash.app" and path.startswith("/$"))
            or (reg == "venmo.com" and path.startswith("/u/"))
            or (reg == "paypal.com" and path.lower().startswith("/paypalme/"))):
        reasons.append("pays_person")
    if hidden:
        reasons.append("hidden_characters")
    if official and (re.match(r"/(url|amp|redirect|l\.php)([/?#]|$)", path, re.I) or re.search(
            r"[?&#](url|u|q|next|redirect|redirect_uri|redirect_url|continue|dest|destination|target|goto|return|returnurl)=(https?(:|%3a)|//|%2f%2f)", path, re.I)):
        reasons.append("forwards")
    if scheme == "http":
        reasons.append("not_encrypted")
    verdict = "danger" if danger else "caution" if reasons else "official" if official else "unknown"
    return {"verdict": verdict, "host": host, "reasons": reasons}

if __name__ == "__main__":
    for arg in sys.argv[1:]:
        print(check(arg))
