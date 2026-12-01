# Spec: Glances Android app prototype (native widgets)

Label: `ready-for-agent`

## Problem Statement

I run several Linux servers (a single-board computer at home and a few cloud VMs), each exposing a Glances REST API over Tailscale. Today the only way I see their health on my phone is through Home Assistant: its Glances integration creates ~140 sensors, and I squeeze a summary into HA's Template widget using Jinja and HTML. That widget is fragile (text alignment depends on how the widget centres HTML, no real tables, `<table>` is ignored, emoji widths break column alignment) and it only exists because Home Assistant is in the middle. Anyone without Home Assistant has no good way to glance at their servers from a phone home screen.

## Solution

A standalone Android app that talks directly to one or more Glances servers and provides native home-screen widgets. The user adds a server by URL (and optional password), the app detects which Glances API version it speaks, and shows live health: up/down, CPU, memory, load, fullest disk, network throughput, uptime and running containers. Two widgets give an at-a-glance view without opening the app: one for a single server, one table of all servers. Widgets refresh in the background on Android's allowed schedule (every 15 minutes), on demand via a refresh button, and whenever the app is opened.

## User Stories

1. As a server owner, I want to add a Glances server by entering its URL, so that the app can show its health.
2. As a server owner, I want to give each server a friendly name, so that "Box 1" appears instead of an IP address.
3. As a server owner, I want to enter an optional username and password, so that I can connect to Glances instances started with `--password`.
4. As a server owner, I want my password stored encrypted on the device, so that losing my phone does not leak server credentials in plain text.
5. As a server owner, I want the app to test the connection when I save a server, so that I know immediately if the URL or password is wrong.
6. As a server owner, I want a clear error when a server is unreachable, wrong-password, or not a Glances API, so that I can fix the setup.
7. As a server owner, I want the app to detect the Glances API version automatically, so that I do not need to know whether my box runs Glances 3 or 4.
8. As a server owner running Glances 3.3, 3.4 and 4.x on different boxes, I want all of them to work side by side, so that I can monitor a mixed fleet.
9. As a server owner, I want to edit a server's name, URL and credentials, so that I can fix mistakes or follow a move.
10. As a server owner, I want to delete a server, so that retired boxes disappear from the app and widgets.
11. As a server owner, I want to reorder servers, so that the most important ones appear first in lists and the table widget.
12. As a server owner, I want to see a list of all my servers with a status dot, so that I can see at a glance which ones are up.
13. As a server owner, I want to see CPU usage for each server, so that I can spot a busy box.
14. As a server owner, I want to see memory usage for each server, so that I can spot memory pressure.
15. As a server owner, I want to see the fullest disk for each server, so that I notice a filling drive even if it is not the root disk.
16. As a server owner, I want to see every disk on a server's detail screen, so that I can tell which mount is filling.
17. As a server owner, I want to see current network in/out rates, so that I can tell if a box is busy transferring.
18. As a server owner, I want to see how long a server has been up, so that I can notice unexpected reboots.
19. As a server owner, I want to see how many containers are running, so that I notice when a service has stopped.
20. As a server owner, I want to see the list of containers and their state on the detail screen, so that I can see which one stopped.
21. As a server owner, I want to see CPU temperature when the server reports it, so that I can catch an overheating box.
22. As a server owner, I want to see load average, so that I can compare load to core count.
23. As a server owner, I want values to show as "not reported" rather than crash or show 0 when a plugin is disabled on the server, so that partially configured servers still work.
24. As a server owner, I want to pull to refresh, so that I get current numbers on demand.
25. As a server owner, I want the app to refresh all servers when I open it, so that I never act on stale data.
26. As a server owner, I want to see when each server's data was last fetched, so that I know how fresh it is.
27. As a server owner, I want colour cues (green/yellow/red) at sensible thresholds for CPU, memory and disk, so that problems stand out.
28. As a server owner, I want a small widget for one chosen server, so that my most important box is always on my home screen.
29. As a server owner, I want to pick which server a single-server widget shows when I place it, so that I can have several such widgets for different boxes.
30. As a server owner, I want a larger widget that shows all servers as a properly aligned table, so that I can see the whole fleet at once.
31. As a server owner, I want the table widget's columns to stay aligned regardless of name length or emoji, so that it is readable at a glance.
32. As a server owner, I want widgets to show a clear "down" state when a server does not respond, so that I notice outages from my home screen.
33. As a server owner, I want widgets to show when they were last updated, so that I know if the data is stale.
34. As a server owner, I want a refresh button on widgets, so that I can update them without opening the app.
35. As a server owner, I want tapping a widget to open that server (or the server list) in the app, so that I can dig into details.
36. As a server owner, I want widgets to refresh in the background periodically, so that they stay reasonably current without my action.
37. As a server owner, I want background refresh to be battery-friendly, so that the app does not drain my phone.
38. As a server owner, I want widgets to follow the system light/dark theme, so that they fit my home screen.
39. As a server owner, I want widgets to resize sensibly, so that they look right in different grid sizes.
40. As a server owner, I want the app to work over Tailscale with plain HTTP when I explicitly allow it for a server, so that I can use my existing Glances setup without certificates.
41. As a server owner, I want the app to warn me when I enable plain HTTP, so that I do not accidentally send credentials unencrypted over the internet.
42. As a server owner, I want HTTPS URLs (for example from `tailscale serve`) to work without extra setup, so that the secure path is the easy one.
43. As a server owner, I want an optional notification when a server goes down, so that I learn about outages without looking at the widget.
44. As a server owner, I want an optional notification when a disk passes a threshold (default 85%), so that I can clean up before it fills.
45. As a server owner, I want not to be re-notified every refresh for the same ongoing problem, so that notifications are not spammy.
46. As a server owner, I want to turn notifications on or off per server, so that a noisy test box does not bother me.
47. As a new user, I want short setup help explaining how to run Glances as an API (`glances -w --disable-webui`) and how to reach it safely (Tailscale, `tailscale serve`), so that I can get started without reading Glances docs.
48. As a new user, I want the app to never suggest exposing Glances to the public internet, so that I do not create a security hole.
49. As a server owner, I want the app to work offline gracefully (showing last known data, marked stale), so that it is still useful without connectivity.
50. As a server owner, I want my server list to survive app updates, so that I do not have to re-enter everything.

