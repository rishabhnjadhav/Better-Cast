<div align="center">

# Better Cast

### Your media. Your screen. No limits.

Turn your Android phone into a private, local media server — browse and stream video, audio and
photos to any UPnP/DLNA player or web browser on your Wi‑Fi, with no cloud, no accounts, and no
artificial limits.

[![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)](#)
[![Min SDK](https://img.shields.io/badge/minSdk-26%20(Android%208.0%2B)-3DDC84)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](#)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](#)
[![DLNA/UPnP](https://img.shields.io/badge/protocol-UPnP%20%2F%20DLNA-555)](#)
[![Last commit](https://img.shields.io/github/last-commit/rishabhnjadhav/Better-Cast)](https://github.com/rishabhnjadhav/Better-Cast/commits/main)
[![License](https://img.shields.io/github/license/rishabhnjadhav/Better-Cast)](#license)

<sub>No account · No cloud storage · No analytics · No ads · Nothing leaves your network</sub>

</div>

<br>

<div align="center">
<i>Better Cast is under active development. The sections below describe what the app is designed
to do and how it is built — see <a href="#project-status">Project status</a> for what has and
has not been verified on real hardware yet.</i>
</div>

<br>

## Table of contents

- [What is Better Cast?](#what-is-better-cast)
- [Features](#features)
- [Screenshots](#screenshots)
- [How it works](#how-it-works)
- [Technology stack](#technology-stack)
- [Getting started](#getting-started)
- [Project structure](#project-structure)
- [Testing](#testing)
- [Project status](#project-status)
- [Contributing](#contributing)
- [License](#license)

<br>

## What is Better Cast?

Most "cast to TV" apps either lock your media behind an account, re-encode it on the way out, or
quietly phone home. **Better Cast** does none of that. Install it, pick the files you want to
share, and your phone becomes a UPnP/DLNA media server on your local Wi‑Fi — nothing more.

- Your TV, VLC, or any other DLNA player discovers it automatically.
- Any browser on the same network can open it directly and play your media with a built‑in player.
- Everything is served exactly as it is stored — no transcoding, no quality loss, no internet
  connection required.

If you’ve ever wanted to throw a video from your phone onto the living‑room TV without signing
into yet another service, that’s the itch Better Cast scratches.

<br>

## Features

#### 📡 Local‑first media serving
Your phone advertises itself over **UPnP/SSDP** and serves files over **HTTP**, so DLNA‑aware
TVs, VLC, and other compatible players can find and browse it without any setup beyond "same
Wi‑Fi network."

#### 🎬 Real byte‑range streaming
The built‑in HTTP server implements proper `Range`, `If‑Range`, and `ETag` handling, so players
can seek instantly — including deep into multi‑gigabyte files — instead of re‑downloading from
the start.

#### 🖥️ A real in‑browser player, not just a file link
Opening a shared file in a browser lands on a custom player page with its own dark, modern
controls: play/pause, a seek bar with a buffered‑range indicator, volume with persistent
mute/unmute, adjustable playback speed, fullscreen, Picture‑in‑Picture, and a full set of
keyboard shortcuts — built from scratch, with no native-control quirks.

#### 🔁 No sessions, no timers, no limits
There is no 30‑minute cutoff, no forced disconnect, and nothing that interrupts playback on a
timer. A stream runs for as long as the client wants it.

#### 📶 Built for unreliable Wi‑Fi
The server adapts its streaming chunk size to how fast the client is actually draining the
connection, keeps playback alive through client disconnects and reconnects, and is designed so
one bad connection can’t take the rest of the server down with it.

#### 🔒 Private by design
Only peers on your local or loopback network are ever served. There’s no account system, no
cloud upload, no analytics, and no advertising — the app does not make outbound network requests
of its own.

<br>

## Screenshots

Better Cast's interface has not shipped a public build yet, so there are no real screenshots to
show honestly. The placeholders below mark where they'll go — real images will replace them as
soon as there’s a running build to capture.

<div align="center">
<table>
<tr>
<td align="center" width="50%">
<img src="https://dummyimage.com/640x360/0b0d1a/5ee7ff.png&text=Home+screen+%28placeholder%29" width="100%" alt="Home screen placeholder"><br>
<sub>Home — server status & shared library</sub>
</td>
<td align="center" width="50%">
<img src="https://dummyimage.com/640x360/0b0d1a/5ee7ff.png&text=Browser+player+%28placeholder%29" width="100%" alt="Browser player placeholder"><br>
<sub>Browser playback — the custom <code>/watch</code> player</sub>
</td>
</tr>
</table>
</div>

<br>

## How it works

Better Cast has four cooperating pieces, all running locally on the phone — nothing is sent to a
remote server:

```
┌──────────────────────┐      SSDP / M-SEARCH       ┌──────────────────────┐
│   Android app (UI)    │ ───────────────────────────▶│   TV / DLNA player   │
│  Jetpack Compose +    │◀─────────────────────────── │   (VLC, Smart TVs…)  │
│  foreground service   │        HTTP (UPnP + media)  └──────────────────────┘
└───────────┬───────────┘
            │ controls
            ▼
┌───────────────────────────────────────────────────────────────────────────┐
│                       Embedded local media server                         │
│  HTTP/1.1 request parsing → UPnP device/SCPD + SOAP ContentDirectory      │
│  → byte-range file streaming (ETag / If-Range) → in-browser player page   │
└───────────────────────────────────────────────────────────────────────────┘
            ▲
            │ GET /watch/<id>, GET /media/<id>
┌───────────┴───────────┐
│    Any web browser     │
│  on the same network   │
└─────────────────────────┘
```

**1. The Android app.** A Jetpack Compose UI lets you pick files from Android's storage picker,
see the server's live address and status, and start or stop sharing. A foreground `Service` keeps
the server alive while the app is backgrounded, holding the wake and Wi‑Fi locks it needs to keep
serving reliably.

**2. The local media server.** A hand‑written, dependency‑free HTTP/1.1 server (no bundled web
framework) parses requests, serves the UPnP device description and SOAP `ContentDirectory` /
`ConnectionManager` services as DIDL‑Lite XML, and streams media files straight from disk through
a small, adaptive buffer — never loading a whole file into memory.

**3. Network discovery.** An SSDP advertiser answers `M‑SEARCH` discovery requests and sends
periodic `NOTIFY` announcements, so compatible players find Better Cast the same way they'd find
any other DLNA media server — no pairing, no QR codes, no app-specific protocol.

**4. Browser‑based playback.** Every shared file also gets a `/watch/<id>` page: a self‑contained
HTML page with a custom player (no third‑party player library) that talks to the same byte‑range
HTTP endpoint the TVs use, so seeking, resuming, and large files work the same way in a browser as
they do on a TV.

<br>

## Technology stack

| Layer | Choice |
|---|---|
| Language | [Kotlin](https://kotlinlang.org/) 2.0.21 |
| UI | [Jetpack Compose](https://developer.android.com/jetpack/compose) (BOM 2024.12.01) + Material 3 |
| Concurrency | Kotlin Coroutines (`kotlinx-coroutines-android` 1.9.0) |
| Build system | Gradle with the Android Gradle Plugin 8.7.3 |
| Target platform | Android 8.0 (API 26) and above, compiled against API 35 |
| Media serving | Custom HTTP/1.1 server written from scratch — no NanoHTTPD, Ktor, or similar |
| Discovery & control | Custom SSDP + UPnP `ContentDirectory` / `ConnectionManager` (SOAP + DIDL‑Lite), hand‑written — no Cling or other UPnP library |
| Browser playback | Hand‑written HTML/CSS/JS player, no video.js or third‑party player framework |
| File access | Android Storage Access Framework (persisted URI permissions) |
| Testing | JUnit 4 |

No media server, UPnP, or player framework is bundled — the protocol implementations are part of
this codebase, which is why they're small enough to read end‑to‑end.

<br>

## Getting started

### Prerequisites

- Android Studio (current stable) or a standalone JDK 17 + Gradle toolchain
- Android SDK Platform 35
- An Android device or emulator running Android 8.0 (API 26) or later, on the same Wi‑Fi network
  as whatever you want to stream to

### Clone and open

```bash
git clone https://github.com/rishabhnjadhav/Better-Cast.git
cd Better-Cast
```

Open the folder in Android Studio and let it sync — this project does not currently commit a
Gradle wrapper, so Android Studio (or a local `gradle wrapper --gradle-version 8.9`) generates one
on first sync.

### Required configuration

Before the first build, set these in `gradle.properties`:

| Property | Purpose |
|---|---|
| `APPLICATION_ID` | The app's package ID. Must stay identical across releases for in‑place upgrades to work. |
| `VERSION_CODE` | Must be higher than your previously published release; release builds are refused otherwise. |
| `VERSION_NAME` | Human‑readable version string. |

For a signed release build, also add a git‑ignored `keystore.properties` with `storeFile`,
`storePassword`, `keyAlias`, and `keyPassword` pointing at your signing keystore.

### Build

```bash
./gradlew :app:testDebugUnitTest   # run the JVM test suite
./gradlew :app:assembleDebug       # build a debug APK
```

### Run it

1. Install the APK on an Android phone.
2. Connect the phone and your TV (or another device) to the same Wi‑Fi network.
3. Open Better Cast, add the files you want to share, and start sharing.
4. On the TV, open VLC or another DLNA‑aware player and browse for the server — or open the
   address Better Cast shows directly in a browser.

<br>

## Project structure

```
better-cast/
├── app/
│   ├── src/main/kotlin/app/bettercast/
│   │   ├── http/        Request parsing, byte-range parsing, peer allow-listing
│   │   ├── upnp/        SSDP advertising, DIDL-Lite, SOAP, device/SCPD XML
│   │   ├── server/      The embedded HTTP media server, adaptive chunk sizing,
│   │   │                and the in-browser player page
│   │   ├── media/       Shared model types (SharedItem, MediaSource, ReadableMedia)
│   │   ├── data/        Storage Access Framework-backed media library
│   │   ├── net/         Local network/interface discovery
│   │   ├── service/     The foreground service that owns the server's lifecycle
│   │   ├── ui/          Jetpack Compose screens
│   │   └── util/        Small shared helpers (e.g. XML escaping)
│   └── src/test/kotlin/app/bettercast/   JVM unit & integration tests
├── tools/
│   └── bench.sh         curl-based benchmark script for a running server
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

The `http`, `upnp`, `server`, and `media` packages contain no Android‑specific classes, so most of
the networking and protocol logic runs — and is tested — as plain JVM code.

<br>

## Testing

The test suite runs entirely on the JVM, no emulator required:

```bash
./gradlew :app:testDebugUnitTest
```

It covers:

- **HTTP parsing** — request parsing edge cases, malformed input, oversized bodies
- **Byte‑range handling** — closed, open‑ended, and suffix ranges; unsatisfiable ranges; large
  (multi‑gigabyte) offsets
- **UPnP `ContentDirectory`** — `Browse` paging, metadata lookups, SOAP fault codes, XML escaping
- **The media server itself** — an in‑process HTTP server test using a synthetic multi‑gigabyte
  file (no real large file needed), covering deep seeks, concurrent clients, mid‑stream
  disconnects, and malformed requests
- **Peer policy** — that only local/private‑network addresses are ever served
- **Adaptive chunk sizing** — the streaming buffer's response to fast and slow clients

`tools/bench.sh` is a separate, manual script for exercising a *running* server from the command
line with `curl` — seek latency, throughput, and parallel clients — intended for testing against
real hardware rather than as part of the automated suite.

<br>

## Project status

Better Cast is a from‑scratch rewrite and is still in active development. To be upfront about
where things stand:

- The core server, UPnP, and player code is written and covered by the unit tests described
  above, but has not yet been run on a physical device, a real TV, or against a real multi‑
  gigabyte video file.
- The Compose UI is functional but its visual design is a placeholder, not a finished identity.
- UPnP eventing (`SUBSCRIBE`) is accepted but does not yet push change notifications.
- The media library is currently flat — folders, collections, search, and thumbnails are planned
  but not yet implemented.

If you’re evaluating Better Cast for your own use today, treat it as a developer preview rather
than a finished product.

<br>

## Contributing

Contributions, bug reports, and ideas are welcome.

1. Fork the repository and create a branch off `main` for your change.
2. Keep changes focused — one feature or fix per pull request is easier to review than several
   bundled together.
3. Run `./gradlew :app:testDebugUnitTest` before opening a pull request, and add tests for new
   behavior where it makes sense.
4. Describe *what* changed and *why* in your pull request description; screenshots are
   appreciated for UI changes.
5. Be respectful and constructive in issues and reviews — this is a small project maintained in
   spare time.

If you’re planning a larger change, opening an issue first to discuss the approach is a good way
to avoid duplicated effort.

<br>

## License

This repository does not currently include a `LICENSE` file. Under GitHub's default terms, that
means the source is **all rights reserved** by the author — you’re welcome to read the code, but
reusing, redistributing, or modifying it requires the author's permission.

If you'd like to use Better Cast under an open‑source license, please open an issue to ask, or
watch this space: adding an explicit license is on the to‑do list.

<br>

<div align="center">

---

Built by a developer who just wanted to throw a video onto the living‑room TV without signing
into anything.

**[⬆ Back to top](#better-cast)**

</div>
