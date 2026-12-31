# The app

`app/` is a small gradle project (Java, package `us.lassul.droidnix`).

```sh
nix build .#droid-nix-app
ls result/
# droid-nix-unsigned.apk          as produced by gradle
# droid-nix-unsigned-aligned.apk  zipaligned (4 bytes, 16 KiB pages for .so)
```

The build copies `bootstrap-aarch64.zip` into the app's assets and the
launcher into its native libraries; the APK is about 18 MB. Signing:
[releasing.md](releasing.md).

The toolchain comes from nixpkgs: `androidenv` (platform 36, build-tools
35.0.0, NDK 29.0.14206865, see `pkgs/android-sdk.nix`), Gradle 9.2.1 and
JDK 17. Maven dependencies are pinned in `app/deps.json`; after changing
gradle dependencies, regenerate it with `nix run .#update-deps` (needs
network).

The app targets API level 36 (Android 16), so Play Protect does not block it
as "built for an older version of Android" (Termux stays at 28). It may
still offer to scan it as an unknown app ("Install without scanning" is
under "More details").

## Classes

`app/src/main/java/us/lassul/droidnix/`:

| class | |
|---|---|
| `TerminalActivity` | the terminal, the sessions drawer, the context menu, edge to edge with the system bars and the keyboard |
| `TerminalClient` | keys (Ctrl+Alt shortcuts, the volume keys as Ctrl and Fn), clipboard, bell |
| `ExtraKeys` | the extra keys rows, in Termux's `extra-keys` format |
| `Props` | `~/.droid-nix/droid-nix.properties` |
| `TerminalService` | the sessions as a foreground service, the notification, the wake lock, running commands |
| `Installer` | unpacks the bootstrap asset; `~/storage` |
| `Shell` | the environment, the login, `#!` scripts |
| `AmServer` | droid-nix-am's socket server (`files/am.sock`) |
| `BluetoothSerial` | droid-nix-bluetooth-serial's socket server (`files/bluetooth.sock`) |
| `Dns` | the DNS servers of Android's default network in `files/resolv.conf` |
| `Zone` | Android's time zone as the link `files/localtime` |
| `OpenReceiver` | droid-nix-open, xdg-open |
| `HomeDocumentsProvider` | the home directory in Android's Files app and file picker |
| `RunCommandService`, `BackgroundCommand` | RUN_COMMAND, commands without a terminal |
| `BootReceiver` | starts the services (a login without a session) at boot and after an app update |

## Colors

`modules/terminal.nix` links `terminal.darkColors` to
`~/.droid-nix/colors.properties` and `terminal.lightColors` to
`~/.droid-nix/colors-light.properties`. `TerminalActivity.loadColors` reads
`colors-light.properties` when the night bits of `uiMode` are
`UI_MODE_NIGHT_NO` and the file exists, else `colors.properties`, into
`TerminalColors.COLOR_SCHEME`, resets the colors of all sessions and calls
`updateBackground`. That paints the window behind the system bars with the
background, gives the bars dark icons when the background is light
(luminance above 0.5) and the extra keys the foreground as text color, ANSI
cyan (`color6`) for active modifiers. It also runs when the shown session
changes or a program changes its colors. The activity has
`uiMode` in `configChanges`, so a switch of the system theme does not
recreate it: `onConfigurationChanged` calls `loadColors` when the night bits
changed. The dialogs and menus follow the system theme on their own
(`ThemeUtils`, `NightMode.SYSTEM`).

## DNS

`/etc/resolv.conf` links to `files/resolv.conf`
(`modules/environment/networking.nix`). `Dns` registers a default network
callback in `App.onCreate` and writes that network's DNS servers and search
domains there on every change, through a temp file and a rename, so glibc
sees a new file and rereads it at the next lookup, also in running
programs. With a VPN that applies to droid-nix, the default network is the
VPN.

- No network, or one without DNS servers: the file keeps the last servers
  (an empty file would make glibc ask 127.0.0.1).
- IPv6 link-local servers get their interface index (`fe80::1%12`); those
  without one are left out.
