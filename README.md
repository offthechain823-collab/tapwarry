# Tapwary: Financial Shield link checker (early prototype)
Name not trademark-cleared.

State on 2026-12-31. The original security_bot.py has NOT been seen or merged.

## Files
linkcheck.py (engine) · page.html (phone page source) · build.py (makes link-checker.html)
cases.json, test_linkcheck.py, test_parity.js, evaluate.py, browser_help.py, browser_messages.py, browser_page.py browser_list.py browser_qr.py (tests)

## Run
python3 build.py && python3 -m unittest && node test_parity.js && python3 browser_page.py && python3 browser_list.py && python3 browser_qr.py && python3 browser_attacks.py
(The page test needs Playwright with Chromium.)

## Last results
47/47 address cases match in both engines; unit tests and phone-sized browser test passed.
Tested only in desktop Chromium imitating a phone, not on a real Android phone or with real users.
A separate review agent found 8 problems; fixes were made and retested, not re-reviewed.

## Known limits
- Knows a short list of companies; a scam on an unrelated address shows "Not sure".
- Does not open links, follow redirects, block sites, or scan the phone.
- Scam-wording warnings are English only and easy to reword around.
- Real brands on unlisted country addresses may be flagged wrongly.
- No false-positive or detection rate has been measured on real data.
- Not an installable Android app (no Android build kit was available).

## QR pictures and forwarding links
QR reading uses the browser's BarcodeDetector. Tested with a fake reader only; try a real code on the phone.
Forwarding links: only a destination written inside the address is checked. Redirects are not followed.

## Daily scam list (built, NOT running yet)
update_list.py + .github/workflows/daily.yml, hosted on GitHub Pages. A rejected download keeps the last good list.
Tested with made-up data only; the real download and the workflow have never run.
Start count check: confirm the real list passes the limits on first run. No separate signature: page and list share one HTTPS host.
GitHub may pause schedules on quiet public repos. Confirm data-source terms with a lawyer before selling.

## Next
1. Get security_bot.py / SecurityBot.zip and audit it. 2. Real phone trials.
3. Measure on real scam and legitimate links. 4. Android app with "Share to" checking.
Not started: device protection, recovery engine, assistant, subscriptions, shared threat data.

## Detection check (2026-12-31)
evaluate.py, my own hand-made examples: before 4/28 bad addresses flagged, after 28/28; 0/34 false alarms both times.
The rules were written against these same examples, so this is NOT an accuracy rate. Test on unseen real links next.
A check takes about 0.03 ms on the build computer (measured before this round; phone not measured).

## Reports from people
The result screen links to a prefilled GitHub issue holding only the website address. Nothing is listed automatically.
To approve one, check it, add the address as a line in approved.txt, and commit. The list republishes on that push.
Do not open a reported link to check it.

Second list: CERT Polska (cert.pl/en/warning-list). Do not imply their endorsement. Confirm terms before selling.
