"""Install the app and capture screens from the running Android app."""
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.offload.offloadx"
APK = Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
OUTPUT = Path("android-release")


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=50)


def find_view(resource_name):
    for _ in range(8):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/offloadx-window.xml")
            window = ET.fromstring(adb("shell", "cat", "/sdcard/offloadx-window.xml"))
            for node in window.iter("node"):
                if (
                    node.get("package") == PACKAGE
                    and node.get("resource-id", "").endswith(f":id/{resource_name}")
                ):
                    return node
        except (subprocess.CalledProcessError, ET.ParseError):
            pass
        time.sleep(1)
    raise RuntimeError(f"Could not find {resource_name} in the OffloadX preview")


def capture(filename, marker, tab=None):
    if tab:
        bounds = find_view(tab).get("bounds", "")
        left, top, right, bottom = map(int, re.findall(r"\d+", bounds))
        adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
    find_view(marker)
    png = adb("exec-out", "screencap", "-p")
    if not png.startswith(b"\x89PNG\r\n\x1a\n"):
        raise RuntimeError("Emulator did not return a PNG")
    (OUTPUT / filename).write_bytes(png)
    print(f"Verified {marker} and captured {filename}", flush=True)


def main():
    OUTPUT.mkdir(exist_ok=True)
    adb("install", "-r", str(APK))
    adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/com.example.offload.ui.main.MainActivity")
    capture("upload.png", "btnPairHub")
    capture("downloads.png", "etSearch", "navigation_download")
    capture("statistics.png", "tvNodeStatus", "navigation_stats")
    capture("profile.png", "tvUserEmail", "navigation_profile")


if __name__ == "__main__":
    main()
