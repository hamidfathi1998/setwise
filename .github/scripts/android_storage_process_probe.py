"""Prove persistence across two real processes of the dedicated shared test APK."""

import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[2]
    output = args.output.resolve()
    if output.is_relative_to(root) or output.exists():
        parser.error("Use a new output directory outside the repository")
    output.mkdir(parents=True)
    result = {"startedAt": datetime.now(timezone.utc).isoformat(), "serial": args.serial,
              "runId": str(uuid.uuid4()), "commands": [], "checks": []}
    adb = [args.adb, "-s", args.serial]

    def save():
        (output / "result.json").write_text(json.dumps(result, indent=2) + "\n")

    def run(label, command):
        started = time.monotonic()
        record = {"command": command, "startedAt": datetime.now(timezone.utc).isoformat()}
        result["commands"].append(record)
        save()
        process = subprocess.run(command, capture_output=True, text=True, timeout=60)
        (output / (label + ".log")).write_text(process.stdout + process.stderr)
        record.update(exitCode=process.returncode, elapsedSeconds=time.monotonic() - started,
                      finishedAt=datetime.now(timezone.utc).isoformat())
        save()
        process.check_returncode()
        return process.stdout + process.stderr

    target = None
    try:
        candidates = []
        allowed = {"ir.hfathi.setwise.shared", "ir.hfathi.setwise.shared.test"}
        for component, package in re.findall(r"^instrumentation:(\S+) \(target=(\S+)\)$",
                                             run("instrumentations", adb + ["shell", "pm", "list", "instrumentation"]), re.M):
            if component.split("/")[0] in allowed and package in allowed:
                candidates.append((component, package))
        if len(candidates) != 1:
            raise RuntimeError("Expected exactly one dedicated shared-module test instrumentation; do not target the product app")
        component, target = candidates[0]
        result.update(component=component, targetPackage=target)
        result["androidApi"] = run("android-api", adb + ["shell", "getprop", "ro.build.version.sdk"]).strip()
        result["androidAbi"] = run("android-abi", adb + ["shell", "getprop", "ro.product.cpu.abi"]).strip()
        for phase in ["write", "read"]:
            started = time.monotonic()
            case = {"name": "independent-process-" + phase}
            result["checks"].append(case)
            try:
                text = run(phase, adb + ["shell", "am", "instrument", "-w", "-r",
                           "-e", "class", "ir.hfathi.setwise.storage.AndroidStorageProcessProbe",
                           "-e", "sw013Phase", phase, "-e", "sw013RunId", result["runId"], component])
                if "INSTRUMENTATION_CODE: -1" not in text or not re.search(r"\bOK\s*\(1 test\)", text):
                    raise RuntimeError("Instrumentation did not report its one real test passing")
                if "FAILURES!!!" in text or "INSTRUMENTATION_FAILED" in text:
                    raise RuntimeError("Instrumentation reported failure")
                case["passed"] = True
            except Exception as error:
                case.update(passed=False, failure=str(error))
                raise
            finally:
                case["elapsedSeconds"] = time.monotonic() - started
                save()
            # Only this known test package is stopped. Its database is intentionally retained.
            run("stop-after-" + phase, adb + ["shell", "am", "force-stop", target])
        log = run("probe-logcat", adb + ["logcat", "-d", "-v", "brief", "-s", "SetWiseStorageProbe:I", "*:S"])
        pids = dict(re.findall(r"phase=(write|read) pid=(\d+) run=" + re.escape(result["runId"]), log))
        if set(pids) != {"write", "read"} or pids["write"] == pids["read"]:
            raise RuntimeError("Missing evidence of two distinct instrumentation process IDs")
        version = re.search(r"phase=read writer=\d+ reader=" + re.escape(pids["read"]) + r" sqlite=([\d.]+)", log)
        if not version:
            raise RuntimeError("Missing native SQLite version observation")
        result.update(passed=True, processIds=pids, sqliteVersion=version.group(1),
                      note="Normal process stop/restart, not power loss; synthetic data only in the dedicated test package")
    except Exception as error:
        result.update(passed=False, failure=str(error))
    finally:
        result["finishedAt"] = datetime.now(timezone.utc).isoformat()
        save()
        cases = result["checks"]
        if not result.get("passed") and all(case.get("passed") for case in cases):
            cases.append({"name": "probe-infrastructure", "passed": False,
                          "failure": result.get("failure", "Unknown probe failure"), "elapsedSeconds": 0})
        suite = ET.Element("testsuite", name="AndroidStorageProcessProbe", tests=str(len(cases)),
                           failures=str(sum(not case.get("passed") for case in cases)), errors="0", skipped="0")
        for case in cases:
            child = ET.SubElement(suite, "testcase", classname="AndroidStorageProcessProbe", name=case["name"],
                                  time=str(case.get("elapsedSeconds", 0)))
            if not case.get("passed"):
                ET.SubElement(child, "failure", message=case.get("failure", "Unfinished probe"))
        ET.ElementTree(suite).write(output / "TEST-android-storage-process.xml", encoding="utf-8", xml_declaration=True)
        save()
    print(json.dumps({key: value for key, value in result.items() if key not in ["commands"]}, indent=2))
    return 0 if result.get("passed") else 1


if __name__ == "__main__":
    raise SystemExit(main())
