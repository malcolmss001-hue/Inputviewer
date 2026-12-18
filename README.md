# Joystick Viewer

A visual-only overlay for eFootball Mobile: it shows where your thumb actually
is relative to the joystick zone (a ring + dot, with the ring highlighting at
full tilt — same cue as your Joystick Boost preview widget), using Shizuku to
read raw touch events. **It never injects or alters input** — it only reads
`getevent` output and draws on top. Safe to run alongside Joystick Boost or by
itself.

## How it works

1. `UserService` runs inside the process Shizuku grants shell privilege to.
   It runs `getevent -lp` once to auto-detect your touchscreen's input device
   and coordinate range, then streams `getevent -l <device>` output back to
   the app over AIDL.
2. `OverlayService` scales those raw coordinates into screen pixels and
   updates a full-screen, **non-touchable** overlay view (`FLAG_NOT_TOUCHABLE`
   — taps pass straight through to the game).
3. `MainActivity` is just setup/calibration: Shizuku permission, overlay
   permission, where the ring sits, its radius, and the full-tilt threshold.

## Building in AndroidIDE

1. Copy the `JoystickInputViewer` folder into your projects directory (same
   place you keep `EFootballJoystickBoost`), e.g.
   `/storage/internal_new/project/JoystickInputViewer`.
2. Open it in AndroidIDE and let Gradle sync. If your AndroidIDE's bundled
   Gradle/AGP doesn't match the versions in `build.gradle` / the root
   `build.gradle` plugin block (AGP 8.2.2, Kotlin 1.9.22), lower them to
   whatever AndroidIDE already uses for your other projects — it's the same
   adjustment you'd make for any new project there.
3. Build the debug APK and install it, same as your other projects.

## First-time setup on the phone

1. Install and open the **Shizuku** app. Start its service (you already have
   this set up for wifi debugging / adb from the phone, so it should start
   the same way you start it for Joystick Boost).
2. Open Joystick Viewer → **Request Shizuku permission** → approve the
   prompt.
3. **Grant overlay permission** when asked.
4. Drag inside the preview box to put the ring roughly where eFootball draws
   its own joystick (bottom-left by default, matching your 143px radius from
   Joystick Boost). Use the sliders for radius and full-tilt threshold.
5. **Start overlay**, then switch to eFootball.

## Calibrating axes

Raw digitizer coordinates don't always line up with on-screen X/Y — it
depends on the device/kernel. After starting the overlay:

- If the dot moves **sideways** when you swipe up/down (or vice versa),
  check **Swap X/Y axes**.
- If the dot moves **opposite** your finger on one axis, check the matching
  **Invert X** / **Invert Y** box.

These three checkboxes take effect immediately the next time you start the
overlay (stop and start again after changing one).

## If "Couldn't find a touchscreen input device" shows up

`UserService.detectTouchDevice()` parses `getevent -lp` looking for
`ABS_MT_POSITION_X`/`Y` (or `ABS_X`/`Y` on older single-touch panels). Some
kernels label things slightly differently. Run `adb shell getevent -lp`
yourself (over the same wifi-debugging connection you already use) and check
the block for your touchscreen — if the axis name differs, that's the one
line in `UserService.kt` to adjust.

## What this app deliberately does NOT do

- No `sendevent`/injection of any kind.
- No modification of what reaches eFootball.
- No reading of anything other than touch coordinates (no keylogging of other
  apps, no credentials, nothing off-screen).
