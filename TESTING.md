# Manual test checklist

Run on the GrapheneOS phone after installing the debug build (`README.md`, Build and install). Items marked **(phone only)** could not be checked on the emulator. Everything else passed on a Pixel 9 API 36 emulator and is worth repeating once on the phone.

## Install and setup

- [ ] MyLauncher installs next to Olauncher (if installed) and both appear as home app choices.
- [ ] Setting MyLauncher as the home app works; Home shows the clock, date and home apps as in Olauncher.
- [ ] **(phone only)** No Google Play services prompt or crash on first launch.

## Upstream features (should behave exactly as Olauncher)

- [ ] Swipe up opens the app drawer; search and launching apps work.
- [ ] Swipe down expands the notification shade.
- [ ] Right to left swipe on Home opens the swipe left app (Camera by default).
- [ ] Long press on Home opens Settings.
- [ ] Double tap to lock works once enabled (accessibility service on API 28+, device admin below). **(phone only)** Check GrapheneOS lets you enable the MyLauncher accessibility service.
- [ ] Home app slots launch apps; long press on a slot opens the app picker; renaming works.
- [ ] Hidden apps, themes, text size, alignment and status bar settings work.
- [ ] Clock tap opens the alarm app; date tap opens the calendar.
- [ ] Daily wallpaper (uses network, as upstream) still works if enabled.
- [ ] **(phone only)** Private Space and work profile apps show in the drawer as upstream.

## Pager

- [ ] Left to right swipe on Home slides to the Widgets page.
- [ ] Right to left drag on Widgets returns to Home.
- [ ] Back on Widgets returns to Home; Back on Home does nothing.
- [ ] Home button from Widgets, from an app, or from Settings lands on Home.
- [ ] Settings > Gestures shows "Widgets page On"; the swipe right row is greyed with "Opens Widgets page" and ignores taps.
- [ ] Turning "Widgets page" Off: the swipe right row becomes active again, and left to right on Home opens the swipe right app (Phone by default). Turning it back On restores the page.
- [ ] Opening an app from Widgets and pressing Home lands on Home; returning via Recents is not possible (launcher is excluded from Recents, as upstream).
- [ ] **(phone only)** With TalkBack, note that Home has no scroll action to reach Widgets (known limitation).

## Widgets page: panels and edit mode

- [ ] Empty page shows one line: "Long press or tap here to add a panel or widget".
- [ ] Tap the line or long press empty space: edit mode shows Add and Done.
- [ ] Add > Quick note and Add > Date and battery both add a row.
- [ ] Outside edit mode no controls, cards or backgrounds show.
- [ ] Typing in the note works; long press on the note selects text and does not enter edit mode.
- [ ] Date and battery panel matches Home's date format and battery level; its edit mode Settings toggles the battery.
- [ ] In edit mode: Up/Down reorder (disabled at the ends), Shorter/Taller resize (stop at the minimum and at screen height), Remove removes (a note with text asks first).
- [ ] In edit mode, taps and typing on items are blocked.
- [ ] Back leaves edit mode first, then returns Home; Done leaves edit mode; leaving the page leaves edit mode.
- [ ] Tapping a note at the bottom of a long list keeps the cursor above the keyboard while typing new lines.
- [ ] Order, heights and note text survive force stop (Settings > Apps > MyLauncher > Force stop) and a reboot.

## Widgets page: app widgets

- [ ] Add > App widget opens the picker, grouped by app, with labels and previews.
- [ ] First bind of a widget shows the system consent dialog. Cancel: no row appears. Create: the widget appears.
- [ ] A widget without configuration (e.g. a battery or clock widget) adds directly and keeps updating while visible.
- [ ] A widget with a configure screen shows it; finishing adds the widget; Back or Home in the configure screen adds nothing.
- [ ] Edit mode shows Settings for reconfigurable widgets and reopens their configure screen.
- [ ] **(phone only)** A calendar agenda widget with a scrolling list (e.g. Etar): vertical drag scrolls the list, at the list end the page scrolls, a right to left drag on it returns Home, and a long press on it does not enter edit mode.
- [ ] Widget resize respects the widget's minimum height.
- [ ] Widgets come back after a reboot and keep updating.
- [ ] Uninstalling a widget's app while Widgets is visible removes its row without a crash; same when the launcher was in the background.
- [ ] Disabling a widget's app removes its row: Android itself deletes the widget binding on disable (seen on the emulator), so it does not come back on re-enable.
- [ ] **(phone only)** After a reboot, widgets whose provider loads late are not lost (they may briefly show as Unavailable in edit mode and return on their own).
- [ ] **(phone only)** An app update that drops its widget: the row shows as Unavailable in edit mode and can be removed.
- [ ] **(phone only)** "Add to home screen" for a widget from inside another app shows "Widgets are not supported" (upstream behaviour, unchanged).
- [ ] **(phone only)** Work profile widgets are not offered in the picker (not supported).
- [ ] **(phone only)** Tapping near the bottom of the widget picker opens the item you tapped (an offset bug was seen with tall dialogs on the emulator; the picker is capped at 70% height to avoid it).
