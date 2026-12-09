# MyLauncher
Dependency-free Android launcher (Kotlin, minSdk 26).

## Build
- Android Studio: File > Open this folder, let Gradle sync, press Run.
- Or push to GitHub: Actions builds the APK (`.github/workflows/build.yml`), download it from the run's Artifacts.
- After install: Settings > Apps > Default apps > Home app > MyLauncher.

## Features
Home: clock, 12/24h, date, battery, dock (5), most-used row, widgets (add/configure/remove), wallpaper picker, phone and camera shortcuts, long-press menu.
Drawer: grid or list, 3-6 columns, 6 icon sizes, labels toggle, sort A-Z / Z-A / most used, live search, Enter launches single match, web search fallback and button, slide animation.
App menu: add/remove dock, hide, app info, uninstall. Hidden apps manager. Usage counting.
Gestures: swipe up drawer, swipe down notifications, double-tap settings, back/home closes drawer.
Theme: system/light/dark, 6 accents. Auto refresh on install/uninstall. Settings screen, reset, set-default shortcut.
