# metro tv launcher

A fast Windows Phone style home screen for Android TV. Plain Java, no libraries, under 200 KB.

| | |
|---|---|
| ![Home](screenshots/home.png) | ![Tonight](screenshots/tonight.png) |
| ![Trending](screenshots/trending.png) | ![Hold OK to edit a tile](screenshots/edit.png) |
| ![All apps](screenshots/all-apps.png) | ![Launcher settings](screenshots/settings.png) |

## Install

Needs Android 9 or later and ADB. Only tested on a Mi TV Stick. Get the APK from [Releases](https://github.com/pro-khar/metro-tv-launcher/releases).

```bash
adb connect <tv-ip>:5555
adb install metro-tv-launcher.apk
adb shell pm grant dev.prakhar.metro android.permission.READ_TV_LISTINGS   # shows on tiles
./scripts/make-metro-home.sh <tv-ip>:5555                                  # make it the home screen
```

The last step turns off Google's launcher. Run `./scripts/restore-google-home.sh <tv-ip>:5555` **before** uninstalling, or the TV has no home screen.

Hold OK on a tile to move, resize or unpin it.

## Build

`./build.sh` makes `out/metro.apk`. Needs a JDK, Android SDK platform 36 and build tools 36.0.0.

## Credits

[Selawik](assets/OFL-Selawik.txt) (OFL), [Modern UI Icons](assets/ICONS-LICENSE.txt) (CC BY-ND 3.0), Simple Icons (CC0). App names, logos and artwork belong to their owners. Not affiliated with any of them.
