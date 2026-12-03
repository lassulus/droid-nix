# Running commands from other apps

Tasker and other apps can run commands in droid-nix with Termux's
[RUN_COMMAND intent](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent).
Use it as documented there, with `us.lassul.droidnix` in place of
`com.termux` in the action, extras and permission names, and the service
`us.lassul.droidnix.RunCommandService`.

1. Grant the calling app the permission
   `us.lassul.droidnix.permission.RUN_COMMAND`, in its app info under
   permissions, or with
   `adb shell pm grant <package> us.lassul.droidnix.permission.RUN_COMMAND`.
2. Run commands through the login script, so they get the Nix environment:
   path `/data/data/us.lassul.droidnix/files/usr/bin/login`, arguments e.g.
   `bash`, `-c`, `<command>`.

That permission is the only gate; `allow-external-apps=false` in
`~/.droid-nix/droid-nix.properties` turns external apps off entirely.

Results come back through a PendingIntent; the result directory extras
(`RUN_COMMAND_RESULT_*`) are not supported.

Android refuses calls from an app in the background (no visible activity)
unless that app is exempt from the background start limits, e.g. not
battery optimized. A command in a new session brings droid-nix to the front
only if droid-nix may "Display over other apps".
