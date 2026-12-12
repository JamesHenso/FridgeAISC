import csv
import json
import tempfile
import unittest
from datetime import date
from pathlib import Path

import zipfile

from retail_ai.image_pack import convert_to_webp, pack_images, remove_white_background
from retail_ai.lot_simulator import build_products, run, simulate_lots
from retail_ai.winmart_crawler import crawl, parse_products, parse_store

ROOT = Path(__file__).resolve().parents[1]
SIM_CONFIG = json.loads((ROOT / "config" / "lot_simulation.json").read_text(encoding="utf-8"))


def item(no, name, price, url="https://s3-hcmc02.higiocloud.vn/images/a.jpg"):
    return {"itemNo": no, "name": name, "price": price, "salePrice": price * 0.9, "mediaUrl": url}


class ParseTests(unittest.TestCase):
    def test_products_keep_listed_price_and_skip_incomplete_items(self):
        payload = {"data": {"items": [
            item("1", "Ba chỉ  bò   500g", 181900.0),
            item("2", "Không giá", 0),
            item("3", "Ảnh lạ", 1000.0, url="https://evil.example/a.jpg"),
            item("4", "Cánh gà", 61950.0),
        ]}}
        products = parse_products(payload, "Thịt", limit=10)
        self.assertEqual([p.ma_sp for p in products], ["1", "4"])
        self.assertEqual(products[0].ten, "Ba chỉ bò 500g")
        self.assertEqual(products[0].gia_goc, 181900)
        self.assertEqual(products[0].danh_muc, "Thịt")

    def test_products_respect_limit_and_empty_payload(self):
        payload = {"data": {"items": [item(str(i), f"SP {i}", 1000.0) for i in range(5)]}}
        self.assertEqual(len(parse_products(payload, "Thịt", limit=2)), 2)
        self.assertEqual(parse_products({"data": {}}, "Thịt", limit=2), [])

    def test_store_is_found_by_code(self):
        payload = {"data": {"winMartStores": [
            {"storeCode": "1", "storeName": "A", "officeAddress": "x"},
            {"storeCode": "1531", "storeName": "WM HNI Thăng Long",
             "officeAddress": "Làng Quốc tế, Cầu Giấy, TP. Hà Nội Việt Nam"},
        ]}}
        store = parse_store(payload, "1531")
        self.assertEqual(store.dia_chi, "Làng Quốc tế, Cầu Giấy, TP. Hà Nội")
        with self.assertRaises(ValueError):
            parse_store(payload, "9999")


class CrawlTests(unittest.TestCase):
    def test_crawl_writes_tables_and_images_without_network(self):
        config = {
            "api_base": "https://api.test", "user_agent": "t", "products_per_category": 2,
            "request_delay_seconds": 0, "image_delay_seconds": 0,
            "stores": [
                {"store_code": "A", "store_group": "1", "lookup": {"province": "P", "district": "D", "ward": "W"}},
                {"store_code": "B", "store_group": "2", "lookup": {"province": "P", "district": "D", "ward": "W"}},
            ],
            "categories": [{"slug": "thit", "name": "Thịt"}],
            "exclude_products": ["9"],
        }
        stores = {"data": {"winMartStores": [
            {"storeCode": "A", "storeName": "Store A", "officeAddress": "a"},
            {"storeCode": "B", "storeName": "Store B", "officeAddress": "b"},
        ]}}

        def fetch_json(url):
            if "store-by-chain" in url:
                return stores
            price = 1000.0 if "storeCode=A" in url else 1200.0
            carton = {**item("2", "Sữa thùng", 400000.0), "uomName": "Thùng"}
            if "storeCode=B" in url:
                carton = {**item("2", "Sữa thùng", 40000.0), "uomName": "Lốc"}
            return {"data": {"items": [item("9", "Bỏ ra", 5000.0), item("1", "Gà", price), carton]}}

        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder) / "winmart"
            manifest = crawl(config, out, fetch_json, lambda url: b"img", sleep=lambda s: None, log=lambda m: None)
            self.assertEqual((manifest["stores"], manifest["products"], manifest["offers"]), (2, 2, 3))
            self.assertEqual((out / "images" / "1.jpg").read_bytes(), b"img")
            self.assertFalse((out / "images" / "9.jpg").exists(), "excluded product is not crawled")
            self.assertEqual(manifest["excluded"], ["9"])
            with (out / "offers.csv").open(encoding="utf-8") as stream:
                offers = list(csv.DictReader(stream))
            chicken = {o["ma_cn"]: o["gia_goc"] for o in offers if o["ma_sp"] == "1"}
            self.assertEqual(chicken, {"A": "1000", "B": "1200"})
            carton = [o["ma_cn"] for o in offers if o["ma_sp"] == "2"]
            self.assertEqual(carton, ["A"], "a different unit at branch B is dropped")


