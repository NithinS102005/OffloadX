<h1 align="center">OffloadX</h1>
<p align="center">Benchmark on-device and remote computation from Android.</p>

<p align="center">
  <a href="#install-the-preview">Download APK</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="CONTRIBUTING.md">Contributing</a> ·
  <a href="LICENSE">License</a>
</p>

OffloadX pairs a native Kotlin Android client with a Django compute hub on your laptop. It lets you send files for processing over your local network, retrieve generated results, and compare processing times across execution tiers.

## Install the preview

[Download the OffloadX preview APK](https://github.com/Pratik0182/OffloadX/releases/download/v1.0.0-preview.1/OffloadX-preview.apk) for Android 8.0 or newer. The preview skips account setup. Follow the [hub setup guide](backend/README_SERVER.md) to test processing and downloads over your local network.

## Screenshots

Captured from the preview APK running on an Android 14 emulator.

<p align="center">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.0.0-preview.1/upload.png" width="175" alt="OffloadX Upload">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.0.0-preview.1/downloads.png" width="175" alt="OffloadX Downloads">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.0.0-preview.1/statistics.png" width="175" alt="OffloadX Statistics">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.0.0-preview.1/profile.png" width="175" alt="OffloadX Profile">
</p>

## Quick start

1. Clone this repository and follow the [Django hub setup](backend/README_SERVER.md).
2. Open the repository in Android Studio with JDK 17 and Android SDK 34. For a physical device, use Android 8.0 or newer.
3. Register `com.offload.offloadx` as an Android app in Firebase and place its `google-services.json` in `app/`. Enable Email/Password authentication. For Google sign-in, enable Google authentication, register the signing certificate's SHA fingerprint and download the updated configuration file.
4. Build and run the app. In Upload or Profile, set the hub address to your laptop's LAN address and port, such as `192.168.1.5:8000`. The device and laptop need a network route to each other. For the standard Android Emulator, use `10.0.2.2:8000` to reach the host.
5. Upload a small image using manual Hub mode, then check Downloads for its result and Stats for its timing.

## How it works

| Tier | Where it runs | What it measures |
| --- | --- | --- |
| Local | Android device | A synthetic compute benchmark |
| Hub | Django server on the local network | Upload round trip and server processing |
| Cloud | Cloud simulation endpoints on the same Django hub | Server compute with simulated cloud latency |

The hub supports image filtering, PDF inspection, text statistics and video analysis. The Android client stores timing logs in SQLite. The Django backend stores task records and generated files on the server.

## Contributing

Use the [contribution guide](CONTRIBUTING.md) for development and test commands. Report bugs with your Android version, execution tier, file type and steps to reproduce. [Open an issue](https://github.com/Pratik0182/OffloadX/issues/new/choose)

## License

See [LICENSE](LICENSE).
