<div align="center">

<img src="app/src/main/res/drawable-nodpi/blaze_logo.png" width="140" alt="UltraMuz logo: an open U with a play button inside it, between headphones" />

# UltraMuz

**A free, open-source music player and YouTube Music client for Android.**

</div>

---

## Built on Blazify

UltraMuz is a modified version of [Blazify](https://github.com/rajendra7169/blazify) by
[Rajendra Pandey](https://github.com/rajendra7169). Most of what you see and hear is Blazify's
work. UltraMuz is a separate app, not an official Blazify build: please don't report its
problems to Blazify.

## What is different

- **Its own app:** UltraMuz has its own name, logo and id, so it installs beside Blazify and not over it.
- **Lists you can pause:** the big button on a playlist, an album or an artist shows Pause while
  that list plays, and carries on from the same place after a pause.
- **Search keeps up with you:** a search you cleared stays cleared, and going back shows your last
  words instead of the first ones.
- **Rows of cards keep their height** as you swipe them, so the page below no longer jumps.
- **Menus and sheets fit the screen:** they stop just under the status bar, and a row of buttons
  shows a piece of the next one when there are more to swipe to.
- **Music on this device** takes you to the app's settings when Android no longer asks for the permission.
- **Updates and problem reports** use only this repository.

Every change is in the [commit history](https://github.com/efimov-r/UltraMuz/commits/main).

## Features

- **Online music:** songs, albums, artists, playlists and podcasts from YouTube Music. Signing in is optional.
- **Your own music:** plays the files already on your phone, and lets you browse them by folder.
- **Downloads:** save songs, albums and playlists to listen without a connection.
- **Lyrics:** synced word by word when the source has it, with translation.
- **Equalizer:** ten bands, 13 presets, bass boost, surround and reverb.
- **Player designs:** Classic, Ring, Full Art, Record, Cassette, Radio and Video Art, with colours from the album art.

## Install

There are no releases yet, so for now you build the app yourself. It runs on **Android 8.0** or newer.

You need JDK 21 and the Android SDK, with its path in `local.properties` as `sdk.dir`.

```
git clone https://github.com/efimov-r/UltraMuz.git
cd UltraMuz
./gradlew :app:assembleFossRelease
```

On Windows, run `gradlew.bat` instead of `./gradlew`. The APK is
`app/build/outputs/apk/foss/release/app-foss-release.apk`, signed with your own debug key.

## Found a problem?

Open an [issue](https://github.com/efimov-r/UltraMuz/issues). In the app, **Settings → Report a problem**
fills in the version and the phone for you.

## Thank you

UltraMuz stands on the work of these projects and the people behind them:

| Project | Authors |
|---|---|
| **Blazify** | [Rajendra Pandey](https://github.com/rajendra7169) |
| **Metrolist** | [Mo Agamy](https://github.com/mostafaalagamy) · [Nyx](https://github.com/nyxiereal) |
| **OuterTune** | [Davide Garberi](https://github.com/DD3Boh) · [Michael Zh](https://github.com/mikooomich) |
| **InnerTune** | [Zion Huang](https://github.com/z-huang) · [Malopieds](https://github.com/Malopieds) |

Lyrics come from Better Lyrics, LRCLIB, KuGou and Paxsenix. Song recognition is based on MusicRecognizer.

## Disclaimer

This project is not affiliated with, funded, authorized, endorsed by, or in any way associated
with YouTube, Google LLC, or any of their affiliates and subsidiaries. All trademarks belong to
their respective owners.

## License

[GNU General Public License v3.0](LICENSE), the same as Blazify. See [NOTICE](NOTICE).