class SimulationTests(unittest.TestCase):
    def setUp(self):
        self.products = {
            str(i): {"ma_sp": str(i), "danh_muc": "Thịt", "thoi_han_sd": "180" if i % 2 else "2"}
            for i in range(40)
        }
        self.offers = [
            {"ma_cn": cn, "ma_sp": str(i), "gia_goc": "100000"} for cn in ("A", "B") for i in range(40)
        ]

    def test_simulation_is_repeatable_and_has_every_bucket(self):
        as_of = date(2026, 12, 12)
        first = simulate_lots(self.offers, self.products, SIM_CONFIG, as_of)
        second = simulate_lots(self.offers, self.products, SIM_CONFIG, as_of)
        self.assertEqual(first, second)
        days = [(lot.han_dung - as_of).days for lot in first]
        self.assertTrue(any(d < 0 for d in days))
        self.assertTrue(any(d == 0 for d in days))
        self.assertTrue(any(1 <= d <= 3 for d in days))
        self.assertTrue(any(d > 3 for d in days))
        self.assertEqual(len({lot.ma_lo for lot in first}), len(first))

    def test_expiry_never_exceeds_shelf_life_and_lots_have_no_new_price(self):
        as_of = date(2026, 12, 12)
        for lot in simulate_lots(self.offers, self.products, SIM_CONFIG, as_of):
            shelf = int(self.products[lot.ma_sp]["thoi_han_sd"])
            self.assertLessEqual((lot.han_dung - as_of).days, shelf)
            self.assertEqual(lot.gia_goc, 100000)
            self.assertFalse(hasattr(lot, "gia_moi"))

    def test_missing_product_details_are_reported(self):
        crawled = [{"ma_sp": "1", "ten": "A", "danh_muc": "Thịt", "gia_goc": "1", "anh": ""}]
        with self.assertRaises(ValueError):
            build_products(crawled, {}, [])

    def test_run_writes_three_tables(self):
        with tempfile.TemporaryDirectory() as folder:
            data = Path(folder)
            (data / "stores.csv").write_text("ma_cn,ten_cn,dia_chi\nA,Store A,a\nB,Store B,b\n", encoding="utf-8")
            rows = "".join(f"{i},SP {i},Thịt,100000,\n" for i in range(40))
            (data / "products.csv").write_text("ma_sp,ten,danh_muc,gia_goc,anh\n" + rows, encoding="utf-8")
            offers = "".join(f"{cn},{i},{90000 if cn == 'B' else 100000}\n" for cn in "AB" for i in range(40))
            (data / "offers.csv").write_text("ma_cn,ma_sp,gia_goc\n" + offers, encoding="utf-8")
            details = data / "details.csv"
            details.write_text("ma_sp,ten,don_vi,thoi_han_sd,ghi_chu\n" + "".join(
                f"{i},Sạch {i},kg,5,\n" for i in range(40)), encoding="utf-8")
            (data / "lots.csv").write_text("old", encoding="utf-8")
            lots = run(data, ROOT / "config" / "lot_simulation.json", details, date(2026, 12, 12))
            seed = data / "seed"
            heads = {n: (seed / n).read_text(encoding="utf-8").splitlines()[0] for n in
                     ("stores.csv", "products.csv", "lots.csv")}
            self.assertEqual(heads["lots.csv"], "ma_lo,ma_sp,ma_cn,so_luong,han_dung,gia_goc")
            self.assertEqual(heads["products.csv"], "ma_sp,ten,danh_muc,don_vi,thoi_han_sd,gia_niem_yet,anh")
            self.assertEqual(len((seed / "lots.csv").read_text(encoding="utf-8").splitlines()), len(lots) + 1)
            self.assertIn("Sạch 0", (seed / "products.csv").read_text(encoding="utf-8"))
            self.assertEqual({l.gia_goc for l in lots if l.ma_cn == "B"}, {90000}, "branch price kept per lot")
            self.assertFalse((data / "lots.csv").exists(), "old lots file with new prices is removed")


