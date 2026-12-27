<div align="center">

  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="Vengeance Player Logo" width="120" style="border-radius: 26px;">

  # Vengeance Player

  **Liquid Glass Music Streaming Player for Android — by [Vengeance Utilities](https://vengeanceutilities.de)**

  [![Version](https://img.shields.io/badge/VERSION-5.4-9B7BFF?style=for-the-badge)](https://github.com/VengeanceUtilities/VengeancePlayer/releases/latest)
  [![Platform](https://img.shields.io/badge/PLATFORM-ANDROID%208%2B-1EE89A?style=for-the-badge&logo=android&logoColor=white)](https://github.com/VengeanceUtilities/VengeancePlayer/releases)
  [![Website](https://img.shields.io/badge/WEBSITE-vengeanceutilities.de-blue?style=for-the-badge)](https://vengeanceutilities.de)
  [![Instagram](https://img.shields.io/badge/INSTAGRAM-@upperechelon.dev-E4405F?style=for-the-badge&logo=instagram&logoColor=white)](https://instagram.com/upperechelon.dev)
  [![Discord](https://img.shields.io/badge/DISCORD-JOIN%20SERVER-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/JKddehtTKT)
  [![License: GPL v3](https://img.shields.io/badge/License-GPLv3-yellow.svg?style=for-the-badge)](LICENSE)

  <br>

  <a href="https://github.com/VengeanceUtilities/VengeancePlayer/releases/latest">
    <img src="https://img.shields.io/badge/Download-Latest%20APK-9B7BFF?style=for-the-badge&logo=android&logoColor=white" height="42" alt="Download APK" />
  </a>

</div>

---

## Highlights

- **Zero Telemetry & Zero Ads:** Pure open-source music client — no tracking SDKs, no ad banners.
- **AGSL Liquid Glass UI & 3-Way Surface System:** Live switcher between **Matte**, **Glossy**, and **Liquid Glass** (AGSL shaders on Android 13+, smooth gradient fallback below).
- **6 Shared Theme Presets (`Matte` / `Glossy` / `Liquid Glass`):**
  `Liquid Dark Purple` · `Crimson Night` · `AMOLED Pure` · `Dynamic Album Accent` · `Obsidian Emerald` · `Solar Amber`
- **Quick-FX Audio Studio:** 1-tap `Normal`, `Slowed + Reverb`, `Sped Up / Nightcore`, and `Bass Aura` presets powered by Media3 `PlaybackParameters` + hardware `PresetReverb` & `BassBoost`, with live fine-tuning sliders and instant reset.
- **Beat Aura Cover Stage & Karaoke Lyrics:** Toggleable audio-reactive bass cover aura, floating scrub-time badge, tactile haptics, and blurred-inactive-line karaoke lyrics with tap-to-seek.
- **Vengeance Link (LAN Remote & 1-Tap Track Handoff):** Discover **Vengeance Desktop** on local Wi-Fi or scan/paste its QR pairing link (`vengeance-link://pair`), control Desktop volume/playback/Gaming HUD, and hand off songs seamlessly between Phone and PC without any account.
- **`.rfacc` Cross-Platform Sync (`VACC v1`):** Password-encrypted (`scrypt` + `AES-256-GCM` + `DEFLATE`) export & import of playlists, liked songs, and theme settings compatible byte-for-byte with **Vengeance Desktop**.

---

## Ecosystem Matrix (Vengeance Utilities)

| Feature | Vengeance Player Android (`5.4`) | Vengeance Desktop (`v1.3.0`) | Cross-Device |
| :--- | :---: | :---: | :---: |
| **Zero Telemetry & Ad-Free** | Yes | Yes | Yes |
| **Unified Vengeance Star Brand & Theme Presets (6 Presets)** | Yes | Yes | Yes |
| **Matte / Glossy / Liquid Glass Surface Switcher** | Yes | Yes | Yes |
| **Quick-FX (Slowed+Reverb / Nightcore / Bass Aura)** | Yes | Web Audio DSP | — |
| **Vengeance Link (LAN Remote & Track Handoff)** | Client & Handoff | Host & QR Generator | Local Wi-Fi |
| **Encrypted `.rfacc` Account & Theme Sync (`VACC v1`)** | Export / Import | Export / Import | File Sync |

---

## Screenshots

<table>
  <tr>
    <td width="33%">
      <img src="https://github.com/user-attachments/assets/056d0d1b-0f26-4d5a-84de-761b769d523c" width="100%" alt="Vengeance Player - Home" />
    </td>
    <td width="33%">
      <img src="https://github.com/user-attachments/assets/3eafba36-8dfb-46e6-82e9-0fcfb63dfe19" width="100%" alt="Vengeance Player - Now Playing" />
    </td>
    <td width="33%">
      <img src="https://github.com/user-attachments/assets/3798841a-5649-418a-8cf0-85eeac95e156" width="100%" alt="Vengeance Player - Library" />
    </td>
  </tr>
  <tr>
    <td width="33%">
      <img src="https://github.com/user-attachments/assets/2f34eca1-101f-4be2-9807-ce0ebdd6aa7b" width="100%" alt="Vengeance Player - Spotify Sync" />
    </td>
    <td width="33%">
      <img src="https://github.com/user-attachments/assets/4a2617d2-6023-4cfc-95bf-d8080312835c" width="100%" alt="Vengeance Player - Appearance" />
    </td>
    <td width="33%">
      <img src="https://github.com/user-attachments/assets/016b2c92-26c2-4945-b07a-1d071990c05e" width="100%" alt="Vengeance Player - Stats" />
    </td>
  </tr>
</table>

> *Tip: Updated screenshots for v5.4 (Quick-FX Sheet, Obsidian Emerald / Solar Amber, Vengeance Link & `.rfacc` Sync) can be added under `docs/screenshots/`.*

---

## Installation & SHA-256 Verification

1. Download `app-gms-mobile-arm64-release.apk` from the [Latest Release](https://github.com/VengeanceUtilities/VengeancePlayer/releases/latest) or [vengeanceutilities.de](https://vengeanceutilities.de).
2. Verify the APK SHA-256 digest against the release notes (`SHA256SUMS.txt`):
   ```bash
   sha256sum app-gms-mobile-arm64-release.apk
   ```
3. Install on Android 8.0+ (allow *Install unknown apps* if prompted).

## Build from source

Requirements: **JDK 21**, **Android SDK (API 37)**, **Gradle Wrapper**.

```bash
git clone https://github.com/VengeanceUtilities/VengeancePlayer.git
cd VengeancePlayer
./gradlew :app:testGmsMobileArm64DebugUnitTest
./gradlew :app:assembleGmsMobileArm64Debug -x checkGmsMobileArm64DebugAarMetadata
```

Output debug APK: `app/build/outputs/apk/gmsMobileArm64/debug/app-gms-mobile-arm64-debug.apk`.
To build a signed public release APK (`com.vengeance.player`), configure a release signing keystore in `local.properties` / environment variables and run `:app:assembleGmsMobileArm64Release`.

---

## Credits

Vengeance Player builds upon open-source foundations from:
- **InnerTune** by [z-huang](https://github.com/z-huang/InnerTune)
- **ArchiveTune** by [rukamori](https://github.com/rukamori/ArchiveTune)

---

## License

Distributed under the **GNU General Public License v3.0 (GPL-3.0)**. See the [LICENSE](LICENSE) file for details.

> Built by **UpperEchelon** · **Vengeance Utilities** ([vengeanceutilities.de](https://vengeanceutilities.de) · [@upperechelon.dev](https://instagram.com/upperechelon.dev))
>
> [![Discord](https://img.shields.io/badge/Discord-Join%20Server-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/JKddehtTKT)
