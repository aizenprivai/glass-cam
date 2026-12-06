# Changelog

## 0.1.4 — 2026-12-06

- The downloaded APK carries its version in its name (`glass-cam-0.1.4.apk`); the site links to
  it. The Release workflow checks that the tag matches the app's version.

## 0.1.3 — 2026-12-06

- Releases are now signed with one permanent Glass Cam key, so each new version installs over
  the previous one and keeps its settings. Earlier versions were signed with a throwaway key:
  uninstall them once before installing 0.1.3.

## 0.1.2 — 2026-12-06

- Mode carousel lens: it now flows to the centre and sits over the selected mode instead of
  following the finger away from it; the selection pill fades out under it, which removes the
  double outline; the colour fringes at its edge are much subtler.
- Zoom stops sit in a glass capsule, and the shutter on a glass disc.

## 0.1.1 — 2026-12-06

- Fixed: the release build crashed at launch. LiteRT pulled in Google Play's model-delivery module,
  whose WorkManager start-up initializer failed after code shrinking. The module is now excluded:
  the depth model already ships inside the APK.
- The app no longer requests the permissions that module added (foreground service, network state).

## 0.1.0 — 2026-12-06

First version: Liquid Glass camera UI (top bar per mode, zoom presets and wheel, mode carousel with
liquid lens, FORMAT panel, 3 × 4 tools grid with Edit), CameraX photo and video, GL effect
(filters, `.cube` LUTs, fake log, depth bokeh), Depth Anything V2 portrait depth, Night/HDR
extensions, PRO manual controls, Motion Photo live photos, watermark, settings persistence.
Not yet verified on a physical phone.