## Implementation Decisions

- **Platform**: Kotlin, Jetpack Compose for the app UI, Jetpack Glance (`androidx.glance` appwidget) for widgets, WorkManager for background refresh, DataStore for settings and the server list, Android Keystore–backed encryption for credentials. No foreground service.
- **Modules** (deep modules, small interfaces):
  - **Server registry**: owns the list of configured Servers (id, name, base URL, optional credentials, allow-plain-HTTP flag, notification prefs, sort order). Interface: list/observe, add, update, remove, reorder. Credentials are stored encrypted and never logged.
  - **Glances client**: the only module that knows Glances. Interface: "fetch a Snapshot for this Server" and "probe this Server" (returns detected API version and available plugins, or a typed error). Internally holds one adapter per API dialect.
  - **Snapshot model**: the app's domain type, independent of Glances JSON. A Snapshot has: server id, fetched-at time, reachability (up / down with typed reason: unreachable, auth failed, not Glances, timeout), CPU %, memory %, load (1/5/15 and core count when available), disks (mount, used %, used/total bytes), network interfaces (rx/tx bytes per second), uptime (duration), containers (name, state; plus running count), temperatures (label, °C). Every metric is optional, because any plugin may be disabled on the server.
  - **Snapshot store**: caches the latest Snapshot per Server so widgets and UI render instantly and offline, marked stale by age.
  - **Refresh coordinator**: refreshes all Servers in parallel with a per-request timeout, writes to the Snapshot store, triggers widget updates and evaluates alerts. Invoked by WorkManager periodic work (15-minute minimum), by app start, by pull-to-refresh and by the widget refresh action.
  - **Alert evaluator** (optional for MVP): pure function from (previous Snapshot, new Snapshot, prefs) to notifications to emit, with de-duplication so an ongoing condition notifies once and a recovery notifies once.
  - **Widgets**: a single-server widget and an all-servers table widget, rendered only from the Snapshot store (never fetching directly inside composition).
  - **App UI**: server list, server detail, add/edit server with connection test, settings.
