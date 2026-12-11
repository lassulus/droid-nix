# Copyright (c) 2019-2024, see AUTHORS. Licensed under MIT License, see LICENSE.
{ config
, lib
, pkgs
, ...
}:
with lib; let
  cfg = config.terminal;
  validColornames =
    [ "background" "foreground" "cursor" ] ++
    (builtins.map (n: "color${builtins.toString n}") (lib.lists.range 0 15));
  validColorname = colorName: builtins.elem colorName validColornames;
  settingsFormat = pkgs.formats.javaProperties { };

  # A key of the extra keys bar, as Termux reads it (ExtraKeys.java): a
  # name or text, or { key or macro; display; popup }.
  keyOptions = {
    key = mkOption {
      type = types.nullOr types.str;
      default = null;
      description = "Key name (`ESC`, `CTRL`, `UP`, ...) or text to send.";
    };
    macro = mkOption {
      type = types.nullOr types.str;
      default = null;
      example = "CTRL c";
      description = "Keys sent one after another, separated by spaces.";
    };
    display = mkOption {
      type = types.nullOr types.str;
      default = null;
      description = "Label of the button.";
    };
  };
  simpleKey = types.either types.str (types.submodule { options = keyOptions; });
  extraKey = types.either types.str (types.submodule {
    options = keyOptions // {
      popup = mkOption {
        type = types.nullOr simpleKey;
        default = null;
        description = "Key sent by swiping up on the button.";
      };
    };
  });
  # The JSON Termux reads: unset fields left out.
  keyJSON = k: if builtins.isString k then k else lib.mapAttrs (_: keyJSON) (lib.filterAttrs (_: v: v != null) k);
  allKeys = lib.concatMap (k: [ k ] ++ lib.optional (!builtins.isString k && k.popup or null != null) k.popup)
    (lib.concatLists (if cfg.settings.extra-keys == null then [ ] else cfg.settings.extra-keys));
  colorsOption = mode: mkOption {
    default = { };
    type = types.lazyAttrsOf types.str;
    example = lib.literalExpression ''
      {
        background = "#000000";
        foreground = "#FFFFFF";
        cursor = "#FFFFFF";
      }
    '';
    description = ''
      Colorscheme used for the terminal ${mode}.
      Acceptable attribute names are:
      `background`, `foreground`, `cursor` and `color0`-`color15`.
    '';
  };
  colorsAssertion = name: {
    assertion = builtins.all validColorname (attrNames cfg.${name});
    message = ''
      `terminal.${name}` only accepts the following attributes:
      `background`, `foreground`, `cursor` and `color0`-`color15`.
    '';
  };
