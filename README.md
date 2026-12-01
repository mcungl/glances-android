# Glances for Android

Native Android home-screen widgets for your [Glances](https://github.com/nicolargo/glances) servers. The app reads
the Glances REST API directly (Glances 3.x and 4.x).

## Server setup

```bash
glances -w --disable-webui
```

For HTTPS, run `tailscale serve --bg 61208` on the server. Plain HTTP must be allowed per server in the app.

## Build and test

Needs JDK 21 and the Android SDK.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Docs

- [docs/spec.md](docs/spec.md): product spec
