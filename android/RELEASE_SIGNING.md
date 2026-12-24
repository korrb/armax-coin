# Android release signing (SlopArmax)

## Important: identify the 0.2.0 signing certificate first

Do not create a replacement keystore until the certificate used for any APK
already distributed as version 0.2.0 has been identified. Android normally
requires an update to use the same signing certificate as the installed app.

Inspect an existing APK with Android SDK Build Tools:

```sh
apksigner verify --verbose --print-certs app-release.apk
```

Record the `Signer #1 certificate SHA-256 digest`. Never share the keystore,
private key, or passwords. If the old APK or key cannot be found, pause public
updates and establish the existing installation/distribution situation first.

## Required environment variables

The Gradle release build requires all four variables:

- `KEYSTORE_FILE`: path to the existing official keystore.
- `KEYSTORE_PASSWORD`: keystore password.
- `KEY_ALIAS`: signing key alias.
- `KEY_PASSWORD`: private-key password.

The Gradle configuration currently expects a PKCS12 keystore to preserve the
format used by the previous project configuration. Confirm the actual existing
keystore format before using it; do not convert or replace the key casually.

A release build intentionally fails when signing credentials are missing. Debug
builds remain available for development and are not official release APKs.

## GitHub Actions

Create a GitHub Environment named `release-signing`. Add these environment
secrets: `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.
Configure required reviewers for that environment where available. The APK
workflow only creates distributable release artifacts for tags matching
`android-v*` or a manually approved workflow dispatch.

To create the Base64 value locally, use a trusted machine and do not paste the
output into chat or commit it:

```sh
base64 -w 0 existing-release.p12
```

On platforms without `-w`, use the platform's equivalent no-wrap option. Keep
the original keystore in secure offline backups. Never put it in the repository.

## Verify each release

After building, verify the APK and publish both the certificate fingerprint
and file checksum with the release:

```sh
apksigner verify --verbose --print-certs app-release.apk
sha256sum app-release.apk
```

A checksum confirms file integrity only when compared with a trusted published
checksum. The signing certificate fingerprint identifies the signing key; it
does not by itself prove that the source code is safe or independently audited.

## Termux / local build

Install the Android SDK Build Tools and JDK/Android build dependencies in a
supported build environment. Set the four variables above to the already
verified release keystore and its credentials, then run:

```sh
cd android
bash gradlew assembleRelease --no-daemon
```

Do not run this release command until the 0.2.0 signing identity has been
resolved. For ordinary development, use `bash gradlew assembleDebug` instead.
