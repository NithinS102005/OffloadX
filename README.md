<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="OffloadX app icon">
</p>

<h1 align="center">OffloadX</h1>
<p align="center">Benchmark on-device and remote computation from Android.</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="CONTRIBUTING.md">Contributing</a> ·
  <a href="LICENSE">License</a>
</p>

OffloadX pairs a native Kotlin Android client with a Django compute hub on your laptop. It lets you send files for processing over your local network, retrieve generated results, and compare processing times across execution tiers.

## Screenshots

<p align="center">
  <img src="assets/w1/WhatsApp%20Image%202026-01-30%20at%2011.25.07%20(1).jpeg" width="175" alt="OffloadX Android screenshot 1">
  <img src="assets/w1/WhatsApp%20Image%202026-01-30%20at%2011.25.07%20(2).jpeg" width="175" alt="OffloadX Android screenshot 2">
  <img src="assets/w1/WhatsApp%20Image%202026-01-30%20at%2011.25.07%20(3).jpeg" width="175" alt="OffloadX Android screenshot 3">
</p>
<p align="center">
  <img src="assets/w1/WhatsApp%20Image%202026-01-30%20at%2011.25.07%20(4).jpeg" width="175" alt="OffloadX Android screenshot 4">
  <img src="assets/w1/WhatsApp%20Image%202026-01-30%20at%2011.25.07%20(5).jpeg" width="175" alt="OffloadX Android screenshot 5">
  <img src="assets/w1/WhatsApp%20Image%202026-01-30%20at%2011.25.07.jpeg" width="175" alt="OffloadX Android screenshot 6">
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
