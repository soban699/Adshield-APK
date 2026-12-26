# AdShield for Android

A standalone ad blocker app.

* **System-wide blocking (main screen):** a local VPN captures DNS lookups only and answers "not found"
  for ~55k ad/tracker domains (EasyList, EasyPrivacy, uBlock). Works in every app and browser. Nothing leaves the phone.
* **Page protection (optional screen):** pop-up/click-hijack guard, in-player ad skipper, YouTube ad engine and
  cookie-wall remover from the extension. These must see page content, so they run in AdShield's protected browser.

## Build the APK (no Android Studio needed)
1. Create a GitHub repo and upload the contents of this folder (keep the hidden `.github` folder).
2. Actions tab -> run **Build APK** -> download the `AdShield-apk` artifact.
3. Copy `app-debug.apk` to your phone and install it (allow "install unknown apps").

Or open the folder in Android Studio and press Run / `gradle assembleDebug`.

Update lists: from the parent folder run `python3 tools/build_filters.py --download && python3 tools/make_android.py`.
