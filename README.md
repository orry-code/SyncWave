# SyncWave

**SyncWave** (`v2.0.0`) is a synchronized multi-device YouTube and YouTube Music listening room for local networks. One Android host starts a room on Wi-Fi or a mobile hotspot, and nearby Android phones, tablets, laptops, and desktop browsers join and play audio or video together in sub-second wall-clock sync—with no external cloud accounts or remote streaming servers required.

---

## Table of Contents

1. [What's New](#whats-new)
2. [Bug Fixes & Improvements](#bug-fixes--improvements)
3. [Core Features](#core-features)
4. [How It Works (Technical Architecture)](#how-it-works-technical-architecture)
5. [Integrated Gesture Controls](#integrated-gesture-controls)
6. [Quick Start Guide](#quick-start-guide)
7. [Requirements & Permissions](#requirements--permissions)

---

## What's New

### Web-Device Mode (Zero-Install Browser Companion)
Friends no longer need to install the Android app on every device to join a session.
- **Host-Only Installation**: Only the room creator runs the SyncWave Android app. Guests on Android, iOS, macOS, Windows, or Linux simply scan the host's joining QR code (or open the room URL) in a modern web browser.
- **Desktop & Laptop Playback**: Computers can now join rooms as synchronized speakers using the exact same playback controls, queue management, YouTube Music search, and NTP clock calibration as native app guests.
- **Responsive Multi-Viewport Layout**: Automatically adapts between compact mobile screens and multi-column desktop/tablet split layouts while preserving synchronized audio playback and dynamic artwork theming.
- **Native Relay & Browser Audio Fallback**: Because local HTTP origins and mobile browsers restrict embedded third-party players, the host resolves and relays playable media directly over the LAN with automatic Web Audio decoding and embed fallbacks.

### More Integrated Gestures
Fluid, spring-driven touch and drag gestures are integrated across the entire player experience with haptic feedback cues:
- **Floating Music Pill**: Tap to expand into full-screen Music Mode, swipe **up** to continuously morph into Music Mode, or swipe **left / right** to jump to the Next or Previous track.
- **Full-Screen Music Mode**: Swipe **down** on the artwork or video to collapse back into the floating pill, swipe **left / right** to change tracks, swipe **up** on video tracks to enter Landscape Fullscreen, and drag the **Queue Handle Bar** up or down to reveal or collapse the Up Next queue.
- **Landscape Fullscreen Video**: Swipe **down** gently from anywhere to exit fullscreen, or tap empty space to toggle auto-hiding transport controls.
- **Queue & Search Cards**: Swipe **right** on any YouTube Music search result to enqueue it immediately, swipe **right** on any queued track to remove it, and press-and-hold (~0.5 seconds) on a queue item to drag and reorder the playlist.
- **OLED Screen Saver Controls**: Single-tap blank space to toggle clock and playback cards, double-tap blank space to exit Screen Saver, and long-press physical **Volume Up / Volume Down** buttons to skip to the Next or Previous track without waking the full interface.

---

## Bug Fixes & Improvements

- **Cleaned Up Main Room Player Backdrop**: Fixed the issue where a stray cover thumbnail remained visible behind the active cover photo or video playback frame on the room's main screen. The main room view now uses a clean monochromatic surface, reserving full-bleed blurred album artwork strictly for Music Mode.
- **Fixed YouTube Music Search Filters**: Resolved classification and post-filtering bugs where the **All**, **Songs**, **Albums**, and **Playlists** filter chips under the YouTube Music search bar allowed mismatched content types (such as single tracks appearing under album results or vice versa). Each filter now strictly validates and returns its corresponding category.
- **Smoother UI & Mode Transitions**: Replaced abrupt view swaps with spring-interpolated morphing and hardware-accelerated layer transforms. The underlying media player stays stationary across Room Mode, Music Mode, and Fullscreen Video transitions, preventing reload stutters and frame drops.
- **Reliable Host Relay Streaming**: Fixed unauthenticated sign-in blocks and modern YouTube cipher obfuscation failures on the host media relay so browser clients start playback reliably on the first attempt.

---

## Core Features

- **Automatic LAN Room Discovery**: Nearby Android devices on the same Wi-Fi network detect active rooms automatically via local service discovery—no manual IP entry needed.
- **Multiple Ways to Join**: Join via automatic LAN discovery, built-in camera QR scanner, room invite URL/deep link, or 4-character room code.
- **In-App YouTube Music Search & Android Share Integration**: Search songs, music videos, albums, and playlists inside the room, or share links directly from the YouTube or YouTube Music apps into SyncWave.
- **Shared Queue & Autoplay Creator**: Everyone in the room can queue tracks, play items immediately, reorder tracks, or clear the queue. Optional **Autoplay** automatically fetches fresh "Up Next" suggestions (avoiding recently played tracks) when the queue finishes.
- **Live Member Roster & Readiness Indicators**: View every connected phone or web device along with its role (`Host` or `Guest`), real-time clock offset, round-trip latency, and readiness state (`Locked`, `Buffering`, `Ready`, `Error`).
- **Audio-First Music Mode & Landscape Video Mode**: Enjoy spinning CD mini-player visuals, adaptive album-color palettes, letterbox-trimmed artwork, and seamless expansion into landscape fullscreen for music videos.
- **True-Black OLED Screen Saver**: Built-in Always-On-Display style overlay with drifting clock and notification-style media controls to conserve battery and protect OLED panels during long listening sessions.
- **Per-Device Acoustic Offset & Update Notifications**: Fine-tune individual speaker delay in `±10 ms` or `±50 ms` increments to compensate for Bluetooth speaker latency or room acoustics, plus automatic update checks against GitHub Releases.

---

## How It Works (Technical Architecture)

SyncWave replaces "play immediately" network messages—which suffer from variable Wi-Fi jitter and decoder startup delays—with **shared wall-clock scheduling** driven by a local host server.

```
+-----------------------------------------------------------------------+
|                         HOST ANDROID DEVICE                           |
|                                                                       |
|  [Embedded HTTP Server :8765]        [Embedded WebSocket Server :8766]|
|   - Serves Web-Device SPA             - Room snapshot & queue state   |
|   - Search & metadata proxy           - NTP-style PING/PONG timing    |
|   - Thumbnail cache proxy             - Readiness barrier tracking    |
|   - Range-capable Media Relay         - Future-timestamped commands   |
|                                                                       |
|  [mDNS / NSD Broadcaster: _syncwave._tcp.]                            |
+-------------------+-------------------------------+-------------------+
                    |                               |
       LAN Wi-Fi    |                               |   LAN Wi-Fi
    (Native App)    v                               v   (Browser Client)
+--------------------------+             +------------------------------+
|  ANDROID GUEST DEVICES   |             |  WEB DEVICES (Phone / PC)    |
|  - NSD auto-discovery    |             |  - Joined via QR / HTTP URL  |
|  - 5-ping NTP sync loop  |             |  - 5-ping NTP sync loop      |
|  - Stationary WebView    |             |  - Buffered HTTP Range Audio |
|    player + JS bridge    |             |    + Web Audio fallback      |
+--------------------------+             +------------------------------+
```

### 1. Local Dual-Protocol Host Server
When a host creates a room, the app starts two embedded servers bound to the local network interface:
- **WebSocket Control Plane**: Maintains persistent connections with every Android and browser participant, pushing authoritative room snapshots (active track, queue, member list, delay settings, and scheduled commands).
- **HTTP Companion & Media Plane**: Serves the self-contained Web-Device single-page application, proxies YouTube thumbnails (avoiding cross-origin blocking), exposes room search/resolve endpoints, and relays direct media streams.
- **mDNS / Network Service Discovery (NSD)**: Advertises the room code, ports, and host name over local DNS-SD with a Wi-Fi multicast lock so Android guests discover rooms instantaneously on the same subnet.

### 2. NTP-Style Clock Synchronization
Device system clocks can drift by hundreds of milliseconds or even seconds. To establish a shared timeline:
- Every 15 seconds (and on demand), each client runs a **5-ping burst** against the host server.
- For each round trip, four timestamps are captured: client send (`t1`), server receive (`t2`), server send (`t3`), and client receive (`t4`).
- The client computes network round-trip time `RTT = (t4 - t1) - (t3 - t2)` and clock offset `offset = ((t2 - t1) + (t3 - t4)) / 2`.
- From each 5-ping burst, SyncWave selects the sample with the **lowest RTT** (minimizing asymmetric Wi-Fi queuing jitter) and smooths across a recent burst window, converging quickly to low-millisecond alignment with the host clock.

### 3. Two-Phase Wall-Clock Scheduling & Readiness Barrier
Rather than instructing devices to start playback immediately upon tap:
1. **Schedule Phase**: Any playback action (`PLAY`, `PAUSE`, or `SEEK`) calculates a future execution timestamp on the host's clock (`targetExecutionTime = hostNow + leadDelay`, configurable between `2s` and `15s`, defaulting to `5s`).
2. **Pre-Buffer Phase**: Every participant loads the track, seeks silently to `targetPositionSeconds`, wakes its audio decoder (once the user has completed the one-tap speaker unlock), and reports `READY` back to the host.
3. **Execution Phase**: Each device runs a local precision countdown against `syncedNow = localClock + clockOffset + manualAcousticOffset`. When `syncedNow` hits `targetExecutionTime`, all devices unmute and start playback simultaneously.

### 4. Continuous Drift Monitoring & Late-Join Catch-Up
Once playback is running:
- The host periodically emits authoritative playback position beacons (`HOST_PLAYBACK_SYNC`) stamped with the host wall clock.
- Clients project where the track should be right now (`beaconPosition + elapsedSinceBeacon`) and compare it against their local media position. Small timing drift is corrected seamlessly, while larger skew triggers a re-aligned seek.
- Devices that join mid-song or temporarily reconnect automatically request a catch-up seek (`REQUEST_CATCHUP`) to jump directly into the active beat.

### 5. Media Resolution, Cipher Solving & Buffered Range Relay
Browser clients on local `http://` LAN addresses often cannot play embedded YouTube iframes directly due to origin restrictions and browser autoplay policies. To support zero-install Web Devices reliably:
- The host queries multiple playback endpoints and filters out unsupported codecs (such as multi-channel surround or incompatible container variants) while prioritizing browser-compatible AAC/MP4, WebM/Opus, or muxed MP4 streams.
- When stream URLs require signature deciphering or throttle-parameter (`n`) transformation, an isolated offscreen JavaScript solver extracts and executes the player's own transform functions, backed by an offscreen headless browser extractor as a final fallback.
- Resolved streams are fetched through a **range-capable caching relay buffer** on the host. This serves instant `206 Partial Content` byte ranges to connected phones and computers, enabling smooth seeking, simultaneous multi-browser playback, and fallback Web Audio buffer decoding without redundant upstream downloads.

### 6. Background Stability & Power Management
During active rooms, SyncWave runs a foreground media-playback keep-alive service alongside partial wake locks and high-performance/low-latency Wi-Fi locks so switching temporarily to YouTube or turning the screen off does not drop the host server or desynchronize guests.

---

## Integrated Gesture Controls

| Surface | Gesture | Action |
| :--- | :--- | :--- |
| **Floating Music Pill** | Tap pill body | Open full-screen Music Mode |
| **Floating Music Pill** | Swipe **Up** | Smoothly morph pill into Music Mode |
| **Floating Music Pill** | Swipe **Left / Right** | Skip to **Next / Previous** track |
| **Music Mode** | Swipe **Down** (on artwork/video) | Collapse smoothly back to Floating Pill |
| **Music Mode** | Swipe **Left / Right** (on artwork/video) | Skip to **Next / Previous** track |
| **Music Mode** | Swipe **Up** (on video track) | Enter Landscape Fullscreen Video |
| **Music Mode** | Drag **Queue Handle Bar** Up / Down | Expand or collapse the in-sheet queue |
| **Landscape Fullscreen** | Swipe **Down** | Exit fullscreen back to previous view |
| **Landscape Fullscreen** | Tap blank area | Show or hide player overlay controls |
| **Queue List** | Swipe **Right** on a track | Remove track from queue |
| **Queue List** | Long-press (~0.5s) & Drag | Reorder track position in queue |
| **YT Music Search** | Swipe **Right** on a result | Add track to queue immediately |
| **OLED Screen Saver** | Single tap blank space | Fade clock & playback card in/out |
| **OLED Screen Saver** | Double tap blank space | Exit Screen Saver back to room |
| **OLED Screen Saver** | Long-press **Volume Up / Down** | Skip to **Next / Previous** track |

---

## Quick Start Guide

### 1. Host a Room (Android App)
1. Connect your Android phone to a Wi-Fi network (or turn on your mobile hotspot and let friends connect to it).
2. Open **SyncWave**, enter your display name, and tap **Create Room**.
3. Tap **Tap to Unlock Speakers** once so scheduled playback can start automatically.
4. Search for music in the **YT Music** tab or share any song, video, album, or playlist directly from YouTube / YouTube Music.
5. Tap the **QR / Room Code** pill in the top bar so friends can join.

### 2. Join from Another Android Phone
- Open **SyncWave** on the same Wi-Fi network and tap the room under **Nearby Rooms**, **or**
- Tap **Scan QR** and scan the host's QR code, **or**
- Paste the invite link / `HostIP:Port` / room code.
- Tap **Tap to Unlock Speakers** once and playback will sync automatically.

### 3. Join from Any Phone or Computer Browser (Web Device)
1. Make sure the phone, tablet, or computer is on the **same Wi-Fi or hotspot** as the host.
2. Scan the host's QR code with your camera (or type the room HTTP URL shown in the host's Share dialog into Chrome, Safari, Edge, or Firefox).
3. Enter your display name, join the room, and tap **Unlock Audio**.
4. Listen in sync, search YouTube Music, manage the queue, and control playback right from the browser.

> **Tip for Bluetooth Speakers**: If one phone is connected to a Bluetooth speaker with noticeable audio lag, open that device's **Sync** tab (or **Settings** menu) and adjust its **Acoustic Offset** negatively (e.g., `-150 ms` to `-250 ms`) so it fires earlier and matches the rest of the room.

---

## Requirements & Permissions

- **Operating System (Host & Native App)**: Android 7.0 (API 24) or higher.
- **Web Device Compatibility**: Any modern mobile or desktop browser (Chrome, Edge, Safari, Firefox) on the same local network.
- **Network**: Local Wi-Fi router or mobile hotspot (client isolation / AP isolation must be disabled on the router so devices can reach the host's local IP).
- **Android Permissions Used**:
    - `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` — Local HTTP/WebSocket hosting, mDNS room discovery, and media fetching.
    - `CAMERA` — Optional, used only when scanning room invite QR codes.
    - `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` — Keeps room servers and speaker sync alive in the background.
    - `POST_NOTIFICATIONS` — Displays the active room keep-alive notification and optional release update alerts on Android 13+.