- Until the app has written the file, the activation creates it with
  1.1.1.1 and 8.8.8.8. The bootstrap's `/etc` has those as a plain file.

## Time zone

With `time.timeZone` null, `/etc/localtime` links to `files/localtime`
(`modules/time.nix`); with a zone set, to `/etc/zoneinfo/ZONE` as before.
`Zone` makes `files/localtime` a symlink to `/etc/zoneinfo/ZONE` in
`App.onCreate`, with `TimeZone.getDefault()`, and again on every
`ACTION_TIMEZONE_CHANGED` broadcast (a receiver registered at runtime),
with the zone from its `time-zone` extra: the process' default zone may be
updated only after the broadcast. It creates the link under a temp name and
renames it over the old one, so `/etc/localtime` never goes missing.

- The app does not look for tzdata: the link's target is a path in the
  session's view, which the launcher resolves like any other, through the
  current generation's `/etc/zoneinfo`. A switch that changes tzdata
  applies without the app.
- glibc's `tzset` (which `localtime` calls) stats `/etc/localtime` each
  time and rereads it when the file it reaches changed, so running
  programs see a new zone at their next conversion.
- A zone that tzdata does not have, or no link yet (an app older than this
  module): the link dangles and glibc uses UTC, as with no zone before.
- The bootstrap's `/etc` has no `localtime` (UTC until the first switch).

## Termux code

From termux-app (pinned in `app/sources.json`) the build uses
`terminal-emulator` and `terminal-view` unpatched, with their
`libtermux.so` built with the NDK in Nix.

Termux:API (also pinned in `app/sources.json`) is the module
`app/termux-api`, with the patches in `app/termux-api-patches`:

| patch | |
|---|---|
| 0001 | the receiver class name (the package is not com.termux.api); no log level from Termux:API's preferences |
| 0002 | target API level 36: plain text toasts, mutable reply PendingIntent, notification actions and job scripts through `$PREFIX/bin/login`, no background location check |

It compiles against `app/termux-shared-compat`: the part of Termux's
termux-shared it uses, under the same class names, with droid-nix's values.
A new upstream call fails at compile time and shows what to add there.

The CLI (`libexec/droid-nix-api`) runs `am broadcast` through droid-nix-am to
`us.lassul.droidnix/com.termux.api.TermuxApiReceiver`. The receiver is not
exported: only the app itself (the am socket in its process) can call it.

These permissions are for Termux:API; runtime permissions are only asked
for when a command needs them:

- location: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`,
  `ACCESS_BACKGROUND_LOCATION`;
- `CAMERA`, `RECORD_AUDIO`, `BODY_SENSORS`, `USE_BIOMETRIC` (and
  `USE_FINGERPRINT` from androidx.biometric);
- `READ_CONTACTS`, `READ_CALL_LOG`, `READ_SMS`, `SEND_SMS`,
  `READ_PHONE_STATE`, `CALL_PHONE`;
- `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `NFC`, `TRANSMIT_IR`,
  `SET_WALLPAPER`, `WRITE_SETTINGS` (brightness, granted in the system
  settings);
- `us.lassul.droidnix.sharedfiles.READ_WRITE` (signature, guards
  `droid-nix-share`'s content provider).

### Updating termux-app and Termux:API

`nix run .#update-termux-app` (or `.#update-termux-api`) pins the head of
upstream's default branch, or the rev given after `--`, in
`app/sources.json`. Then run `nix run .#update-deps` and rebuild. For
Termux:API, a compile error names what to add to `app/termux-shared-compat`;
rebase the patches like this:

```sh
git clone https://github.com/termux/termux-api && cd termux-api
git checkout <old rev from app/sources.json>
git am /path/to/droid-nix/app/termux-api-patches/*.patch
git rebase <new rev>               # resolve conflicts, keep the series short
rm /path/to/droid-nix/app/termux-api-patches/*.patch
git format-patch --zero-commit --no-signature -o /path/to/droid-nix/app/termux-api-patches <new rev>
```
