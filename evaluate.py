"""Hand-made examples. Shows where the rules fail; it is NOT a real-world accuracy rate."""
from linkcheck import check

BAD = """appleid-verify.com apple-icloud-login.net microsoft-account-alert.com office365-microsoft-login.com
google-security-alert.net netflix-billing-update.com netfIix.com facebook-login-help.com instagram-verify-account.com
usps-redelivery-fee.com usps-track-parcel.info ups-delivery-fee.com fedex-package-tracking.top irs-refund-claim.com
walmart-gift-reward.com paypa1.com chase-secure-login.com arnazon.com micros0ft.com go0gle-support.com
account-verify-login.xyz secure-update-account.top https://files.example/invoice.pdf.exe https://site.example/bank.apk
icloud-find-device.com metamask-wallet-verify.com amazon.account-locked.info dhl-parcel-fee.com""".split()
GOOD = """apple.com icloud.com microsoft.com login.microsoftonline.com outlook.com google.com mail.google.com gmail.com
netflix.com facebook.com instagram.com usps.com ups.com fedex.com irs.gov walmart.com dhl.com paypal.com chase.com
amazon.com apple-orchard-farm.com pop-ups.com snapple.com pineapple.com groups.io follow-ups.org purchase.com
applebees.com firstaid.org wikipedia.org github.com nytimes.com login.gov secure.ssa.gov""".split()

def score():
    missed = [u for u in BAD if check(u)["verdict"] not in ("danger", "caution")]
    wrong = [u for u in GOOD if check(u)["verdict"] in ("danger", "caution")]
    return missed, wrong

if __name__ == "__main__":
    missed, wrong = score()
    print(f"caught {len(BAD)-len(missed)}/{len(BAD)}, false alarms {len(wrong)}/{len(GOOD)}")
    print("missed:", missed); print("false alarms:", wrong)
