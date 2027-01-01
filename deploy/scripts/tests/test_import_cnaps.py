import importlib.util
import pathlib
import unittest

SCRIPT_PATH = pathlib.Path(__file__).resolve().parents[1] / "import-cnaps-bank-branch.py"
SPEC = importlib.util.spec_from_file_location("import_cnaps_bank_branch", SCRIPT_PATH)
assert SPEC and SPEC.loader
cnaps = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(cnaps)


class ImportCnapsBankBranchTest(unittest.TestCase):
    def test_hubei_region_mapping_covers_76_codes_and_17_cities(self):
        self.assertEqual(len(cnaps.HUBEI_REGION_TO_CITY), 76)
        self.assertEqual(len(set(cnaps.HUBEI_REGION_TO_CITY.values())), 17)
        # Critical boundary counties verified from samelabs/cnaps
        self.assertEqual(cnaps.HUBEI_REGION_TO_CITY["5367"], "黄石市")  # 阳新县
        self.assertEqual(cnaps.HUBEI_REGION_TO_CITY["5354"], "随州市")  # 广水市
        self.assertEqual(cnaps.HUBEI_REGION_TO_CITY["5383"], "荆门市")  # 沙洋县
        self.assertEqual(cnaps.HUBEI_REGION_TO_CITY["5410"], "恩施土家族苗族自治州")

    def test_normalize_bank_name(self):
        self.assertEqual(
            cnaps.normalize_bank_name("105", "中国建设银行股份有限公司沙洋支行"),
            "中国建设银行",
        )
        self.assertEqual(
            cnaps.normalize_bank_name("313", "汉口银行股份有限公司洪山支行"),
            "汉口银行",
        )
        self.assertEqual(
            cnaps.normalize_bank_name("313", "湖北银行股份有限公司武汉武昌支行"),
            "湖北银行",
        )
        self.assertEqual(
            cnaps.normalize_bank_name("402", "湖北三峡农村商业银行股份有限公司武昌支行"),
            "农商银行",
        )
        self.assertEqual(
            cnaps.normalize_bank_name("320", "荆门东宝惠民村镇银行股份有限公司"),
            "村镇银行",
        )
        self.assertEqual(
            cnaps.normalize_bank_name("501", "汇丰银行(中国)有限公司武汉分行"),
            "汇丰银行",
        )

    def test_parse_filters_non_commercial_and_non_hubei_rows(self):
        raw_rows = [
            ("001521042006", "中国人民银行湖北省分行营业管理部"),
            ("011521000105", "国家金库湖北省分库"),
            ("907521000011", "东风汽车财务有限公司"),
            ("991521000012", "抖音支付-备付金账户"),
            ("102100099996", "中国工商银行北京分行"),
            ("105538300012", "中国建设银行股份有限公司沙洋支行"),
            ("313521000011", "汉口银行营业部"),
            ("402541000011", "湖北恩施农村商业银行股份有限公司"),
        ]
        records, provinces = cnaps.parse_cnaps_rows(raw_rows, scope="hubei")
        self.assertEqual(provinces, ["湖北省"])
        self.assertEqual([r[0] for r in records], ["105538300012", "313521000011", "402541000011"])
        self.assertEqual(records[0][2:5], ("中国建设银行", "湖北省", "荆门市"))
        self.assertEqual(records[1][2:5], ("汉口银行", "湖北省", "武汉市"))
        self.assertEqual(records[2][2:5], ("农商银行", "湖北省", "恩施土家族苗族自治州"))

    def test_build_import_sql_is_idempotent_and_deactivates_missing(self):
        records = [
            ("105538300012", "105", "中国建设银行", "湖北省", "荆门市", "中国建设银行股份有限公司沙洋支行"),
        ]
        sql = cnaps.build_import_sql(records, ["湖北省"], schema="test_cnaps")
        self.assertIn('INSERT INTO "test_cnaps"."system_bank_branch"', sql)
        self.assertIn("COPY tmp_bank_branch", sql)
        self.assertIn("ON CONFLICT (cnaps_code) DO UPDATE SET", sql)
        self.assertIn("SET active = false, update_time = CURRENT_TIMESTAMP", sql)
        self.assertIn("WHERE t.province IN ('湖北省')", sql)
        self.assertIn("BEGIN;", sql)
        self.assertIn("COMMIT;", sql)


if __name__ == "__main__":
    unittest.main()
