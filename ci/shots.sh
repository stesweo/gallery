#!/bin/sh
# Runs on the emulator, sized like the Qin F21 Pro.
mkdir -p shots
adb shell wm size 480x640
adb shell wm density 240
adb install -g app/build/outputs/apk/release/*.apk
PKG=$(adb shell pm list packages | grep qingallery | head -1 | cut -d: -f2 | tr -d '\r')
adb shell appops set "$PKG" MANAGE_MEDIA allow
adb push media/Camera /sdcard/DCIM/ >/dev/null
adb push media/Screenshots /sdcard/Pictures/ >/dev/null
adb push media/Download /sdcard/ >/dev/null
for f in $(cd media && find . -type f | sed 's|^./||'); do
  case $f in Camera/*) p=DCIM/$f ;; Screenshots/*) p=Pictures/$f ;; *) p=$f ;; esac
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/$p" >/dev/null
done
sleep 20
shot() { sleep 3; adb exec-out screencap -p > "shots/$1.png"; }
key() { adb shell input keyevent "$1"; sleep 2; }
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  xy=$(python3 -I -c 'import re,sys
x=open("/tmp/ui.xml").read()
m=re.search(r"(?:text|content-desc)=\"%s\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"" % re.escape(sys.argv[1]),x)
if m:
    a,b,c,d=map(int,m.groups()); print((a+c)//2,(b+d)//2)' "$1")
  if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2; else echo "not found: $1"; fi
}
open_app() { adb shell am force-stop "$PKG"; adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 7; }
. ci/tour.sh
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
true