class ImagePackTests(unittest.TestCase):
    def test_convert_to_webp_updates_products_and_zip_holds_images(self):
        try:
            from PIL import Image
        except ImportError:
            self.skipTest("Pillow not installed")
        with tempfile.TemporaryDirectory() as folder:
            data = Path(folder)
            (data / "images").mkdir()
            Image.new("RGB", (900, 450), "red").save(data / "images" / "1.jpg")
            Image.new("RGBA", (40, 40), (0, 0, 255, 0)).save(data / "images" / "2.png")
            (data / "products.csv").write_text(
                "ma_sp,ten,danh_muc,gia_goc,anh\n1,A,Thịt,1000,1.jpg\n2,B,Thịt,1000,2.png\n3,C,Thịt,1000,\n",
                encoding="utf-8",
            )
            result = convert_to_webp(data, max_side=600)
            self.assertEqual(result["converted"], 2)
            self.assertEqual(sorted(p.name for p in (data / "images").iterdir()), ["1.webp", "2.webp"])
            with Image.open(data / "images" / "1.webp") as picture:
                self.assertEqual(picture.size, (600, 300))
            with Image.open(data / "images" / "2.webp") as picture:
                self.assertEqual(picture.mode, "RGBA")
            with (data / "products.csv").open(encoding="utf-8") as stream:
                self.assertEqual([r["anh"] for r in csv.DictReader(stream)], ["1.webp", "2.webp", ""])
            self.assertEqual(convert_to_webp(data)["converted"], 0, "running again changes nothing")
            packed = pack_images(data, data / "share" / "images.zip")
            self.assertEqual(packed["files"], 2)
            with zipfile.ZipFile(data / "share" / "images.zip") as archive:
                self.assertEqual(sorted(archive.namelist()), ["images/1.webp", "images/2.webp"])


    def test_white_backdrop_becomes_transparent_but_white_packaging_stays(self):
        try:
            import numpy  # noqa: F401
            from PIL import Image, ImageDraw
        except ImportError:
            self.skipTest("Pillow/numpy not installed")
        with tempfile.TemporaryDirectory() as folder:
            data = Path(folder)
            (data / "images").mkdir()
            shot = Image.new("RGB", (120, 120), "white")
            draw = ImageDraw.Draw(shot)
            draw.rectangle((30, 20, 90, 100), outline=(30, 60, 160), width=3)  # carton outline
            draw.rectangle((40, 60, 80, 70), fill=(30, 60, 160))  # label; carton inside stays white
            shot.save(data / "images" / "1.webp", "WEBP", lossless=True)
            tray = Image.new("RGB", (120, 120), (120, 20, 20))  # full-frame photo, no backdrop
            tray.save(data / "images" / "2.webp", "WEBP", lossless=True)
            result = remove_white_background(data)
            self.assertEqual((result["changed"], result["skipped"]), (["1.webp"], ["2.webp"]))
            with Image.open(data / "images" / "1.webp") as picture:
                rgba = picture.convert("RGBA")
                self.assertEqual(rgba.getpixel((5, 5))[3], 0, "backdrop is transparent")
                self.assertEqual(rgba.getpixel((60, 40))[3], 255, "white inside the carton stays")
            self.assertTrue((data / "images_original" / "1.webp").exists())
            self.assertEqual(remove_white_background(data)["changed"], [], "second run changes nothing")


if __name__ == "__main__":
    unittest.main()
