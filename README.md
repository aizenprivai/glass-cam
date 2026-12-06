# Glass Cam

An Android camera app with a **Liquid Glass** interface: dark frosted-glass controls float over the
camera feed, edged with thin specular highlights, and a drop of liquid glass follows your finger
across the mode carousel and the tools grid, magnifying and refracting what is under it.

| Photo | Zoom wheel | Format | Portrait | Tools |
|---|---|---|---|---|
| ![](docs/screenshots/01_photo.jpg) | ![](docs/screenshots/02_photo_zoom_wheel.jpg) | ![](docs/screenshots/03_video_format.jpg) | ![](docs/screenshots/04_portrait.jpg) | ![](docs/screenshots/07_tools_grid.jpg) |

*Screenshots are rendered by the Robolectric tests over a generated marble picture, not a real camera.*

## Features

- **Modes**: CINEMATIC · VIDEO · PHOTO · PORTRAIT · NIGHT · PRO in a swipeable glass carousel.
- **Top bar** that adapts to the mode (photo: flash, live, timer, ratio, filters, LUT; night: moon
  instead of timer, live greyed; video: flash, stabilisation, ratio, format badge, LUT, LOG).
  Photo shortcuts can be customised with **Edit** in the tools grid.
- **Zoom**: quick stops from your ultra-wide lens (0.6 on a Xiaomi 15T) · 1× · 2 · 3 · 5; long-press or drag to open the graduated **zoom wheel**
  with the 35 mm-equivalent focal length and a haptic tick per graduation.
- **Portrait / Cinematic bokeh** from on-device depth estimation (Depth Anything V2 Small, LiteRT,
  on the GPU when possible),
  simulated aperture f/1.4–f/16, optional depth-map view. Applied live to the viewfinder, the photo
  and the cinematic recording.
- **FORMAT panel**: 720p / HD / 2K / 4K, 24 / 30 / 60 fps held by the whole camera session
  (unsupported choices greyed out), HLG 10-bit HDR video, `.cube` LUT import, **Fake Log** (flat, Apple-Log-curve footage to grade with a LUT).
- **Tools grid** (3 × 4): flash, live (Motion Photo), aspect, HDR (vendor extension), exposure,
  guides, timer, filters, glass appearance, settings, watermark, about.
- Night (vendor extension, or long auto-exposure fallback), PRO manual ISO / shutter / white balance /
  focus, tap to focus, spring animations, blur during mode changes, haptics, 120 Hz interface.
- **Viewfinder aids** (TOOLS panel): horizon level, zebra stripes, focus peaking; volume keys as
  shutter.

Captures are saved to `DCIM/GlassCam`. Nothing leaves the phone.

## How it works

- `camera/CameraController.kt` binds CameraX use cases per mode and keeps zoom, flash, exposure and
  manual controls in sync with the UI state.
- `camera/GlEffectProcessor.kt` is a CameraX `SurfaceProcessor`: one OpenGL ES 3 shader applies
  bokeh, filter, fake log and the 3D LUT to preview, video and still capture alike, and feeds
  downscaled frames to `depth/DepthEstimator.kt`.
- `ui/glass/` holds the material: `Backdrop` records the viewfinder into a graphics layer and a blurred
  copy (the Compose equivalent of `backdrop-filter`); `glass()` draws that through a shape with tint and
  rim; `LiquidLensHost` draws the magnifying drop (AGSL refraction on Android 13+).
- `model/` is plain Kotlin: state, reducers, zoom/aperture maths, `.cube` parser, fake log curve.

## Build

Requirements: JDK 17+, Android SDK with platform 37 and build-tools 37.

```sh
./gradlew assembleDebug            # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # unit tests + screenshot tests
./gradlew testDebugUnitTest -Proborazzi.test.record=true   # also writes app/build/outputs/roborazzi/*.png
```

The build downloads the depth model (27.7 MB, SHA-256 checked) from Hugging Face into generated
assets; pass `-PskipDepthModel` to build without it. CI (GitHub Actions) builds both APKs and uploads
them with the screenshots as artifacts.

Minimum Android 12 (API 31). The release APK is arm64 only and signed with the debug key, so it
installs directly; use your own key for distribution.

## Credits and licences

- Glass Cam: Apache License 2.0.
- [Depth Anything V2 Small](https://huggingface.co/litert-community/depth-anything-v2-small) LiteRT
  export: Apache-2.0.
- AndroidX CameraX, Jetpack Compose, DataStore, LiteRT: Apache-2.0.
- The fake log curve uses the formula published in Apple's *Apple Log Profile* white paper.

## Release signing

Releases are signed with one permanent key so that each version installs over the previous one.
The key is never committed: it lives in two repository secrets, `GLASSCAM_KEYSTORE_BASE64` (the
PKCS#12 key store, base64) and `GLASSCAM_KEYSTORE_PASSWORD`. The Release workflow refuses to
publish without them and checks the APK's certificate (SHA-256 `917cb18eacb5deb0a513d4a9735ae60c2a21e6ddcf491b56593902fd5d7976c2`).
Without them, local release builds are signed with the debug key.
