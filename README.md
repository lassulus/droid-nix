# droid-nix

droid-nix is an Android terminal app with Nix inside. The whole environment
(packages, shell, services, terminal settings) is a Nix flake, and
`droid-nix switch` builds and activates it, like `nixos-rebuild switch`. All
of nixpkgs is available for aarch64 from cache.nixos.org, without root.

## What it looks like

`~/.config/droid-nix/droid-nix.nix`:

```nix
{ pkgs, ... }:
{
  environment.packages = with pkgs; [ git ripgrep htop mpv ];
  user.shell = "${pkgs.zsh}/bin/zsh";

  services.sshd.enable = true;                      # ssh into the phone, port 8022
  services.sshd.authorizedKeys = [ "ssh-ed25519 AAAA... you@laptop" ];
  services.pipewire.enable = true;                  # sound, e.g. for mpv
  android-integration.api.enable = true;            # notifications, clipboard, location, ...
  android-integration.setup-storage.enable = true;  # Downloads, DCIM, ... in ~/storage
}
```

```sh
droid-nix switch                     # apply it
nix run nixpkgs#cowsay -- hi         # or run something without installing it
droid-nix-notification -t done -c "build finished"
mpv ~/storage/downloads/talk.mp4     # plays through the phone's speaker
```

What people use it for: a dev box in the pocket (git, editors, compilers,
`nix build`), ssh to servers, network debugging (`ping`, `dig`, `nmap -sT`,
`curl`) that sees the phone's VPN and DNS, scripts that Tasker or other apps
trigger, and a small desktop (sway or X11 apps) shown inside the app.

The configuration can live in a git repo next to your NixOS machines:
`droid-nix switch --flake github:you/config#phone`.

## How it differs from Nix-on-Droid

droid-nix started from Nix-on-Droid's modules, and most options are the
same. Underneath it is different:

- **No proot.** Nix-on-Droid runs every program under proot, which
  intercepts each file access with ptrace. droid-nix has its own in-process
  launcher (seccomp and a userspace ELF loader). On a Pixel 8a, `du -s` over
  a store path is 21× faster, `nix-store --verify-path` 5.5× and a small
  `nix-build` 3.9× ([measurements](https://github.com/lassulus/droid-nix/issues/1)).
- **A current app.** It targets Android 16 (API 36) instead of Termux's API
  28, so Play Protect does not block it, and it is a small app of its own
  rather than a Termux fork.
- **Built in:** Termux:API (no extra app), sound through PipeWire, a desktop
  view, adb to the phone itself, RUN_COMMAND for Tasker, services started at
  boot, and DNS that follows the phone's network and VPN.
- **Flakes only.** No channels, no `system.stateVersion`.

It installs next to Termux and Nix-on-Droid without interfering with them,
and needs Android 8 or later on an arm64 phone.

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

## License

The Nix code derived from Nix-on-Droid is MIT licensed (`LICENSE`, `AUTHORS`).
The app (`app/`) is GPLv3 like Termux, whose code it builds on. See `NOTICE`.