- **API version detection**: probe v4 first (`/api/4/status`), fall back to v3 (`/api/3/pluginslist`). Decide which plugins to read from the server's plugin list, not from the version number alone. Observed in the user's fleet: Glances 3.3 exposes containers as the `docker` plugin, while Glances 3.4 already exposes `containers` under `/api/3`, and 4.x uses `containers` under `/api/4`.
- **Requests**: fetch the small per-plugin endpoints the Snapshot needs (cpu, mem, load, fs, network, uptime, containers/docker, sensors) rather than the full "all" payload, so refreshes stay light. A plugin that returns 404 (disabled on the server) yields an absent metric, not an error.
- **Normalisation**: each dialect adapter is responsible for units and shapes: network counters become bytes/second, uptime strings such as `"1 day, 5:16:00"` become durations, disk usage uses the server-reported percent. Field names differ between versions and must be verified against recorded fixtures from real 3.3, 3.4 and 4.x servers.
- **Transport security**: HTTPS by default. Plain HTTP only for Servers where the user explicitly enabled it (with a warning), implemented with a network security policy that permits cleartext for those hosts. Basic auth only sent over HTTPS or explicitly-allowed HTTP.
- **Widget refresh**: periodic WorkManager job at 15 minutes (platform minimum), plus refresh on app open and on the widget's refresh action. Widgets show the Snapshot's fetched-at time.
- **Table widget layout**: real Glance rows/columns with fixed column widths, so alignment does not depend on text or emoji width.
- **Thresholds**: green < 70%, yellow 70–85%, red > 85% for CPU, memory and disk (same as the user's existing HA dashboard), configurable later.

## Testing Decisions

- **Good tests** exercise external behaviour through a seam: given server responses, what Snapshot (or widget content) comes out. They do not assert on internal adapter structure, JSON parsing calls or WorkManager internals.
- **Seam 1 (primary): Glances client → Snapshot.** Run the client against a fake HTTP server (OkHttp MockWebServer or equivalent) serving recorded JSON fixtures captured from real Glances 3.3, 3.4 and 4.x servers (the user's servers run exactly these versions and can supply fixtures). Cover: version detection, disabled plugins (404), wrong password (401), non-Glances responses, timeouts, the `docker` vs `containers` difference, uptime string parsing, network rate normalisation, multiple disks.
- **Seam 2: Snapshots → widget content.** Use Glance's unit-test support to render both widgets from fixed Snapshot lists and assert on visible text and state (up/down, stale marker, thresholds, column content), including long names and missing metrics.
- **Alert evaluator** (if built) is a pure function and tested directly with Snapshot pairs: down, recovered, disk crossing threshold, ongoing condition not re-notifying.
- No tests on Compose screen internals for the MVP beyond a smoke test that the server list renders from a store.
- **Prior art**: none in this workspace (new project). Follow standard Android testing setup (JUnit, coroutines test, MockWebServer, Glance appwidget testing).

## Out of Scope

- Pending OS-update counts and "update needed" indicators: Glances does not report them. The user's existing setup pushes these to Home Assistant from a separate script; integrating that is a later feature.
- Historical charts and long-term storage of metrics.
- Controlling servers (restarting containers, killing processes, running commands).
- Process list views (the user's servers deliberately disable Glances' process list because command lines can contain secrets).
- iOS, Wear OS and tablet-specific layouts.
- Sub-15-minute background widget refresh or any foreground service.
- Server discovery (zeroconf/mDNS) and Tailscale API integration.
- Play Store release work (listing, privacy policy, monetisation).

## Further Notes

- The Jetpack library is called Glance; the server tool is Glances. Name app modules so the two are not confused.
- Never recommend or default to exposing Glances on a public interface. Setup help should point to Tailscale (or a LAN) and `tailscale serve` for HTTPS.
- Check the Play Store for existing Glances clients before investing beyond the prototype.
- Real test targets available: Box 1 (Glances 3.3, v3 API, `docker` plugin), Box 2 (Glances 3.4, v3 API, `containers` plugin), Box 3 and Box 4 (Glances 4.3, v4 API).
