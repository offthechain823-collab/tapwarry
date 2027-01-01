import json, pathlib, unittest
from linkcheck import check, BRANDS

HERE = pathlib.Path(__file__).parent

class LinkCheck(unittest.TestCase):
    def test_cases(self):
        for url, want in json.loads((HERE / "cases.json").read_text("utf-8")):
            with self.subTest(url=url):
                self.assertEqual(check(url)["verdict"], want)

    def test_every_official_domain_is_clean(self):
        for domains in BRANDS.values():
            for d in domains:
                self.assertEqual(check("https://www." + d)["verdict"], "official", d)

if __name__ == "__main__":
    unittest.main()
