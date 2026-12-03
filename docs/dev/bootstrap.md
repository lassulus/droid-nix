# The bootstrap

`bootstrap-aarch64.zip` is the minimal root filesystem the app unpacks on
first start into `/data/data/us.lassul.droidnix/files/usr` (15 MB zipped,
35 MB unpacked). It contains only what the first `droid-nix switch` needs:

- a Nix store with a static Nix 2.34.9 and a static busybox (`/bin/sh` for
  the first login);
- `/etc` with `nix.conf`, `resolv.conf` (1.1.1.1 and 8.8.8.8), `hosts` and
  the CA certificates;
- the `login` scripts that run the first-time setup.

Everything else (bash, coreutils, the user's packages) comes from
cache.nixos.org with the first switch. Zip entries carry no file modes, so
`EXECUTABLES.txt` and `SYMLINKS.txt` list the executables and symlinks for
the app to restore.

```sh
nix build .#bootstrap-aarch64   # result/bootstrap-aarch64.zip
```

It uses the flake's `nixpkgs` input. Nix and busybox are cross-compiled from
x86_64-linux as static musl binaries
(`pkgsCross.aarch64-multiplatform-musl.pkgsStatic`), because cache.nixos.org
has no static aarch64 Nix. Nothing on the device refers to these store paths
after the first switch.

The bootstrap has no upgrade path: a new APK does not touch an existing
installation.

## First login

The first login asks `Flake to build [~/.config/droid-nix]:`. Enter (or no
terminal, e.g. RUN_COMMAND):

1. creates `~/.config/droid-nix` from the flake's default template,
2. runs `nix run github:lassulus/droid-nix -- switch --flake ~/.config/droid-nix`.

A `REF#NAME` instead is built with `droid-nix switch --flake REF#NAME` and
written to `~/.config/droid-nix-flake`.

`droid-nix switch` and `droid-nix build` evaluate the configuration's
`nix.substituters` and `nix.trustedPublicKeys` first and pass them as
`extra-substituters` and `extra-trusted-public-keys`. Each switch adds a
generation to the profile `/nix/var/nix/profiles/droid-nix`.
