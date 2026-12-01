Glances for Android
Native Android home-screen widgets for your [Glances](https://github.com/nicolargo/glances) servers. The app reads the Glances REST API directly (Glances 3.x and 4.x).

Server setup

```
glances -w --disable-webui
```

For HTTPS, run `tailscale serve --bg 61208` on the server. Plain HTTP must be allowed per server in the app.

**Keep Glances off the public internet.** The Glances API shows a lot about your machine (processes, disks, network, sensors) and has no login by default. Reach it through Tailscale or a similar private network (WireGuard, ZeroTier, a VPN) instead of opening port 61208 on your router or firewall. If you use `tailscale serve`.

Build and test
Needs JDK 21 and the Android SDK.

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
