import unittest
from update_list import approved, clean, extra_list, Rejected

GOOD = "\n".join(f"scam{i}.example" for i in range(2000))

class Update(unittest.TestCase):
    def test_good_list(self):
        self.assertEqual(len(clean(GOOD)), 2000)

    def test_real_sites_are_never_listed(self):
        found = clean(GOOD + "\npaypal.com\nwww.chase.com\ngoogle.com")
        self.assertFalse(found & {"paypal.com", "chase.com", "google.com"})

    def test_shared_sites_are_dropped_not_rejected(self):
        shared = "amazonaws.com duckdns.org yahoo.com co.nz co.in cloudflare.com godaddysites.com wixsite.com glitch.me x.com r2.dev".split()
        found = clean(GOOD + "\n" + "\n".join(shared) + "\nbad.duckdns.org")
        self.assertFalse(found & set(shared))
        self.assertIn("bad.duckdns.org", found)

    def test_second_list_is_optional(self):
        def down(url): raise OSError("down")
        self.assertEqual(extra_list(down), set())
        self.assertEqual(extra_list(lambda url: "<html>error</html>"), set())
        self.assertEqual(len(extra_list(lambda url: GOOD)), 2000)

    def test_approved_reports(self):
        text = "# note\nWWW.Bad-Shop.example\npaypal.com\nhttps://x.example/login\n\n"
        self.assertEqual(approved(text), {"bad-shop.example"})

    def test_poisoned_or_broken_lists_are_rejected(self):
        protected = "paypal.com chase.com google.com apple.com amazon.com irs.gov ups.com fedex.com github.com venmo.com kraken.com".split()
        for name, text, previous in [("empty", "", 0), ("error page", "<html>503</html>\n" * 3000, 0),
                                     ("attacks real sites", GOOD + "\n" + "\n".join(protected), 0),
                                     ("shrunk", GOOD, 100000), ("exploded", GOOD, 500)]:
            with self.subTest(name), self.assertRaises(Rejected):
                clean(text, previous)

if __name__ == "__main__":
    unittest.main()
