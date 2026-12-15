<h1 align="center">OffloadX</h1>
<p align="center">Benchmark on-device and remote computation from Android.</p>

<p align="center">
  <a href="#install">Downloads</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#install">Quick start</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="CONTRIBUTING.md">Contributing</a> ·
  <a href="LICENSE">License</a>
</p>

OffloadX pairs a native Kotlin Android client with a Django compute hub on your laptop. It lets you send files for processing over your local network, retrieve generated results, and compare processing times across execution tiers.

## Install

- **Windows x64** · [OffloadX-Hub-Windows-x64.zip](https://github.com/Pratik0182/OffloadX/releases/download/v1.1.0/OffloadX-Hub-Windows-x64.zip)
- **Android 8.0 or newer** · [OffloadX.apk](https://github.com/Pratik0182/OffloadX/releases/download/v1.1.0/OffloadX.apk)

1. Extract the Windows ZIP and double-click `OffloadX Hub.exe` inside the extracted folder. Keep the window open.
2. Install the APK on your phone. Connect the phone and laptop to the same trusted private Wi-Fi. If Windows asks about firewall access, allow it on private networks.
3. In the Android app, go to **Upload → Pair with laptop** and scan the QR code on the Hub window.
4. Select a file and run a Hub task. Open **Downloads** to retrieve the result.

The Hub includes its Python runtime and creates its SQLite database on first launch. It does not require a Firebase or Supabase account. The QR code contains a credential for your local Hub. Keep it private. Transfers use HTTP on your local network.

## Screenshots

<p align="center">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.1.0/upload.png" width="175" alt="OffloadX Upload">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.1.0/downloads.png" width="175" alt="OffloadX Downloads">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.1.0/statistics.png" width="175" alt="OffloadX Statistics">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/v1.1.0/profile.png" width="175" alt="OffloadX Profile">
</p>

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
