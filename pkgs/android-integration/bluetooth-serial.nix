{ runCommandCC
, androidApp
}:

runCommandCC "droid-nix-bluetooth-serial" { } ''
  mkdir -p $out/bin
  $CC -O2 -Wall -s -DSOCKET_PATH='"${androidApp.dataDir}/files/bluetooth.sock"' \
    -o $out/bin/droid-nix-bluetooth-serial ${./bluetooth-serial.c}
''
