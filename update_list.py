"""Daily scam-list update. Source: Phishing.Database (MIT licence).
Refuses a suspicious download, so the last good list stays online."""
import argparse, datetime, json, pathlib, re, sys, urllib.request
from linkcheck import BRANDS

SOURCE = "https://phish.co.za/latest/phishing-domains-ACTIVE.txt"  # download link given in the list project's README
# Never listed as a whole: big or shared sites that a bad report could knock out.
PROTECTED = {d for v in BRANDS.values() for d in v} | {
    "google.com", "sites.google.com", "docs.google.com", "youtube.com", "facebook.com", "apple.com",
    "microsoft.com", "outlook.com", "github.com", "github.io", "irs.gov", "usps.com", "ups.com",
    "fedex.com", "walmart.com", "wikipedia.org", "blogspot.com", "weebly.com", "web.app",
    "pages.dev", "vercel.app", "netlify.app", "co.uk", "com.au"}
# Whole-site entries for these are dropped. Scam pages on their subdomains still list.
# Dropping them never counts toward rejecting an update.
SHARED = set("""amazonaws.com cloudfront.net azurewebsites.net windows.net googleapis.com appspot.com firebaseapp.com
workers.dev r2.dev glitch.me webflow.io wixsite.com duckdns.org godaddysites.com 000webhostapp.com herokuapp.com
yahoo.com cloudflare.com dropbox.com linkedin.com twitter.com x.com whatsapp.com
co.nz co.in co.jp com.br com.mx org.uk gov.uk""".split())
DOMAIN = re.compile(r"(?=.{4,253}$)([a-z0-9_]([a-z0-9_-]{0,61}[a-z0-9_])?\.)+[a-z][a-z0-9-]+")

class Rejected(Exception):
    pass

def clean(text, previous=0, minimum=1000):
    lines = [l.strip().lower().rstrip(".") for l in text.splitlines()]
    lines = [l for l in lines if l and not l.startswith("#")]
    good = {l.removeprefix("www.") for l in lines if DOMAIN.fullmatch(l)}
    bad_lines = sum(1 for l in lines if not DOMAIN.fullmatch(l))
    hits = good & PROTECTED
    good -= PROTECTED | SHARED
    if len(good) < minimum:
        raise Rejected(f"only {len(good)} usable entries")
    if bad_lines > len(lines) * 0.05:
        raise Rejected(f"{bad_lines} unreadable lines")
    if len(hits) > 10:
        raise Rejected(f"tries to block {len(hits)} protected sites")
    if previous and not previous * 0.5 <= len(good) <= previous * 2:
        raise Rejected(f"size jumped from {previous} to {len(good)}")
    return good

def approved(text):
    """Reports the owner has reviewed. Bad lines and protected sites are skipped."""
    lines = (l.strip().lower().rstrip(".").removeprefix("www.") for l in text.splitlines())
    return {l for l in lines if DOMAIN.fullmatch(l) and l not in PROTECTED | SHARED}

# CERT Polska warning list (Poland's national response team).
EXTRA = "https://hole.cert.pl/domains/v2/domains.txt"

def download(url):
    with urllib.request.urlopen(url, timeout=120) as r:
        return r.read(80_000_000).decode("utf-8", "replace")

def extra_list(fetch=download):
    """The second list, or nothing if it is down or looks wrong."""
    try:
        return clean(fetch(EXTRA))
    except (OSError, Rejected) as e:
        print(f"Second list skipped: {e}")
        return set()

def bucket(host):
    h = 2166136261
    for byte in host.encode():
        h = ((h ^ byte) * 16777619) & 0xFFFFFFFF
    return f"{h % 256:02x}"

def write(domains, out, primary=None):
    out.mkdir(parents=True, exist_ok=True)
    shards = {f"{i:02x}": [] for i in range(256)}
    for d in sorted(domains):
        shards[bucket(d)].append(d)
    for name, items in shards.items():
        (out / f"{name}.txt").write_text("\n".join(items), "utf-8")
    meta = {"updated": datetime.date.today().isoformat(), "count": len(domains),
            "primary": len(domains) if primary is None else primary}
    (out / "meta.json").write_text(json.dumps(meta), "utf-8")

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="site/list")
    ap.add_argument("--previous", type=int, default=0)
    a = ap.parse_args()
    text = download(SOURCE)
    try:
        found = clean(text, a.previous)
    except Rejected as e:
        sys.exit(f"Update rejected: {e}")
    extra = pathlib.Path(__file__).with_name("approved.txt")
    # Added after the size checks, so reports never skew them.
    mine = approved(extra.read_text("utf-8")) if extra.exists() else set()
    primary = len(found)
    found |= extra_list() | mine
    write(found, pathlib.Path(a.out), primary)
    print(f"{len(found)} scam addresses")
