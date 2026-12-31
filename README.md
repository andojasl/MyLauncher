# MyLauncher

MyLauncher is a modified fork of [Olauncher](https://github.com/tanujnotes/Olauncher) by Tanuj, licensed under GPL-3.0 like the original. It adds a swipeable Widgets page to the left of the home screen.

Forked from upstream `master` at commit `abef86ab39bfb0007515d54f712402dad44eb42b`. The applicationId is `app.mylauncher` (`app.mylauncher.debug` for debug builds), so it installs next to Olauncher. The Kotlin package and namespace are still `app.olauncher`.

## Build and install

Requirements: JDK 17 and the Android SDK (platform 36). No Google Play services are needed at build time or run time.

```sh
./gradlew assembleDebug                       # app/build/outputs/apk/debug/app-debug.apk
./gradlew lintDebug testDebugUnitTest         # the checks every change must pass
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On the phone, enable USB debugging, install with adb as above, then press Home and pick MyLauncher, or set it under Settings > Apps > Default apps > Home app. `adb shell cmd package set-home-activity app.mylauncher.debug/app.olauncher.MainActivity` does the same from the computer.

### Release and Obtainium

Signed release builds install as `app.mylauncher`, next to the debug build. The signing key is kept outside the repo; `app/build.gradle` reads it from `~/.gradle/gradle.properties` (`MYLAUNCHER_STORE_FILE`, `MYLAUNCHER_STORE_PASSWORD`, `MYLAUNCHER_KEY_ALIAS`, `MYLAUNCHER_KEY_PASSWORD`). Without those properties the release APK is built unsigned. Every release must be signed with the same key, or Android refuses the update.

To publish a release, bump `versionCode` and `versionName` in `app/build.gradle`, then:

```sh
./gradlew lintDebug testDebugUnitTest assembleRelease
cp app/build/outputs/apk/release/app-release.apk MyLauncher-vX.Y.Z.apk
gh release create vX.Y.Z MyLauncher-vX.Y.Z.apk --title vX.Y.Z
```

The tag must equal `versionName`, because Obtainium compares the two. In Obtainium, add the GitHub repository URL.

Lint runs against `app/lint-baseline.xml`, which records the 31 errors upstream already had at the fork point. New issues still fail the build. Do not regenerate the baseline to hide them.

## Where things live

| Package | Contents |
| --- | --- |
| `app.olauncher.pages` | The pager: `Page` (ordered page list), `PagesAdapter`, `PagerFragment` |
| `app.olauncher.widgets` | `WidgetsFragment` (the Widgets page and edit mode), `WidgetItemStore` (persistence) |
| `app.olauncher.widgets.model` | Pure Kotlin model, JSON codec, sizing, add flow and reconcile logic, all unit tested |
| `app.olauncher.widgets.panels` | The `Panel` interface, the `Panels` registry and the built-in panels |
| `app.olauncher.widgets.hosted` | `AppWidgetHost` wrapper, host view, widget picker and add flow |

The Widgets page items are stored in `files/widget_items.json` inside the app's data directory.

## Adding a page

Pages come from the `Page` enum in `app/src/main/java/app/olauncher/pages/Page.kt`. Declaration order is the on-screen order, left to right, and `Page.DEFAULT` (Home) is where the launcher lands.

1. Write a `Fragment` for the page (extend `app.olauncher.ui.BaseFragment`).
2. Add one entry to `Page`, for example `NEWS({ true }, ::NewsFragment)`. The first argument decides when the page is shown; add a field to `PageSettings` and a pref if it needs an on/off setting.
3. Never reorder or rename existing entries without thought: `itemId` is the ordinal and is used to match restored fragments.

The pager only takes drags while a page other than Home is showing, so Home keeps all its upstream gestures. A page to the right of Home would need its own way in, like the left to right swipe that `HomeFragment.openSwipeRightApp` turns into `showPage(Page.WIDGETS)`.

## Adding a panel

A panel is one class plus one line in the registry.

1. Create an `object` implementing `app.olauncher.widgets.panels.Panel` next to `QuickNotePanel.kt`:
   - `id`: stored in the saved file, so never rename it.
   - `title`: string resource shown in the Add menu and edit mode.
   - `defaultHeightDp`, and optionally `minHeightDp`.
   - `createView(context, settings)`: build the view. Read saved values with `settings["key"]` and save changes with `settings.put("key", value)`; saves are batched.
   - Optional: `hasSettings` and `showSettings(...)` for a settings action in edit mode, and `confirmRemoval(...)` to ask before removal.
2. Add it to `Panels.all` in `Panels.kt`.
3. Put strings in `res/values/strings_widgets.xml`. Panels must not add permissions or network access. The one exception is `SpendingPanel`, which reads the user's own MoneyBudy backend over HTTPS, only while the Widgets page is showing, through the `INTERNET` permission upstream already declares for the daily wallpaper.

Register any broadcast receiver in the view's `onAttachedToWindow` and unregister it in `onDetachedFromWindow`, as `DateBatteryPanel` does.

The original Olauncher README follows.

---

![Olauncher](https://repository-images.githubusercontent.com/278638069/db0acb80-661b-11eb-803e-926cae5dccb4)


# Olauncher | Minimal AF Launcher
AF stands for Ad-Free! :D

[<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png"
    alt="Get it on Play Store"
    height="80" align="middle">](https://play.google.com/store/apps/details?id=app.olauncher)
[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png"
    alt="Get it on F-Droid"
    height="80" align="middle">](https://f-droid.org/packages/app.olauncher)
[<img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroidButtonGreyBorder_nofont.png"
    alt="Get it on IzzyOnDroid"
    height="54" hspace="13" align="middle">](https://apt.izzysoft.de/packages/app.olauncher)

#### Install using [Play Store,](https://play.google.com/store/apps/details?id=app.olauncher) [F-Droid,](https://f-droid.org/packages/app.olauncher) [IzzyOnDroid](https://apt.izzysoft.de/packages/app.olauncher) or the [latest APK.](https://github.com/tanujnotes/Olauncher/releases/)

To maintain the simplicity of the launcher, a few niche features are available but hidden.

Please check out the **[About](https://tanujnotes.substack.com/p/olauncher-minimal-af-launcher?utm_source=github)** page in the Olauncher settings for a complete list of features and **FAQs**.

### Open the app drawer without swiping

Press the Menu key on the home screen. In a key mapper or automation app, start an activity with action `app.olauncher.action.OPEN_APP_DRAWER` and package `app.olauncher`. For debug builds, use `app.olauncher.debug` as the package and action prefix.

##

License: [GNU GPLv3](https://www.gnu.org/licenses/gpl-3.0.en.html)

Developer: [@tanujnotes](https://x.com/tanujnotes)

##

### Other apps from team Olauncher:

- [Pro Launcher](https://play.google.com/store/apps/details?id=app.prolauncher) - Pro version of Olauncher with extra features like widgets, weather, folders, etc.

- [Note to Self](https://play.google.com/store/apps/details?id=com.makenotetoself) - Free and [open source](https://github.com/jeerovan/ntsapp) notes app with chat like interface and end-to-end encryption.

- [Pentastic](https://play.google.com/store/apps/details?id=app.pentastic) - Free and [open source](https://github.com/tanujnotes/Pentastic). A minimal tasks, notes and reminders app.

- [Supernova](https://github.com/tanujnotes/Supernova) - Free and [open source](https://github.com/tanujnotes/Supernova) alternative of Nova Launcher.

##

Thank you!
