# Configuration

Your configuration is a flake with a `droidNixConfigurations.<name>` output.
The first start creates one in `~/.config/droid-nix` from this repo's
template; you can also point droid-nix at any flake of your own.

## Your own flake

```nix
droidNixConfigurations.default = droid-nix.lib.droidNixConfiguration {
  pkgs = import nixpkgs { system = "aarch64-linux"; };
  modules = [ ./droid-nix.nix ];
  # optional, enables the home-manager.config option:
  # home-manager-path = home-manager.outPath;
};
```

Build it with `droid-nix switch --flake REF#NAME` (`NAME` defaults to
`default`), e.g. `droid-nix switch --flake github:you/config#phone`. That
flake is remembered in `~/.config/droid-nix-flake`, so later a plain
`droid-nix switch` builds it again. Other arguments go to `nix build`.

Caches in `nix.substituters` and `nix.trustedPublicKeys` are used by the same
switch that adds them.

## Options

The options match Nix-on-Droid's: `environment.packages`,
`environment.etc`, `nix.*`, `user.shell`, `terminal.*`, `time.timeZone`,
`networking.*`, `android-integration.*` and `home-manager.*`. droid-nix
supports flakes only (no channels), has no `system.stateVersion`, and does
not pull in home-manager itself.

`android-integration` installs the Termux commands under droid-nix names
(`termux-NAME` becomes `droid-nix-NAME`, the option
`android-integration.NAME.enable`):

| option | commands |
|---|---|
| `am` | `am`, `droid-nix-am`, `droid-nix-am-socket` |
| `api` | `droid-nix-notification`, `droid-nix-battery-status`, ... ([Android APIs](api.md)) |
| `open` | `droid-nix-open` |
| `open-url` | `droid-nix-open-url` |
| `setup-storage` | `droid-nix-setup-storage` |
| `reload-settings` | `droid-nix-reload-settings` |
| `wake-lock`, `wake-unlock` | `droid-nix-wake-lock`, `droid-nix-wake-unlock` |
| `xdg-open` | `xdg-open` (runs `droid-nix-open`) |
| `adb` | `adb`, `droid-nix-adb-connect` ([adb to the phone itself](api.md#adb-to-the-phone-itself)) |
| `bluetooth-serial` | `droid-nix-bluetooth-serial` ([Bluetooth serial devices](api.md#bluetooth-serial-devices)) |

`android-integration.wakeLock.enable` takes the wake lock at every login and
at boot.

## Terminal settings

`~/.droid-nix/droid-nix.properties` takes these keys of Termux's
`termux.properties`, with the same values: `extra-keys`, `extra-keys-style`,
`extra-keys-text-all-caps`, `allow-external-apps`, `bell-character`,
`back-key`, `volume-keys`, `terminal-transcript-rows`,
`terminal-cursor-style`, `terminal-cursor-blink-rate`,
`terminal-margin-horizontal`, `terminal-margin-vertical`,
`terminal-toolbar-height`, `hide-soft-keyboard-on-startup`,
`soft-keyboard-toggle-behaviour`, `enforce-char-based-input`,
`ctrl-space-workaround`, `terminal-onclick-url-open`,
`disable-hardware-keyboard-shortcuts` and
`shortcut.{create,next,previous,rename}-session`.

The font comes from `terminal.font` in the configuration, the colors from
`terminal.darkColors` and `terminal.lightColors` (`background`, `foreground`,
`cursor`, `color0`-`color15`). The terminal follows the system's dark mode:
in light mode it uses `terminal.lightColors`, in dark mode
`terminal.darkColors`, and switches while it is open. Without
`terminal.lightColors`, `terminal.darkColors` is used in both modes; without
`terminal.darkColors`, Termux's default colors. `terminal.colors` is another
name for `terminal.darkColors`.

```nix
  terminal.darkColors = {
    background = "#000000";
    foreground = "#FFFFFF";
  };
  terminal.lightColors = {
    background = "#FFFFFF";
    foreground = "#000000";
    cursor = "#000000";
  };
```

`droid-nix-reload-settings` applies changes to the running app.


## DNS

droid-nix uses the same DNS servers as Android: those of the Wi-Fi or mobile
network, or of a VPN while one is up. When the network changes, running
programs pick up the new servers at their next lookup.

Until the app has seen a network, 1.1.1.1 and 8.8.8.8 are used. To always
use fixed servers:

```nix
  environment.etc."resolv.conf".source = lib.mkForce (pkgs.writeText "resolv.conf" ''
    nameserver 9.9.9.9
  '');
```

How it works: [The app](dev/app.md#dns).

## Time zone

Without `time.timeZone`, droid-nix uses the same time zone as Android and
follows it when it changes, in the settings or automatically after
travelling. Running programs pick up the new zone at their next time
conversion, without a new session. A zone that droid-nix's tzdata does not
know shows as UTC. To pin a zone:

```nix
  time.timeZone = "Europe/Berlin";
```

How it works: [The app](dev/app.md#time-zone).

## Building on the phone

Most packages come from cache.nixos.org, so a switch only builds a few small
derivations. Bigger builds on the phone can hit Android's limit of 32 child
processes (Android 12 and later, across all apps): the session ends with
"Process completed (signal 9)". Turn on "Disable child process restrictions"
in the developer options, or run
`adb shell settings put global settings_enable_monitor_phantom_procs false`.

## Updating the app

A new APK does not touch an existing installation's files; your
configuration updates with `nix flake update` and `droid-nix switch`. If an
update breaks something, uninstall and reinstall the app. 0.8.0 and later do
not install over 0.7.x: uninstall 0.7.x first.
