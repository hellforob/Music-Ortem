# Music-Ortem

**Important Notice: This project is a personal, enhanced fork of Metro (created by MuntashirAkon, based on RetroMusicPlayer).**


## About This Fork

Music-Ortem was built for a personal goal: achieving high-precision audio playback on top of a 100% libre, offline, and modifiable open-source base.
All credit for the core architecture, design, features, and baseline settings belongs to Metro and its original authors. Without their foundational work, this fork would not exist.


## ⚠️ Support & Maintenance Disclaimer

This repository is published strictly to share the source code under a free license in case anyone else finds it useful or wants to build upon it. This is a personal project shared "as-is" with no active support or issue tracking. For the official, supported release, please visit the original Metro repository.


## ✨ Key Differences from Metro

- Audio Engine & 32-bit Float Pipeline: Migrated to Media3 ExoPlayer with a 32-bit Float PCM path and direct AudioFlinger output (`00000005`) to preserve dynamic range and processing precision.

- 10-Band Graphic Equalizer: `31 Hz – 16 kHz` bands (`±15.0 dB` range) with quick presets (Flat, Bass Boost, Rock, Pop, Vocal, Treble).

- 4-Band Multi-Band Compressor (MBC): Tuned across sub-bass (`≤120 Hz`), low-mids (`120–800 Hz`), vocal presence (`800–4500 Hz`) and air/treble (`4500–20000 Hz`) for fullness and clarity without muddiness.

- Master Anti-Clipping Limiter: Fast-attack limiter set at `-0.8 dB` to prevent digital clipping on dynamic peaks and Bluetooth codecs.

- Adjustable Loudness Enhancer: Dedicated real-time slider (`+0.0 dB` to `+10.0 dB` in `0.1 dB` steps) synchronized with the equalizer state.

- Custom Refinements: Personal adjustments focused on Android Auto integration.

- Independent Identity: Separate package ID (com.hellforob.musicortem) and name (Music Ortem) to coexist cleanly alongside the original app.


## 📦 Inherited Base Features

All core features from Metro remain intact, including:

- Fully Libre & Offline: No Google Play libraries, no `INTERNET` permission, and all Pro features unlocked.

- Themes & UI: Multiple light/dark/AMOLED themes, Now Playing styles, Material You, and Monet icons.

- Playback & Library: Gapless playback, folder browsing, Android Auto, synced lyrics, tag editor, smart playlists, and sleep timer.


## 🗂 License

Music-Ortem is released under the GNU General Public License v3.0 (GPLv3), available in LICENSE.md.


**Please note: Music-Ortem is strictly an offline local music player. It does not support music downloading or online music streaming.**