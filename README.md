# CloudBeat

An original, **Apple Music–style Android music streaming app** built with **Kotlin, Jetpack Compose, and Media3 (ExoPlayer)**, paired with a self-hosted **Cloudflare Worker + R2 + D1** backend for your own audio library.

> **Note:** CloudBeat streams free, non-gated tracks from Audius's official public API, royalty-free SoundHelix starter tracks, and audio files stored in your own Cloudflare R2 bucket. It is not affiliated with Apple Music or Spotify and does not source copyrighted tracks from piracy sites.

## Features

- **120+ Free Tamil Songs & Curated Playlists (No Setup Required)** — Automatically pulls up to 120 free, streamable **Tamil songs** from **Audius** across 22 queries (lo-fi, indie, rap, melody, acoustic, remixes) into 3 auto-curated playlists: **Tamil Songs**, **Tamil Lo-Fi & Chill**, and **Tamil Rap & Beats**. Also ships with 6 royalty-free **SoundHelix** starter tracks + 2 starter playlists on first launch.
- **Apple Music–Style UI** — True-black OLED Dark (`#000000` / `#1C1C1E`), crisp Light (`#FFFFFF` / `#F2F2F7`), and AMOLED themes with signature **Apple Red (`#FA2D48`)** accent. Includes large editorial titles, **Top Picks** hero cards, floating capsule Mini Player (`Play/Pause` + `Next`), full-screen Now Playing sheet with animated artwork scale and `-X:XX` remaining time, dreamy time-synced lyrics, crimson-icon grouped Library, side-by-side **Play / Shuffle** playlist buttons, and a new beamed-note app icon.
- **Background Playback & Controls** — Media3 `MediaSessionService` + `ExoPlayer` with lock-screen and Bluetooth controls, audio focus, pause-on-unplug, seek bar, shuffle, repeat (`Off` / `All` / `One`), and Up Next queue sheet.
- **Playlists, Liked Songs & Recently Played** — Create/delete playlists, add/remove tracks, like/unlike songs, and automatic recently played history synced with Cloudflare D1.
- **Offline Downloads & Auto-Caching** — Download tracks and cover art directly to your device for offline playback, download entire playlists, toggle Offline-Only mode, plus a 500 MB LRU streaming cache with storage stats and cleanup controls.
- **Direct Upload from Android** — Pick audio (`MP3`, `M4A`, `AAC`, `FLAC`, `OGG`, `OPUS`, `WAV`, `WebM`) and optional cover art (`JPG`, `PNG`, `WebP`) from your phone. Reads ID3 title/artist/album/duration automatically and streams uploads straight to Cloudflare R2 with progress tracking.
- **Synced Lyrics & Sleep Timer** — Supports both plain lyrics and timestamped `.lrc` lyrics (`[00:15.20] Line text`) with auto-highlighting and tap-to-seek, inline lyrics editing saved to D1, and a sleep timer (`5–60 min` or `End of track`).
- **Spotify Playlist Importer (Metadata)** — Import playlists from **Exportify CSV**, **Spotify Data Export JSON (`Playlist1.json`)**, or pasted `Title - Artist` lists. Matches songs automatically against your Cloudflare R2 library, tracks missing songs, and auto-adds them as soon as you upload matching audio files (tap the green file icon on Library).
- **Changeable Themes & Accents** — Switch between **Dark**, **AMOLED Black**, and **Light** modes plus 6 accent colors (**Green**, **Blue**, **Violet**, **Coral**, **Amber**, **Teal**) in **Settings → Appearance**.
- **HTTP Range Streaming** — The Cloudflare Worker implements RFC-compliant byte `Range` requests (`206 Partial Content`) for fast seeking against R2.

## Repository Layout

```text
cloud-beat-android/
├── app/                     # Android app (Kotlin, Jetpack Compose, Media3, Room, DataStore, OkHttp, Coil)
├── cloudflare-worker/       # Ready-to-deploy Cloudflare Worker + R2 + D1 backend API
│   ├── schema.sql           # D1 SQLite schema
│   ├── wrangler.toml        # R2 + D1 bindings & runtime flags
│   ├── src/                 # Worker router, Range streaming, Bearer auth, validation
│   └── test/                # Node unit tests
└── .github/workflows/       # Automated APK build & Worker checks
```

