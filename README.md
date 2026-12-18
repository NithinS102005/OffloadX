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

## Install the alpha

- [OffloadX-Hub-Windows-x64.zip](https://github.com/Pratik0182/OffloadX/releases/download/alpha/OffloadX-Hub-Windows-x64.zip)
- [OffloadX.apk](https://github.com/Pratik0182/OffloadX/releases/download/alpha/OffloadX.apk)

1. Install [Tailscale](https://tailscale.com/download) on the laptop and phone. Sign in to the same free personal tailnet and [enable HTTPS certificates](https://tailscale.com/docs/how-to/set-up-https-certificates) once.
2. Extract the Windows ZIP and open **OffloadX Hub.exe**. The hub exposes its loopback server privately to your tailnet on HTTPS port 8443 and shows a pairing QR code.
3. In OffloadX on Android, tap **Pair with laptop** and scan the code. OffloadX saves the laptop so you can use it again over mobile data or another Wi-Fi network. Keep Tailscale connected and the laptop Hub open.
4. Select a small photo and run **Upscale photo 3×**. Find the output in **Downloads**. The job status reports GPU or CPU. Upscaling supports images up to 4 megapixels and 21,833 pixels per side.

For video, choose **Video storyboard** to get a timestamped contact sheet sampled across the clip. Use it to review long recordings without replaying them. Job options include a device benchmark and manual laptop routing.

The **Alpha** release is reused for testing. Its notes show the commit currently packaged. Stable releases are published separately when ready.

## Screenshots

<p align="center">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/alpha/upload.png" width="175" alt="OffloadX Upload">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/alpha/downloads.png" width="175" alt="OffloadX Downloads">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/alpha/statistics.png" width="175" alt="OffloadX Statistics">
  <img src="https://github.com/Pratik0182/OffloadX/releases/download/alpha/profile.png" width="175" alt="OffloadX Profile">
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
