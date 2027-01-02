open_app; shot 01-home
key KEYCODE_DPAD_RIGHT; shot 02-home-keypad
key KEYCODE_DPAD_CENTER; shot 03-video
key KEYCODE_DPAD_RIGHT; shot 04-next-by-key
key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_RIGHT; shot 05-photo-by-key
key KEYCODE_DPAD_DOWN; shot 06-bar-by-key
key KEYCODE_BACK; shot 07-back-on-grid
open_app; key KEYCODE_3; shot 08-folders
key KEYCODE_DPAD_CENTER; shot 09-album
adb shell input swipe 80 180 80 180 900; shot 10-selection
open_app; key KEYCODE_3; tap Favourites; shot 11-favourites
open_app; adb shell input swipe 80 180 80 180 900; shot 12-home-selection
open_app; key KEYCODE_MENU; tap Settings; shot 13-settings
tap "Folders and photos"; shot 14-settings-library
