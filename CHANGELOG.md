# Changelog

## 0.2.0 — 2026-12-06

Tuned for the Xiaomi 15T (Dimensity 8400 Ultra, Mali-G720, 120 Hz, 15/23/46 mm cameras), and
useful on any phone:

- **60 fps video that sticks**: the frame rate is now asked of the whole camera session (CameraX
  1.7 `SessionConfig`), which phones honour, instead of a per-stream hint that often fell back to
  30 fps. The FPS row only offers rates the video session can hold. When 60 fps and the effect
  can't run together, 60 fps wins and a message says so.
- **Plain video runs without the GL effect**: with no filter, LUT, Fake Log, depth blur or
  viewfinder aid, video skips the extra GPU pass.
- **HDR video**: HLG 10-bit recording (FORMAT → HDR VIDEO), offered when the camera supports it.
- **Depth on the GPU**: the depth model runs through LiteRT's GPU accelerator (OpenCL/OpenGL)
  and refreshes about 8 times a second, with a CPU fallback and a guard that switches to the CPU
  if a GPU start ever crashes. The badge shows where it runs (`AI • DA2 · GPU`). The model loads
  in the background, so the app starts faster.
- **Zoom stops follow your lenses**: the first stop is your ultra-wide's real zoom (0.6 on a
  15T); 2× is the 15T's optical telephoto.
- **120 Hz interface** on screens that support it; the screen stays on while the camera is open.
- **New tools** (TOOLS panel): horizon level with the guides (amber and a tick when level),
  volume keys as shutter, zebra stripes on clipped highlights, focus peaking.
- Long panels scroll.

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
