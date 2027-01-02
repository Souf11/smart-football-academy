import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path

import validation_summary as summary

SUREFIRE = """<?xml version="1.0" encoding="UTF-8"?>
<testsuite tests="{tests}" failures="{failures}" errors="{errors}" skipped="{skipped}" />
"""


def write_module(root, name, suites, covered, missed):
    module = root / "services" / name
    reports = module / "target" / "surefire-reports"
    reports.mkdir(parents=True, exist_ok=True)
    jacoco = module / "target" / "site" / "jacoco"
    jacoco.mkdir(parents=True, exist_ok=True)
    for index, counts in enumerate(suites):
        (reports / f"TEST-Suite{index}.xml").write_text(SUREFIRE.format(**counts), encoding="utf-8")
    (jacoco / "jacoco.xml").write_text(
        f'<report><counter type="LINE" covered="{covered}" missed="{missed}"/></report>',
        encoding="utf-8",
    )


class ValidationSummaryTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.backend = Path(self.temp.name)
        (self.backend / "services").mkdir()

    def tearDown(self):
        self.temp.cleanup()

    def test_build_result_aggregates_and_sorts_modules(self):
        write_module(self.backend, "payment-service", [{"tests": 12, "failures": 0, "errors": 0, "skipped": 0}], 225, 38)
        write_module(self.backend, "academy-service", [{"tests": 3, "failures": 0, "errors": 0, "skipped": 1},
                                                       {"tests": 4, "failures": 0, "errors": 0, "skipped": 0}], 10, 30)
        result = summary.build_result(self.backend, "mvn verify")
        self.assertEqual([entry["module"] for entry in result["modules"]], ["academy-service", "payment-service"])
        self.assertEqual(result["total"], {"tests": 19, "failures": 0, "errors": 0, "skipped": 1})
        self.assertEqual(result["modules"][0]["lineCoverage"], {"covered": 10, "missed": 30, "percent": 25.0})
        self.assertEqual(result["modules"][1]["lineCoverage"], {"covered": 225, "missed": 38, "percent": 85.6})
        self.assertEqual(result["mavenResult"], "BUILD SUCCESS")

    def test_build_result_marks_failures(self):
        write_module(self.backend, "video-service", [{"tests": 5, "failures": 1, "errors": 0, "skipped": 0}], 0, 0)
        result = summary.build_result(self.backend, "mvn verify")
        self.assertEqual(result["mavenResult"], "BUILD FAILURE")
        self.assertEqual(result["modules"][0]["lineCoverage"], {"covered": 0, "missed": 0, "percent": 0.0})

    def test_build_result_requires_reports(self):
        with self.assertRaises(ValueError):
            summary.build_result(self.backend, "mvn verify")

    def test_check_result_detects_drift(self):
        write_module(self.backend, "payment-service", [{"tests": 2, "failures": 0, "errors": 0, "skipped": 0}], 1, 1)
        output = self.backend / "validation-results.json"
        actual = summary.build_result(self.backend, "mvn verify")
        output.write_text(json.dumps(actual), encoding="utf-8")
        self.assertEqual(summary.check_result(actual, output), 0)
        actual["total"]["tests"] = 99
        buffer = io.StringIO()
        with contextlib.redirect_stderr(buffer):
            status = summary.check_result(actual, output)
        self.assertEqual(status, 1)
        self.assertIn("total", buffer.getvalue())


if __name__ == "__main__":
    unittest.main()
