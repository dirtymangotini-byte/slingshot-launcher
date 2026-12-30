import base64
import pathlib
import subprocess
import sys

PATCH = """ZGlmZiAtLWdpdCBhL3NjcmlwdHMvY2ktbmV3cy1maXhlcy1jaGVjay5weSBiL3NjcmlwdHMvY2ktbmV3cy1maXhlcy1jaGVjay5weQppbmRleCBkOTgyOGUwLi5iMDZlNzY4IDEwMDY0NAotLS0gYS9zY3JpcHRzL2NpLW5ld3MtZml4ZXMtY2hlY2sucHkKKysrIGIvc2NyaXB0cy9jaS1uZXdzLWZpeGVzLWNoZWNrLnB5CkBAIC01MTQsNyArNTE0LDcgQEAgZGVmIHNldF9mb250X3NjYWxlKHNjYWxlKToKIAogCiBkZWYgc2V0X2FyYWJpY19sb2NhbGUoKToKLSAgICBvdXQgPSBzaCgiY21kIiwgImxvY2FsZSIsICJzZXQtYXBwLWxvY2FsZXMiLCAiMCIsIFBLRywgIi0tbG9jYWxlcyIsICJhci1TQSIpCisgICAgb3V0ID0gc2goImNtZCIsICJsb2NhbGUiLCAic2V0LWFwcC1sb2NhbGVzIiwgUEtHLCAiLS11c2VyIiwgIjAiLCAiLS1sb2NhbGVzIiwgImFyLVNBIikKICAgICBqLmxvZygiTE9DQUxFIGFyLVNBIC0+ICIgKyBqLnNob3J0KG91dCwgMjAwKSkKIAogCkBAIC01NjgsNyArNTY4LDcgQEAgZGVmIG1haW4oKToKICAgICBjaGVja19zb3J0X2ZlZWRzKCItYXItcnRsIiwgaW50ZXJhY3RpdmU9RmFsc2UpCiAKICAgICBzaCgic2V0cHJvcCIsICJkZWJ1Zy5mb3JjZV9ydGwiLCAiMCIpCi0gICAgc2goImNtZCIsICJsb2NhbGUiLCAic2V0LWFwcC1sb2NhbGVzIiwgIjAiLCBQS0csICItLWxvY2FsZXMiLCAiIikKKyAgICBzaCgiY21kIiwgImxvY2FsZSIsICJzZXQtYXBwLWxvY2FsZXMiLCBQS0csICItLXVzZXIiLCAiMCIsICItLWxvY2FsZXMiLCAiIikKICAgICBqLmxvZygiRE9ORSIpCiAKIAo="""

pathlib.Path("/tmp/news_fix.patch").write_bytes(base64.b64decode(PATCH))
check = subprocess.run(["git", "apply", "--check", "/tmp/news_fix.patch"])
if check.returncode != 0:
    reverse = subprocess.run(["git", "apply", "--reverse", "--check", "/tmp/news_fix.patch"])
    if reverse.returncode == 0:
        print("Patch is already applied.")
        sys.exit(0)
    sys.exit(check.returncode)
result = subprocess.run(["git", "apply", "/tmp/news_fix.patch"])
sys.exit(result.returncode)
