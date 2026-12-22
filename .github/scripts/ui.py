#!/usr/bin/env python3
"""Tiny adb/uiautomator helper used only by the temporary Gboard reference workflow."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def adb(*args, check=True):
    p = subprocess.run(["adb"] + list(args), stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    if check and p.returncode != 0:
        raise RuntimeError("adb failed: %s\n%s" % (" ".join(args), p.stdout))
    return p.stdout


def dump():
    for _ in range(5):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
            data = adb("exec-out", "cat", "/sdcard/ui.xml")
            if data.lstrip().startswith("<?xml"):
                return ET.fromstring(data)
        except Exception:
            pass
        time.sleep(1)
    raise RuntimeError("could not dump UI")


def nodes(root):
    for n in root.iter("node"):
        a = n.attrib
        yield a.get("text", ""), a.get("content-desc", ""), a.get("resource-id", ""), a.get("class", ""), a.get("bounds", "")


def center(bounds):
    nums = list(map(int, re.findall(r"\d+", bounds)))
    return (nums[0] + nums[2]) // 2, (nums[1] + nums[3]) // 2


def main():
    cmd = sys.argv[1]
    if cmd == "list":
        for t, d, rid, cls, b in nodes(dump()):
            if t or d:
                print(repr(t), "|", repr(d), "|", rid, "|", cls, "|", b)
    elif cmd == "screenshot":
        name = sys.argv[2] if len(sys.argv) > 2 else "screen"
        out = os.path.join(os.environ.get("RUNNER_TEMP", "/tmp"), name + ".png")
        with open(out, "wb") as f:
            p = subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
            f.write(p.stdout)
        print("saved", out)
    elif cmd in ("tap", "tapdesc"):
        want = sys.argv[2]
        exact = len(sys.argv) > 3 and sys.argv[3] == "exact"
        for t, d, rid, cls, b in nodes(dump()):
            val = t if cmd == "tap" else d
            if (exact and val == want) or (not exact and want.lower() in val.lower()):
                x, y = center(b)
                print("tap", repr(val), x, y)
                adb("shell", "input", "tap", str(x), str(y))
                return
        print("not found:", want)
        sys.exit(2)
    elif cmd == "wait":
        want = sys.argv[2].lower()
        deadline = time.time() + (float(sys.argv[3]) if len(sys.argv) > 3 else 15)
        while time.time() < deadline:
            for t, d, rid, cls, b in nodes(dump()):
                if want in t.lower():
                    print("found", repr(t))
                    return
            time.sleep(1)
        print("timeout waiting for", want)
        sys.exit(3)
    elif cmd == "subtypes":
        print(adb("shell", "dumpsys", "input_method"))
    elif cmd == "keyevent":
        adb("shell", "input", "keyevent", sys.argv[2])


if __name__ == "__main__":
    main()
