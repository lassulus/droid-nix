# droid-nix

droid-nix is a terminal app for Android that runs Nix. You describe the
environment in a flake (packages, shell, terminal settings) and apply it with
`droid-nix switch`, as on NixOS.

It uses [Termux](https://github.com/termux/termux-app)'s terminal, has
[Termux:API](https://github.com/termux/termux-api) built in, and its userland
comes from [Nix-on-Droid](https://github.com/nix-community/nix-on-droid). It is
its own app (`us.lassul.droidnix`) and can be installed next to Termux and
Nix-on-Droid. It needs Android 8 or later on an arm64 phone.

## Install

Add `https://github.com/lassulus/droid-nix` to
[Obtainium](https://github.com/ImranR98/Obtainium) to get updates, or download
`droid-nix-<version>.apk` from the
[releases page](https://github.com/lassulus/droid-nix/releases). Then follow
[Getting started](docs/getting-started.md).

## Documentation

- [Getting started](docs/getting-started.md): first start, changing the
  configuration, phone storage, the terminal, going back
- [Configuration](docs/configuration.md): using your own flake, the module
  options, terminal settings, DNS
- [Installing software](docs/packages.md): packages, `nix run`, searching
- [Running an SSH server](docs/ssh.md)
- [Sound](docs/sound.md): PipeWire, e.g. for mpv
- [Android APIs](docs/api.md): notifications, clipboard, location, ...,
  adb to the phone itself
- [Running commands from other apps](docs/run-command.md): Tasker and
  RUN_COMMAND
- [home-manager, git and an editor](docs/home-manager.md)

Development:

- [The bootstrap](docs/dev/bootstrap.md): what the APK unpacks on first start
- [The launcher](docs/dev/launcher.md): how programs from `/nix` run inside an
  Android app
- [The app](docs/dev/app.md): building the APK, its classes, the Termux code
  it uses
- [Releasing](docs/dev/releasing.md): versions and signing

## Roadmap

1. Done: Termux:API, built into the app (`android-integration.api.enable`).
2. Audit the packages Termux users rely on against termux-packages and fill
   the gaps.
3. Port termux-desktop (Termux:X11 based desktop) as Nix packages/modules.

## License

The Nix code derived from Nix-on-Droid is MIT licensed (`LICENSE`, `AUTHORS`).
The app (`app/`) is GPLv3 like Termux, whose code it builds on. See `NOTICE`.
