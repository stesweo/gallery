open_app; shot 01-home
adb shell input swipe 240 500 240 150 300; shot 02-home-scrolled
open_app; key KEYCODE_MENU; shot 03-home-menu
key KEYCODE_BACK; key KEYCODE_3; shot 04-folders
tap Videos; shot 05-album
key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_CENTER; shot 06-video
open_app; adb shell input tap 80 230; sleep 2; shot 07-photo
key KEYCODE_DPAD_RIGHT; shot 08-photo-after-right
key KEYCODE_MENU; shot 09-viewer-menu
open_app; adb shell input swipe 80 230 80 230 900; shot 10-selection
open_app; key KEYCODE_MENU; tap "Sort and layout"; shot 11-sort
open_app; key KEYCODE_STAR; shot 12-search
open_app; key KEYCODE_3; tap Trash; shot 13-trash
open_app; key KEYCODE_MENU; tap Settings; shot 14-settings
tap "Folders and photos"; shot 15-settings-library
