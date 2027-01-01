import json, linkcheck as L
s = open("page.html", encoding="utf-8").read()
for k, v in {"__BRANDS__": L.BRANDS, "__ALIASES__": L.ALIASES, "__JOINERS__": L.JOINERS, "__BAD__": L.BAD_CHARS, "__COMMON__": sorted(L.COMMON), "__BAIT__": L.BAIT, "__PAGES__": sorted(L.USER_PAGES), "__FREE__": L.FREE_HOSTS, "__TWO__": sorted(L.TWO_PART), "__SHORT__": sorted(L.SHORTENERS),
             "__CONF__": {chr(a): b for a, b in L.CONFUSABLE.items()}}.items():
    s = s.replace(k, json.dumps(v, ensure_ascii=False))
open("link-checker.html", "w", encoding="utf-8").write(s)
