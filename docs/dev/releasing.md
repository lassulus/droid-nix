# Releasing

The app version (`versionName` and `versionCode`) is set in
`app/build.gradle`. A release is a commit that bumps both plus a `vX.Y.Z`
tag on it; the release workflow refuses a tag that does not match the
version.

## Signing

Builds are unsigned. Signing happens outside of Nix, so the key never enters
the store:

```sh
SIGN_KEYSTORE=/path/to/release.p12 SIGN_KEY_ALIAS=... \
SIGN_KEYSTORE_PASSWORD=... [SIGN_KEY_PASSWORD=...] \
  nix run .#sign -- result/droid-nix-unsigned-aligned.apk droid-nix.apk
```

CI (`.github/workflows/release.yml`) runs on `v*` tags and on manual
dispatch. It decodes the `SIGN_KEYSTORE_B64` secret (base64 PKCS12) into a
temporary file and signs with `SIGN_KEYSTORE_PASSWORD` and
`SIGN_KEY_ALIAS`. On tags it publishes the release; a manual dispatch only
uploads the signed APK as an artifact, e.g. to test a branch.

Losing or rotating the key means users have to uninstall and reinstall.
