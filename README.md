# NEXUS MULTI-TOUCH PRO

## Input limits
- Engine: AccessibilityService.dispatchGesture(). Strokes inside ONE gesture that start at time 0 are simultaneous pointers.
- Maximum per gesture: GestureDescription.getMaxStrokeCount() (10). 11-100 points are sent as consecutive batches: NOT simultaneous.
- Injecting events into other apps otherwise needs INJECT_EVENTS (system signature permission). Not used.
- A target app or the device may handle fewer than 10 pointers, or ignore injected input.
- "ok" counts gestures Android reported completed. It does not prove the target app reacted.

## Build
Android Studio: open the folder, then Build > Build APK(s).
GitHub: push all files (including .github/workflows/build.yml), open Actions, download nexus-apk.

## Use
1. Install, then enable the service under Accessibility. If blocked: App info > menu > Allow restricted settings.
2. Add points, drag them, set repetitions and delay, press Apply, then the play button on the panel.
3. Emergency stop: volume down.

## Test on a real device
Enable Developer options > Pointer location, run 10 points and check the pointer count shown.

Status: not compiled or device-tested yet.

## v1.1 additions
- First-launch disclosure dialog (needed for Play review), explaining the Accessibility Service use.
- Hold duration per touch, start countdown, auto-stop timer, infinite repetitions (0).
- Presets: grid 100, circle 24, line 20. Three save/load slots. Last run result is stored.
- 👁 button on the floating panel shows or hides the markers.
