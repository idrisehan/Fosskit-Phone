<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" alt="Fosskit Phone Logo" width="110" />

# Fosskit Phone

**A minimalist, pure-black OLED offline open-source dialer for Android.**

[![License](https://img.shields.io/badge/License-GPL--3.0-black.svg?style=flat-square)](LICENSE)
[![Release](https://img.shields.io/github/v/release/idrisehan/Fosskit-Phone?color=black&style=flat-square)](https://github.com/idrisehan/Fosskit-Phone/releases)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B-black.svg?style=flat-square)](https://github.com/idrisehan/Fosskit-Phone/releases)

</div>

---

## Overview

**Fosskit Phone** is an ad-free, open-source Android dialer crafted for speed, clarity, and privacy on AMOLED/OLED displays. Built with **Kotlin**, **Jetpack Compose**, and **Material 3**, it pairs a zero-clutter monochrome interface with T9 smart dialing, Dual-SIM support, call waiting, conference merging, and local JSON call history backup—operating completely offline without telemetry or internet permissions.

---

## Features

- **Pure-Black OLED Interface:** True `#000000` OLED default, Dark (`#1E1E1E`), and Light themes with 6 custom accent color palettes.
- **Smart Recents & Favorites:** Consecutive call grouping, Missed call filter, instant search, scrolling top Favorites strip, and quick actions (Add, Copy, SMS, Block, Delete).
- **Contacts & T9 Dialpad:** Fast T9 smart search, deduplicated contact lists, full contact profile viewing, and optional haptic vibrations and DTMF tones.
- **Full In-Call Experience:** Custom incoming call notifications, Call Waiting (Hold & Answer / Swap), Conference Call merging, Bluetooth/Speaker audio routing, and proximity sensor screen-off.
- **Dual-SIM Support:** Clean SIM chooser dialog when placing calls on Dual-SIM devices.
- **Local Backup & Restore:** Export and import your call history locally as JSON.
- **Offline & Private:** Zero ads, zero analytics, and zero internet permissions—your call logs and contacts stay strictly on your device.

---

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="100%" alt="Fosskit Phone Showcase" />
</p>

---

## Download & Installation

### GitHub Releases (Direct APK)
Download the latest release APK (`v1.0.0`) directly from the [**Releases**](https://github.com/idrisehan/Fosskit-Phone/releases/latest) page.

### F-Droid
Official F-Droid inclusion is currently in review ([`rfp#5136`](https://gitlab.com/fdroid/rfp/-/work_items/5136)).

---

## Tech Stack

- **Language:** Kotlin
- **UI Toolkit:** Jetpack Compose (Material 3)
- **Telephony Engine:** Android Telecom APIs (`InCallService`, `RoleManager`)
- **Data & Storage:** Jetpack DataStore, `ContentProvider` & `ContentObserver`

---

## Building from Source

```bash
git clone [https://github.com/idrisehan/Fosskit-Phone.git](https://github.com/idrisehan/Fosskit-Phone.git)
cd Fosskit-Phone
./gradlew assembleRelease
