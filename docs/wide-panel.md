# A wide panel: iOS upright on a landscape-only screen

An iPhone's Home Screen does not turn. On a host whose screen is landscape and cannot be
turned — a handheld's, a television's, a phone whose picture is streamed to a Wii U GamePad —
the portrait panel is either a narrow column in the middle of the screen or an iPhone lying on
its side. A wide panel gives iOS a screen of the host window's own shape instead: SpringBoard
and every app lay out for it as they would for any other size, upright.

- **Settings → Wide screen** (`SettingsActivity`) keeps the window's size in points
  (`PhoneDisplay.WIDE`, "WxH"), a point a pixel of the host's up to 480 points of height; the
  panel is drawn at 2 pixels a point (`PhoneDisplay.WIDE_SCALE`). It applies at the next boot.
- `Kernel` passes it as `--phone-display WxH@SCALE` with W > H, which
  `identity::configure_display` (`kernel/identity.cpp`) takes from 480x320 to 1024x600 points.
- `MainActivity` keeps the window in landscape whatever iOS's orientation lock says, and
  `PanelView` does not turn the frame: iOS is always told the device is held upright.
- The band at the screen's rim that makes a touch an edge swipe (`PanelView.atRim`) is in mm of
  the host's glass by its `ydpi`. A small screen streamed from a denser panel reports the
  panel's: there the band took the Dock, so a wide panel caps it at a sixteenth of the height.

What was tried on a Mali-G57 MC2 (Helio G99, PanVK, a 854x480 window):

| Panel | Result |
| --- | --- |
| 854x480 points at 2x (1708x960) | Home Screen, Settings and Safari lay out well; about 30 fps while scrolling, the GPU at its top clock |
| 854x480 points at 1x | SpringBoard's layout breaks (icons stacked, the Dock at twice its size): iOS lays nothing out at 1x, so the scale is 2 or 3 |
| 640x360 points at 2x (1280x720) | apps are fine, but the Home Screen's icons shrink to a third of the Dock's |
| `--panel 1708x960` (the Mac's option) on the phone | drawn distorted: MobileGestalt still answers the phone's own size |

## Building on Linux without Xcode

`scripts/pova/build-apk.sh` builds the app's Java and resources and `ikernel` from this tree
and takes what needs the iOS SDK (the Metal bundle, the guest's plugins) and the GPU's host from
an upstream APK of the same commit; it adds Mesa's PanVK ([gpu/mali-panvk.md](gpu/mali-panvk.md)),
which the upstream APK is published without.
