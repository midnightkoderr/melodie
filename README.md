<img src="branding/icon.svg" alt="Melodie app icon" width="96">

# 🎧 Melodie

**Offline FOSS sleep and focus sounds for Android.** Binaural beats, colored noise and layered ambient soundscapes. No ads, no trackers, no internet permission.

## ✨ Features

- **Binaural beats** synthesized in real time, with adjustable carrier and beat frequencies
- **Speaker mode:** a pulsing tone at the same beat frequency, for listening without headphones
- **Brainwave presets:** Delta 2 Hz, Theta 6 Hz, Schumann 7.83 Hz, Alpha 10 Hz, SMR 14 Hz, Beta 18 Hz, Gamma 40 Hz
- **Colored noise:** white, pink or brown, generated on the device, with a warmth slider to soften the hiss
- **Frequency tab:** play any tone from 20 Hz to 20 kHz as a sine, square, triangle or sawtooth wave, with sweep and pulse
- **27 ambient sounds:** rain, storm, water, nature, indoor, travel and music, each with its own volume
- **One kind at a time:** beats, noise, a frequency or ambient sounds, while ambient sounds can be layered with each other
- **Saved mixes**, plus JSON export and import for backups
- **Sleep timer:** 15, 30, 45 or 60 minutes, fading out over the last 30 seconds, 1 minute or 5 minutes
- **Background playback** with notification controls, on its own or alongside a podcast or audiobook
- **True black theme** for night use

> 🎧 Headphones are required for the binaural effect. Without them, use speaker mode.

## 🔒 Privacy

Melodie does not request internet or network-state permission. Your settings and mixes stay on your device unless you export them.

## 🛠️ Build

You need Android 8.0 (API 26) or newer to run it, and JDK 17 or newer plus the Android SDK (platform 37.1) to build it.

```bash
git clone https://github.com/midnightkoderr/melodie.git && cd melodie && ./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

Built with Kotlin, Jetpack Compose (Material 3), `AudioTrack` and AndroidX Media3.

## 🎵 Audio credits

The recordings come from their own authors, under CC0, public domain, CC BY and CC BY-SA terms. See **[credits.md](credits.md)** for the author, licence and source of every file. The same credits are shown in the app.

Many thanks to those authors, and to the [Blanket](https://github.com/rafaelmardojai/blanket) and [Blankie](https://github.com/codybrom/Blankie) projects, where many of the sounds were collected.

## 💡 Inspiration

Melodie was inspired by **Metiq**, which shaped how the app was built. Adding more sounds and binaural capabilities was a key goal in its development.

## 📄 License

- **Code:** GNU General Public License v3, see [LICENSE.md](LICENSE.md)
- **Audio:** not covered by the GPL. Each file keeps the licence listed in [credits.md](credits.md).

## 🤖 AI disclaimer

This project was **built with the help of AI**, including its code, documentation and the gathering of audio and licence information. It may contain bugs, mistakes or inaccurate attributions.

It is provided **"as is", without warranty of any kind**. To the extent permitted by law, the maintainer is not responsible for any damage, data loss or other harm arising from its use. Check the code and the licences yourself before relying on or redistributing them. If you spot a wrong credit, please open an issue.

## ⚠️ Health and safety

Melodie is not a medical device, and no health benefit is promised. Listen at a low volume. Do not use it while driving or operating machinery. If you have epilepsy, a seizure history or another relevant condition, ask a doctor before using binaural beats.
