import argparse
import datetime
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

LIMITS = "Test results and JaCoCo line coverage do not certify frontend integration, AI quality, provider acceptance or production SLOs."
DEFAULT_COMMAND = ".\\mvnw.cmd -B -ntp clean verify"


def java_version():
    try:
        result = subprocess.run(["java", "-version"], capture_output=True, text=True, check=False)
        match = re.search(r'version "([^"]+)"', result.stderr or result.stdout)
        return match.group(1) if match else "unknown"
    except OSError:
        return "unknown"


def parse_surefire(module_dir):
    reports = sorted((module_dir / "target" / "surefire-reports").glob("TEST-*.xml"))
    if not reports:
        raise ValueError(f"No Surefire reports in {module_dir}")
    totals = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
    for report in reports:
        root = ET.parse(report).getroot()
        for key in totals:
            totals[key] += int(root.attrib.get(key, "0"))
    return totals


def parse_jacoco(module_dir):
    report = module_dir / "target" / "site" / "jacoco" / "jacoco.xml"
    if not report.is_file():
        raise ValueError(f"Missing JaCoCo report in {module_dir}")
    root = ET.parse(report).getroot()
    for counter in root.findall("counter"):
        if counter.attrib.get("type") == "LINE":
            covered = int(counter.attrib["covered"])
            missed = int(counter.attrib["missed"])
            total = covered + missed
            percent = round(100 * covered / total, 1) if total else 0.0
            return {"covered": covered, "missed": missed, "percent": percent}
    raise ValueError(f"No LINE counter in {report}")


def discover_modules(backend_dir):
    candidates = [backend_dir / "common-library"]
    services = backend_dir / "services"
    if services.is_dir():
        candidates.extend(sorted(path for path in services.iterdir() if path.is_dir()))
    return [path for path in candidates if (path / "target" / "site" / "jacoco" / "jacoco.xml").is_file()]


def build_result(backend_dir, command):
    modules = discover_modules(backend_dir)
    if not modules:
        raise ValueError("No built modules found; run Maven verify before generating validation results")
    entries = []
    total = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
    for module_dir in modules:
        counts = parse_surefire(module_dir)
        for key in total:
            total[key] += counts[key]
        entries.append({"module": module_dir.name, **counts, "lineCoverage": parse_jacoco(module_dir)})
    entries.sort(key=lambda entry: entry["module"])
    success = total["failures"] == 0 and total["errors"] == 0 and total["tests"] > 0
    now = datetime.datetime.now(datetime.timezone.utc)
    return {
        "date": now.date().isoformat(),
        "command": command,
        "java": java_version(),
        "mavenResult": "BUILD SUCCESS" if success else "BUILD FAILURE",
        "completedAtUtc": now.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "total": total,
        "modules": entries,
        "limits": LIMITS,
    }


def check_result(actual, path):
    expected = json.loads(path.read_text(encoding="utf-8"))
    differences = []
    for key in ("mavenResult", "total", "modules", "limits"):
        if actual[key] != expected.get(key):
            differences.append(key)
    if not differences:
        print(f"Validation results match {path}")
        return 0
    print(f"Validation results differ from {path}: {', '.join(differences)}", file=sys.stderr)
    return 1


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--backend", type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument("--output", type=Path)
    parser.add_argument("--command", default=DEFAULT_COMMAND)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    output = args.output or args.backend / "docs" / "rapport" / "validation-results.json"
    result = build_result(args.backend, args.command)
    if args.check:
        return check_result(result, output)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Wrote {output}: {result['total']['tests']} tests, {result['mavenResult']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
