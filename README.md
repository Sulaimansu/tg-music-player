# TG Music

> **Unofficial app.** TG Music is an independent, unofficial client that uses the Telegram API. It is not made or endorsed by Telegram. It is shared with friends and not promoted publicly.

A small open-source Android app that plays the music from your Telegram channels and groups.
Kotlin, Jetpack Compose, TDLib (via tdl-coroutines) and Media3.

- Sign in inside the app (phone, code, 2FA password)
- Pick a channel or group
- Track list built from its audio messages
- Background playback with a media notification (play/pause, next/previous, seek)
- Tracks are downloaded with TDLib on demand and cached on the device

## Install

Download the APK from the [Releases](../../releases) page.

## Build

You need your own Telegram `api_id` and `api_hash` from <https://my.telegram.org>. They are never committed.

Locally, put them in `local.properties`:

```
tg.api.id=123456
tg.api.hash=your_api_hash
```

Then `gradle assembleRelease`. In CI they come from the repository secrets `TG_API_ID` and `TG_API_HASH`.
Pushing a tag like `v0.1.0` builds the APK and publishes a GitHub Release.

## License

MIT
