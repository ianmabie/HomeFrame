# Version 1.9 / code 10

Fullscreen photos show a 19sp local digital clock at the upper right with a translucent rounded black background and 14dp margins. The clock follows the system 12/24-hour format and timezone. Showing navigation hides the clock. Taps and swipes keep their normal photo behavior; the first gesture on a dimmed screen still only wakes it.

Cookbook and Meal Plan return to the last selected photo after 60 minutes without user input. Touches, swipes, page buttons, keyboard input and recipe search edits reset this deadline. Clock updates, downloads, polling and rendering do not. Photo rotation and Fit/Fill preferences, recipe search/category/selection, saved-preview position, and weekly page anchors remain available on return.

The return runs only while Frame is resumed. An open dialog, focused editor or ongoing touch gesture defers it until safe. Resuming after the deadline evaluates elapsed time immediately. Rotation and Activity recreation retain the monotonic input timestamp separately from weekly page anchors. Earlier session formats remain readable. The brightness idle and night schedules are independent and retain their existing preferences.

Host regressions compile production Android sources against API 23, then exercise the Activity render, input, timer and saved-state methods using deterministic clock and view shims. Run `tests/run_java_cache_tests.py` with `--work-dir`, the SDK/JDK environment, and optional recipe/library fixtures as described in the test harness. Physical display layout, HOME behavior, installation and reboot acceptance require separate device checks.
