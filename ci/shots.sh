#!/bin/sh
# Runs on the emulator, sized like the Qin F21 Pro.
mkdir -p shots
adb shell wm size 480x640
adb shell wm density 240
adb install -g app/build/outputs/apk/debug/*.apk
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
shot() { sleep 4; adb exec-out screencap -p > "shots/$1.png"; }
tap() { # tap the first element whose text is $1
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  xy=$(python3 -I -c 'import re,sys
x=open("/tmp/ui.xml").read()
m=re.search(r"(?:text|content-desc)=\"%s\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"" % re.escape(sys.argv[1]),x)
if m:
    a,b,c,d=map(int,m.groups()); print((a+c)//2,(b+d)//2)' "$1")
  [ -n "$xy" ] && adb shell input tap $xy || echo "not found: $1"
}
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 15
shot 01-home
adb shell input keyevent KEYCODE_DPAD_DOWN; adb shell input keyevent KEYCODE_DPAD_DOWN; shot 02-home-keypad
adb shell input keyevent KEYCODE_3; shot 03-folders
adb shell input keyevent KEYCODE_MENU; shot 04-folders-menu
adb shell input keyevent KEYCODE_BACK; sleep 2
tap Favourites; shot 05-favourites
adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_1; sleep 2
tap Videos; shot 06-videos
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell input tap 80 420; shot 07-viewer
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell input swipe 80 420 80 420 900; shot 08-selection
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_MENU; sleep 2; tap Settings; shot 09-settings
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
true
