# Copyright (c) 2019-2022, see AUTHORS. Licensed under MIT License, see LICENSE.

# Inspired by
# https://github.com/NixOS/nixpkgs/blob/master/nixos/modules/config/locale.nix
# (Copyright (c) 2003-2019 Eelco Dolstra and the Nixpkgs/NixOS contributors,
#  licensed under MIT License as well)

{ config, lib, pkgs, androidApp, ... }:

with lib;

let
  tzdir = "${pkgs.tzdata}/share/zoneinfo";
  nospace = str: filter (c: c == " ") (stringToCharacters str) == [ ];
  timezoneType = types.nullOr (types.addCheck types.str nospace)
    // { description = "null or string without spaces"; };

  # A link to /etc/zoneinfo/ZONE for Android's time zone, written by the app
  # (app/src/main/java/us/lassul/droidnix/Zone.java).
  androidLocaltime = "${androidApp.dataDir}/files/localtime";
in

{

  ###### interface

  options = {

    time.timeZone = mkOption {
      default = null;
      type = timezoneType;
      example = "America/New_York";
      description = ''
        The time zone used when displaying times and dates. See <link
        xlink:href="https://en.wikipedia.org/wiki/List_of_tz_database_time_zones"/>
        for a comprehensive list of possible values for this setting.
        If null, droid-nix uses the phone's time zone and follows its
        changes (in the settings, or automatically after travelling);
        a zone tzdata does not know means UTC.
      '';
    };

  };


  ###### implementation

  config = {

    environment = {
      etc = {
        zoneinfo.source = tzdir;
        localtime.source =
          if config.time.timeZone != null
          then "/etc/zoneinfo/${config.time.timeZone}"
          else androidLocaltime;
      };

      sessionVariables.TZDIR = "/etc/zoneinfo";
    };

  };
}
