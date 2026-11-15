"""음식 카탈로그 생성과 최신성 검사 회귀 테스트."""

import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from scripts import build_food_catalog as catalog


class FoodCatalogTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.seeds = self.root / "seed/cuisines"
        self.seeds.mkdir(parents=True)

    def write_seed(self, code, foods):
        (self.seeds / f"{code.lower()}.json").write_text(
            json.dumps({"cuisineType": code, "foods": foods}), encoding="utf-8")

    def test_complete_list_order_and_asset_recipe_presence(self):
        self.write_seed("KR", [
            {"name": "두 번째 이름", "englishName": "second", "category": "SOUP",
             "aiRecipe": {"summary": "레시피"}},
            {"name": "첫 번째 이름", "englishName": "first", "category": "RICE"},
        ])
        self.write_seed("CN", [])
        self.write_seed("NEW", [])
        images = self.root / "assets/images/foods"
        images.mkdir(parents=True)
        (images / "second.png").write_bytes(b"fixture")
        text = catalog.render_catalog(self.root)
        self.assertIn("요리 유형 **3개**, 음식 **2개**", text)
        self.assertIn("| 한식 (KR) | 2 | 두 번째 이름, 첫 번째 이름 |", text)
        self.assertIn("| 두 번째 이름 | SOUP | 있음 | 있음 |", text)
        self.assertIn("| 첫 번째 이름 | RICE | 없음 | 없음 |", text)
        self.assertLess(text.index("## 한식"), text.index("## 중식"))
        self.assertIn("## NEW (NEW) · 0개", text)
        self.assertIn("[JSON](cuisines/kr.json)", text)

    def test_table_special_characters_are_text(self):
        self.write_seed("KR", [{"name": "음식|<태그>\n이름", "englishName": "food",
                                "category": "RICE", "aiRecipe": {}}])
        text = catalog.render_catalog(self.root)
        self.assertIn("| 음식&#124;&lt;태그&gt; 이름 | RICE | 없음 | 없음 |", text)
        self.assertEqual("a  b", catalog.cell("a\r\nb"))

    def test_missing_or_invalid_seed_does_not_create_catalog(self):
        with self.assertRaisesRegex(ValueError, "JSON"):
            catalog.render_catalog(self.root)
        (self.seeds / "kr.json").write_text("invalid", encoding="utf-8")
        with self.assertRaises(json.JSONDecodeError):
            catalog.render_catalog(self.root)

    def test_generation_and_check_detect_missing_and_stale_without_writing(self):
        self.write_seed("KR", [])
        output = self.root / "seed/FOOD_CATALOG.md"
        with patch.object(catalog, "ROOT", self.root), patch.object(catalog, "OUTPUT", output), \
                contextlib.redirect_stdout(io.StringIO()):
            with patch("sys.argv", ["build_food_catalog.py", "--check"]):
                self.assertEqual(1, catalog.main())
                self.assertFalse(output.exists())
            with patch("sys.argv", ["build_food_catalog.py"]):
                self.assertEqual(0, catalog.main())
            original = output.read_bytes()
            with patch("sys.argv", ["build_food_catalog.py", "--check"]):
                self.assertEqual(0, catalog.main())
                self.write_seed("CN", [])
                self.assertEqual(1, catalog.main())
                self.assertEqual(original, output.read_bytes())


if __name__ == "__main__":
    unittest.main()
