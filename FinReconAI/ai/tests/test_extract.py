import unittest
from pathlib import Path
from main import demo_extract
from decimal import Decimal

class ExtractionTests(unittest.TestCase):
    def test_bundled_pdfs(self):
        samples = Path(__file__).resolve().parents[2] / "samples"
        for n, name in enumerate(sorted(samples.glob("*.pdf")), 1):
            with self.subTest(name=name.name):
                result = demo_extract(name.read_bytes())
                self.assertEqual(result.invoiceNumber, f"INV-100{n}")
                self.assertGreater(result.total, Decimal("0"))
    def test_non_pdf(self):
        with self.assertRaises(Exception):
            demo_extract(b"not a PDF")

if __name__ == "__main__":
    unittest.main()
