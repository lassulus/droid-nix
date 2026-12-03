# The launcher

`bootstrap/launcher/launcher.c` runs every process of a droid-nix session
in the view of the bind table in `modules/environment/login/login.nix`
(`/nix`, `/etc`, `/tmp`, ... and `/android` for the real root). It does what
proot did, but in-process instead of with ptrace:

- a seccomp `SECCOMP_RET_TRAP` filter on the path syscalls,
- a SIGSYS handler that translates the paths,
- a userspace ELF loader that starts each new program, so every execve
  keeps the handler.

A session runs under it when `/proc/self/status` shows `TracerPid: 0` and
`Seccomp_filters: 2` (Android's and the launcher's). Background,
measurements and limits: [issue 1](https://github.com/lassulus/droid-nix/issues/1).

## Why it is a native library

Apps that target API 29 or later may not execve files in their data
directory, but may mmap them with `PROT_EXEC`. The launcher never execve's a
program there: it maps each program and its ld.so itself, and a trapped
execve re-execs the launcher. The APK ships it as
`lib/arm64-v8a/liblauncher.so`, which Android extracts to a directory the
app may execute from. The app passes that directory to the login as
`$DROID_NIX_NATIVE_LIB_DIR` and runs the login script with `/system/bin/sh`.

The launcher is cross-compiled like the bootstrap (static musl). A change
to it needs a new APK; `droid-nix switch` does not update it.

## Hard links

Android denies hard links to apps, so they are emulated like proot's
`--link2symlink`: the first `ln a b` moves `a` into the link store
`/nix/.l2s` and makes `a` and `b` symlinks to it, with the link count kept
next to it. `stat`, `lstat`, `readlink`, `getdents` and `/proc/self/exe` see
a regular file with that count as `st_nlink`; `rm` and `mv` over a name
count down, and the last name removes the file. A file left with one name
stays in the link store; programs that write files with link and unlink
(libgit2 in nix's tarball cache) leave such files there.

## Differences from proot

- no `--sysvipc` emulation; `mount` and `umount` fail with ENOSYS (Android
  denies them to apps; proot emulates bind mounts);
- the first hard link of a file needs write access to its directory (the
  file is moved), so `nix store optimise` fails on the read-only store, as
  under proot;
- linking an fd (`AT_EMPTY_PATH`, `/proc/self/fd/N`) is not emulated, and
  `/proc/self/fd/N` of a file opened through a hard link shows its path in
  the link store;
- a program that installs its own SIGSYS handler conflicts with the
  launcher's;
- `ps` shows `liblauncher.so` as the name and the launcher's command line
  for every process.

The app data path (`/data/data/us.lassul.droidnix`) and the package id are
defined once on the Nix side, in `android-app.nix`.
