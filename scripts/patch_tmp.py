p = 'scripts/ci-news-fixes-check.py'
s = open(p).read()
old = '''    sh("am", "start", "-W", "-n", ACTIVITY, timeout=25)
    j.wait_resumed("SlingshotNewsActivity", 20, "news panel")
'''
new = '''    # The news activity is not exported. Start the launcher as home, then use the debug
    # receiver's open_news hook, which opens the panel by the normal app path.
    sh("input", "keyevent", "KEYCODE_HOME")
    deadline = time.time() + 25
    while time.time() < deadline:
        if "LawnchairLauncher" in j.resumed():
            break
        time.sleep(0.7)
    sh(
        "am", "broadcast", "-a", "app.lawnchair.slingshot.DEBUG",
        "--es", "command", "open_news",
        "-n", f"{PKG}/app.lawnchair.slingshot.perf.SlingshotDebugReceiver",
        timeout=25,
    )
    j.wait_resumed("SlingshotNewsActivity", 25, "news panel")
'''
assert old in s, 'open_panel start block not found'
open(p, 'w').write(s.replace(old, new))
print('patched open_panel')