in
{
  imports = [ (lib.mkAliasOptionModule [ "terminal" "colors" ] [ "terminal" "darkColors" ]) ];

  ###### interface

  options = {
    terminal = {
      font = mkOption {
        default = null;
        type = types.nullOr types.path;
        example =
          lib.literalExpression
            ''"''${pkgs.terminus_font_ttf}/share/fonts/truetype/TerminusTTF.ttf"'';
        description = ''
          Font used for the terminal.
        '';
      };
      darkColors = colorsOption
        "in dark mode, and in light mode without `terminal.lightColors`; unset, Termux's default colors. `terminal.colors` is the same option";
      lightColors = colorsOption
        "while the system is in light mode; unset, `terminal.darkColors` is used there too";
      settings = mkOption {
        default = { };
        type = types.submodule {
          freeformType = settingsFormat.type;
          options.extra-keys = mkOption {
            default = null;
            type = types.nullOr (types.listOf (types.listOf extraKey));
            example = lib.literalExpression ''
              [
                [ "ESC" "/" { key = "-"; popup = "|"; } "HOME" "UP" "END" "PGUP" ]
                [ "TAB" "CTRL" "ALT" "LEFT" "DOWN" "RIGHT" "PGDN" ]
              ]
            '';
            description = ''
              Rows of the extra keys bar, as in Termux's `extra-keys`; written
              as JSON.
            '';
          };
        };
        example = lib.literalExpression ''
          {
            extra-keys = [ [ "ESC" "TAB" "CTRL" "ALT" "UP" "DOWN" ] ];
            bell-character = "vibrate";
          }
        '';
        description = ''
          Settings of the terminal in {file}`~/.droid-nix/droid-nix.properties`,
          with the keys and values of Termux's `termux.properties`. When set,
          the file is managed by the configuration; new sessions and
          `droid-nix-reload-settings` pick up changes.
        '';
      };
    };
  };

  ###### implementation

  config = {
    assertions = [{
      assertion = builtins.all (k: builtins.isString k || (k.key == null) != (k.macro == null)) allKeys;
      message = "Each key in `terminal.settings.extra-keys` needs exactly one of `key` or `macro`.";
    }
    (colorsAssertion "darkColors")
    (colorsAssertion "lightColors")];

    build.activation =
      let
        fontPath =
          if (lib.strings.hasPrefix "/nix" cfg.font)
          then "${config.build.installationDir}/${cfg.font}"
          else cfg.font;
        configDir = "${config.user.home}/.droid-nix";
        fontTarget = "${configDir}/font.ttf";
        fontBackup = "${configDir}/font.ttf.bak";

        inherit (lib.generators) toKeyValue;

        # ~/.droid-nix/<name> links to the store file `file`; a file that is not
        # a link is moved to <name>.bak first. With `file` null, the link is
        # removed and <name>.bak restored.
        linkConfigFile = key: name: file:
          let
            target = "${configDir}/${name}";
            backup = "${target}.bak";
          in
          if file != null
          then {
            "link${key}" = ''
              mkdir -p "${configDir}"
              if [ -e "${target}" ] && ! [ -L "${target}" ]; then
                mv "${target}" "${backup}"
                echo "${target} has been moved to ${backup}"
              fi
              ln -sf "${config.build.installationDir}/${file}" "${target}"
            '';
          }
          else {
            "unlink${key}" = ''
              if [ -e "${target}" ] && [ -L "${target}" ]; then
                rm "${target}"
                if [ -e "${backup}" ]; then
                  mv "${backup}" "${target}"
                  echo "${target} has been restored from backup"
                else
                  if rm -d "${configDir}" 2>/dev/null
                  then
                    echo "removed empty ${configDir}"
                  fi
                fi
              fi
            '';
          };
        colorsFile = name: colors:
          if colors == { } then null
          else pkgs.writeTextFile { inherit name; text = toKeyValue { } colors; };

        settings = settingsFormat.generate "droid-nix.properties" (
          lib.filterAttrs (_: v: v != null) (
            cfg.settings // lib.optionalAttrs (cfg.settings.extra-keys != null) {
              extra-keys = builtins.toJSON (map (map keyJSON) cfg.settings.extra-keys);
            }
          )
        );
        settingsTarget = "${configDir}/droid-nix.properties";
        settingsBackup = "${configDir}/droid-nix.properties.bak";
        settingsPath = "${config.build.installationDir}/${settings}";
      in
      (
        if (cfg.font != null)
        then {
          linkFont = ''
            mkdir -p "${configDir}"
            if [ -e "${fontTarget}" ] && ! [ -L "${fontTarget}" ]; then
              mv "${fontTarget}" "${fontBackup}"
              echo "${fontTarget} has been moved to ${fontBackup}"
            fi
            ln -sf "${fontPath}" "${fontTarget}"
          '';
        }
        else {
          unlinkFont = ''
            if [ -e "${fontTarget}" ] && [ -L "${fontTarget}" ]; then
              rm "${fontTarget}"
              if [ -e "${fontBackup}" ]; then
                mv "${fontBackup}" "${fontTarget}"
                echo "${fontTarget} has been restored from backup"
              else
                if rm -d "${configDir}" 2>/dev/null
                then
                  echo "removed empty ${configDir}"
                fi
              fi
            fi
          '';
        }
      )
      // linkConfigFile "Colors" "colors.properties" (colorsFile "colors.properties" cfg.darkColors)
      // linkConfigFile "LightColors" "colors-light.properties" (colorsFile "colors-light.properties" cfg.lightColors)
      // (
        if (lib.filterAttrs (_: v: v != null) cfg.settings != { })
        then {
          linkSettings = ''
            mkdir -p "${configDir}"
            if [ -e "${settingsTarget}" ] && ! [ -L "${settingsTarget}" ]; then
              mv "${settingsTarget}" "${settingsBackup}"
              echo "${settingsTarget} has been moved to ${settingsBackup}"
            fi
            ln -sf "${settingsPath}" "${settingsTarget}"
          '';
        }
        else {
          unlinkSettings = ''
            if [ -e "${settingsTarget}" ] && [ -L "${settingsTarget}" ]; then
              rm "${settingsTarget}"
              if [ -e "${settingsBackup}" ]; then
                mv "${settingsBackup}" "${settingsTarget}"
                echo "${settingsTarget} has been restored from backup"
              fi
            fi
          '';
        }
      );
  };
}