## 1. Deploy the Cloudflare Backend

You need a free Cloudflare account with **R2** and **D1** enabled and Node.js 20+.

```bash
cd cloudflare-worker
npm install
npx wrangler login

# 1. Create the R2 bucket for audio files & cover art
npx wrangler r2 bucket create cloud-beat-audio

# 2. Create the D1 database for metadata & playlists
npx wrangler d1 create cloud-beat-db
# Copy the returned database_id into wrangler.toml under [[d1_databases]]

# 3. Apply the SQL schema to D1
npm run db:init

# 4. Set a secret API key used by the Android app (Bearer auth)
npx wrangler secret put API_KEY

# 5. Deploy the Worker
npm run deploy
```

Wrangler will print your live Worker URL (for example: `https://cloud-beat-worker.<your-subdomain>.workers.dev`).

### Optional Worker Variables (`wrangler.toml`)

| Variable | Default | Purpose |
| --- | --- | --- |
| `ALLOW_PUBLIC_READ` | `"false"` | Set `"true"` if you want `GET` endpoints (listing/streaming) readable without `API_KEY`. Writes always require `API_KEY`. |
| `ALLOW_UNAUTHENTICATED_DEV` | `"false"` | Set `"true"` only for local `wrangler dev` testing without an API key. |
| `MAX_UPLOAD_MB` | `"95"` | Maximum audio upload size in MB (Cloudflare Workers free plan limit is 100 MB per request). |

## 2. Build & Configure the Android App

### Option A: GitHub Actions APK
Push to `main` (or open a PR). The **Android Build** workflow runs unit tests and publishes `app-debug.apk` as a workflow artifact under **Actions**.

### Option B: Build Locally
Open the repository in Android Studio (JDK 17, Android SDK 35), or run:

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK is output to `app/build/outputs/apk/debug/app-debug.apk`.

### Connect to Your Cloudflare Server
1. Open **CloudBeat** on your Android device.
2. Tap **Configure Server** (or the **Settings** gear icon on Home).
3. Enter your **Worker URL** (`https://cloud-beat-worker.<your-subdomain>.workers.dev`) and your **API Key**.
4. Tap **Save & Test Connection**.
5. Open the **Upload** tab to upload your first song directly to Cloudflare R2.

> **Local dev tip:** For `npx wrangler dev` on an Android emulator, use `http://10.0.2.2:8787` (cleartext HTTP is permitted only for `localhost`, `127.0.0.1`, and `10.0.2.2`; HTTPS is enforced everywhere else).

## Cloudflare Worker API Reference

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/health` | Public liveness check (no track data leaked) |
| `GET` | `/api/health` | Authenticated status with track & playlist counts |
| `GET` | `/api/tracks?q=&genre=&limit=&offset=` | List/search tracks |
| `GET` | `/api/tracks/:id` | Get a single track |
| `POST` | `/api/tracks` | Multipart upload (`audio`, optional `cover`, metadata, `lyrics`) |
| `PATCH` | `/api/tracks/:id` | Update metadata, `lyrics`, or `isLiked` |
| `DELETE` | `/api/tracks/:id` | Delete track from D1 and R2 |
| `POST` | `/api/tracks/:id/play` | Increment play count and update `last_played_at` |
| `GET`/`HEAD` | `/api/tracks/:id/stream` | Stream audio with HTTP `Range` (`206`) support |
| `GET`/`HEAD` | `/api/tracks/:id/cover` | Serve cover artwork |
| `GET` | `/api/playlists` | List playlists with track IDs |
| `POST` | `/api/playlists` | Create playlist |
| `POST` | `/api/playlists/import` | Import playlist metadata (Exportify/Spotify JSON/text), auto-match R2 tracks, store missing items |
| `PATCH` | `/api/playlists/:id` | Rename / update description |
| `DELETE` | `/api/playlists/:id` | Delete playlist |
| `POST` | `/api/playlists/:id/tracks` | Add `{ trackId }` to playlist |
| `DELETE` | `/api/playlists/:id/tracks/:trackId` | Remove track from playlist |
| `DELETE` | `/api/playlists/:id/missing/:missingId` | Dismiss an unmatched imported track entry |
