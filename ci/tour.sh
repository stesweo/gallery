open_app; key KEYCODE_DPAD_DOWN; shot 01-first-arrow
key KEYCODE_DPAD_CENTER; shot 02-video-by-ok
key KEYCODE_DPAD_CENTER; shot 03-after-ok-pause
key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_RIGHT; shot 04-photo-by-arrows
key KEYCODE_DPAD_DOWN; shot 05-into-buttons
key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_CENTER; shot 06-favourited
key KEYCODE_MENU; shot 07-viewer-menu
key KEYCODE_BACK; key KEYCODE_BACK; shot 08-back-on-same-photo
open_app; key KEYCODE_3; shot 09-folders
key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_CENTER; shot 10-videos-album
key KEYCODE_BACK; key KEYCODE_1; shot 11-photos-by-1
key KEYCODE_MENU; shot 12-menu-key
open_app; key KEYCODE_DPAD_DOWN; adb shell input keyevent --longpress KEYCODE_DPAD_CENTER; sleep 2; shot 13-selecting
key KEYCODE_DPAD_RIGHT; shot 14-selected-and-moved
key KEYCODE_BACK; key KEYCODE_3; key KEYCODE_DPAD_RIGHT; shot 15-second-album
adb shell input keyevent --longpress KEYCODE_DPAD_CENTER; sleep 2; shot 16-album-selected
open_app; key KEYCODE_MENU; key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_CENTER; shot 17-settings
