# Metrortem

🌐 **Language / Idioma:** **English** | [Español](README.es.md)

**Important Notice: This project is a personal, enhanced fork of Metro (created by MuntashirAkon, based on RetroMusicPlayer).**


## About This Fork

Metrortem was built for a personal goal: achieving high-precision audio playback on top of a 100% libre, offline, and modifiable open-source base.
All credit for the core architecture, design, features, and baseline settings belongs to Metro and its original authors. Without their foundational work, this fork would not exist.


## ⚠️ Support & Maintenance Disclaimer

This repository is published strictly to share the source code under a free license in case anyone else finds it useful or wants to build upon it. This is a personal project shared "as-is" with no active support or issue tracking. For the official, supported release, please visit the original Metro repository.


## ✨ Key Differences from Metro

- **Audio Engine & 32-bit Float Pipeline:** Migrated to Media3 ExoPlayer with a 32-bit Float PCM audio path (`ENCODING_PCM_FLOAT`) and `DynamicsProcessing` DSP chain to preserve dynamic range and processing precision.

- **10-Band Precision Graphic Equalizer:** `31 Hz – 16 kHz` bands (`±15.0 dB` range in `0.1 dB` steps) with 6 built-in presets (*Flat*, *Bass Boost*, *Rock*, *Pop*, *Vocal*, *Treble*) plus **2 persistent user slots (*Custom 1* & *Custom 2*)** with tap-to-load and long-press-to-save support.

- **Smart Auto Pre-Amp & Manual Headroom (`-12.0 dB` to `0.0 dB`):** Automatically attenuates input gain based on peak boosts and adjacent band overlap to prevent limiter pumping, with seamless manual override.

- **Toggleable Dynamic Punch (4-Band MBC + Master Limiter):** Combines a 4-band Multi-Band Compressor (`≤120 Hz`, `120–800 Hz`, `800–4500 Hz`, `4500–20000 Hz`) with a `-0.8 dB` True-Peak anti-clipping limiter. Includes a dedicated switch to bypass compression for pure EQ work.

- **Clip-Free Integrated Loudness (`+0.0 dB` to `+10.0 dB`):** Processed inside the unified `DynamicsProcessing` graph prior to the master limiter ceiling to boost perceived loudness without digital clipping.

- **Quick Now Playing EQ Shortcut:** Direct equalizer icon in the now playing button toolbar.

- **Custom Identity:** Independent package ID allows maintaining Metro installed alongside Metrortem.

- **Enhanced Android Auto Experience:** Improved Android Auto integration and playback usability.

## 📦 Inherited Base Features

All core features from Metro remain intact, including:

- Fully Libre & Offline: No Google Play libraries, no `INTERNET` permission, and all Pro features unlocked.

- Themes & UI: Multiple light/dark/AMOLED themes, Now Playing styles, Material You, and Monet icons.

- Playback & Library: Gapless playback, folder browsing, Android Auto, synced lyrics, tag editor, smart playlists, and sleep timer.


## 🗂 License

Metrortem is released under the GNU General Public License v3.0 (GPLv3), available in LICENSE.md.


**Please note: Metrortem is strictly an offline local music player. It does not support music downloading or online music streaming.**