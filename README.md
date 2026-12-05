# RythmGram

> **Unofficial app.** RythmGram is an independent, unofficial client that uses the Telegram API. It is not made or endorsed by Telegram. It is shared with friends and not promoted publicly.

A small open-source Android app that plays the music from your Telegram channels and groups.
Kotlin, Jetpack Compose, TDLib (via tdl-coroutines) and Media3.

## Features

- Telegram sign-in (phone, code, 2FA)
- Channels and groups as sources; their audio messages form the library
- Background playback with media notification
- On-demand downloads with a local cache
- Queue and position restored on restart
- Home screen with saved themes: player, lyrics, clock, visualizer, particles, picture or video background
- Synced lyrics with a timing offset setting
- Song card, exportable as video
- Live wallpaper of the Home screen (experimental)
- Launcher widgets: tab shortcut, next-theme switch
- English and Arabic interface

## Online lookups (optional)

A Settings switch ("Online lookups", on by default) controls two features:

- **Genre**: filled in slowly in the background from [MusicBrainz](https://musicbrainz.org) (at most 1 request per second, answers cached on the device). Sent: song title and artist. MusicBrainz tags are community data under CC BY-NC-SA; this app is non-commercial.
- **Lyrics**: fetched from [LRCLIB](https://lrclib.net) only when you open the lyrics view of a song, never automatically. Sent: title, artist, album and duration.

Nothing else is sent, and requests carry the User-Agent `RythmGram/<version> (https://github.com/Sulaimansu/tg-music-player)`. Turn the switch off to disable all of it.

## Install

Download the APK from the [Releases](../../releases) page and install it (Android 7.0 or newer).

## Build

You need your own Telegram `api_id` and `api_hash` from <https://my.telegram.org>. They are never committed.

Locally, put them in `local.properties`:

```
tg.api.id=123456
tg.api.hash=your_api_hash
```

Then `gradle assembleRelease`. In CI they come from the repository secrets `TG_API_ID` and `TG_API_HASH`.
Pushing a tag like `v0.1.0` builds the APK and publishes a GitHub Release. Release builds are signed in CI with a key held in the repository secrets; a local build is not signed with it.

Notes: all app data (library, queue, Home themes, settings) is stored as JSON in the app's private folder on the device. There is no server and no analytics.

## License

MIT
