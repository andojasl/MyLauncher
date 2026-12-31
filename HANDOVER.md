# Handover

MyLauncher is Olauncher with a swipeable Widgets page to the left of Home. The page holds a scrolling list of built-in panels and hosted app widgets. All five milestones of the build plan are done, each committed separately on branch `mylauncher`.

## Upstream starting point

- Repository: tanujnotes/Olauncher, branch `master`.
- Commit: `abef86ab39bfb0007515d54f712402dad44eb42b` (merge of PR #819, 2026-12-30).
- The git remote for it is named `upstream`. Merge later upstream changes with `git fetch upstream && git merge upstream/master`.

## Changes to the plan's assumptions

| Assumption | What happened | Why |
| --- | --- | --- |
| Name and ID defined in one place | applicationId `app.mylauncher` is set only in `app/build.gradle`, and the label "MyLauncher" only in `res/values/strings.xml`. Debug builds install as `app.mylauncher.debug`, from upstream's existing `.debug` suffix. | Upstream's accessibility config hardcoded `app.olauncher`, so the lock gesture would have broken silently. The config now reads the package names from a Gradle `resValue` derived from the same applicationId. |
| Keep the Gradle setup as is | Added a lint baseline (`app/lint-baseline.xml`) and the ViewPager2 1.1.0 dependency. Nothing else changed. | Upstream already failed `lintDebug` with 31 errors (NewApi, MissingTranslation, UnsafeImplicitIntentLaunch). The baseline records them, so only new issues fail. ViewPager2 was already on the classpath at 1.1.0-beta02 through Material; the explicit dependency only moves it to the stable 1.1.0. |
| Touch upstream files as little as possible | Upstream files changed: `HomeFragment.kt` (1 line plus imports), `MainActivity.kt` (1 `when` branch plus import), `Prefs.kt` (1 setting), `SettingsFragment.kt` and both `fragment_settings.xml` layouts (the Widgets page row), `nav_graph.xml` (start destination class). | The `MainActivity` branch cannot be avoided: a widget configure screen launched through `AppWidgetHost` can only return its result to `Activity.onActivityResult`. |
| Gesture table: the pager takes horizontal drags | The pager ignores touch input while Home is showing. A left to right swipe on Home triggers an animated page change instead of a drag that follows the finger. | ViewPager2 intercepts any horizontal move, even at the edge page, which would have broken the right to left swipe shortcut and caught diagonal swipes. This way Home's gestures behave exactly as upstream. |
| Back handled by the pager | The pager's and the Widgets page's Back handlers are registered in `onResume` and removed in `onPause`, not tied to the view lifecycle. | MainActivity's always-on Back handler is re-registered on every activity start and would otherwise sit on top and catch Back. |
| Widget removed when its app disappears | Only a real uninstall removes the item. If a provider is missing while its app is still installed, the item is kept as "Unavailable", hidden outside edit mode. | Disabled apps, storage that is not mounted yet, and providers that load late after a reboot are temporary. Deleting their widgets would lose the user's setup. |
| Work profile widgets optional | Not included. The picker lists the current user's providers only. | Supporting them means storing each widget's user in the saved file and handling locked profiles and quiet mode. That is not cheap. |
| Use the existing persistence if it fits | The item list is stored in `files/widget_items.json` with a small hand-written JSON codec. `Prefs` holds only the Widgets page setting. | `Prefs` stores only simple values. Android's own JSON classes are stubbed in JVM unit tests, so a hand-written codec keeps the model testable without a new dependency. |

Everything else matches the plan. That includes the full width single column, no Compose, Widgets left of Home with Home as the default, all upstream features kept, and a sideloaded debug build.

## Permissions

The final APK requests exactly the same permissions as upstream; the merged manifests were compared with `aapt2 dump permissions`:

- From upstream's manifest: `SET_WALLPAPER`, `EXPAND_STATUS_BAR`, `QUERY_ALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`, `INTERNET` (daily wallpaper only), `SET_ALARM`, `PACKAGE_USAGE_STATS`, `ACCESS_HIDDEN_PROFILES`.
- Merged in from AndroidX WorkManager, as upstream: `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, and the app's own `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

Hosting widgets uses the system consent dialog and needs no permission. The new code uses no Google Play services. Its only network calls are the Spending panel's (below); it adds no permission.

## Spending panel

Shows today's spending against a daily limit and this month's savings against that limit, from the MoneyBudy backend. The limit is the typed one (default 30.00) unless MoneyBudy sends `dailyLimitMinor`, which it does once an income is set there: that figure, MoneyBudy's daily allowance, then replaces the typed limit, and the settings field shows it locked under "Daily limit, from MoneyBudy". The typed limit is kept and returns if the income is cleared. The request is `GET /widget/spending?today=YYYY-MM-DD` on the deployment's `.convex.site` host, with `Authorization: Bearer <token>`. The token is the deployment's `WIDGET_TOKEN` Convex env var (at least 32 characters; generate it with `openssl rand -hex 32` and set it with `npx convex env set WIDGET_TOKEN ...` from `packages/backend`); the backend compares it in constant time. `WIDGET_USER_ID` must be set too, to the user id whose figures it returns: until both are set, every request gets 401, which the panel shows as "Token rejected" even with the right token. Amounts come in the currency the backend reports, which is the first live bank account's currency, else EUR; the daily limit is read in that currency.

It fetches only while the Widgets page is showing: when the page becomes visible and on a date or time zone change, at most every 15 minutes, and when Refresh is pressed, which skips the 15 minutes. No request of any kind starts within a minute of the previous one. The last response is cached in the panel's settings and shown with "Updated HH:mm" when a refresh fails; a cached response for another day is never shown. Tapping the panel opens MoneyBudy (`com.moneybudy.app`), or shows a toast when it is not installed.

The site URL, token and limit are panel settings in `files/widget_items.json` in plain text: private to the app, but readable with `run-as` on debug builds and included in Android backups. That was accepted because the token only reads this endpoint and is revoked by setting a new `WIDGET_TOKEN`.

## Widget apps tested (Pixel 9 API 36 emulator, google_apis image)

| Widget | What it covered | Result |
| --- | --- | --- |
| Settings Services, Battery | No configure screen, consent dialog, Cancel and Create, live updates | Pass |
| Clock, Stopwatch | No configure screen | Pass |
| Clock, Digital | Configure screen, reconfigure from edit mode, reboot restore | Pass |
| Contacts, Individual contact | Configure screen; Back and Home in it; process death and force stop during it | Pass |
| Contacts, Favorite contacts | Scrolling list: list scroll, hand-off to the page at the list end, right to left drag back to Home, long press, edit mode | Pass |
| YouTube Music, Now Playing | Uninstall while visible and while in the background | Pass |
| Google Calendar, Schedule | Intended scrolling list test | Not possible: needs a Google account |

## Known issues

- **Accessibility:** TalkBack has no scroll action from Home to Widgets, because the pager ignores input on Home. From Widgets, the pager's own action returns to Home.
- **Disabling an app:** this removes its widgets, because Android itself deletes the bindings on disable. Re-enabling does not bring them back.
- **Pin requests:** "Add to home screen" requests for widgets from other apps still show upstream's "Widgets are not supported" toast. Adding them to the Widgets page would be a small follow-up in `PinItemActivity`.
- **Widget picker height:** the picker is capped at 70% of the screen height. With the status bar hidden, a dialog as tall as the screen registered taps one status bar height below where it drew, so tapping one app opened the next. The root cause is in upstream's dialog and window handling, and other tall upstream dialogs may show the same offset.
- **Hardware keyboard:** the End key in a focused note can move focus into the pager and switch the page to Home. This comes from ViewPager2's focus handling and only affects a hardware keyboard.
- **Configure screens that ask for a permission:** if a widget's configure screen first asks for a permission of its own, the widget can report "cancelled". Contacts did this the first time. The launcher then correctly adds nothing; adding the widget again works.
- **After reinstalling the launcher:** for example after `adb install -r`, hosted widgets show their "Loading" layout until the widget's app sends its next update. The Battery widget was seen doing this. After a force stop or a reboot they restore with content straight away.
- **Lint:** two of the baselined upstream warnings no longer fire (110 to 108). This is harmless, and the cause was not traced.

## Not verified without the GrapheneOS phone

See `TESTING.md` for the full checklist; items marked "phone only" are the ones below.

- Behaviour on GrapheneOS in general: no Play services, the accessibility service for double tap to lock, Private Space and work profile apps in the drawer.
- A calendar agenda widget with a scrolling list (for example Etar) on a real touch screen.
- Whether the tall dialog tap offset happens on the phone.
- Widgets whose provider loads late after a reboot, and storage that is not mounted yet. The "Unavailable" state and its rebuild when the provider returns were checked by code and unit tests only.
- An app update that removes a widget.
- Devices below Android 12 (API 24 to 30): the older size reporting path and the picker without widget descriptions are behind version checks but were not run.
- Rotation: phones are locked to portrait as upstream, so only tablets rotate.
- Date panel updates at midnight and on a time zone change.
- Spending panel against the live MoneyBudy backend (the route was not deployed when the panel was written).
