# TrueSeekr GeckoBrowser — Release Signing Guide

Never commit a release keystore (`.jks` / `.keystore`), signing passwords, or Base64-encoded keystore files to Git. Never reuse the signing keystore from `TrueSeekr-MangaBrowser`.

## 1. Generate a Permanent Release Keystore

Generate **one** permanent keystore for `com.eteroverseer.trueseekr.gecko` and keep it permanently so future updates install cleanly over previous releases.

### Linux / macOS

```bash
keytool -genkeypair -v \
  -keystore trueseekr-gecko-release.jks \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -alias upload
```

### Windows (PowerShell)

```powershell
keytool -genkeypair -v `
  -keystore trueseekr-gecko-release.jks `
  -keyalg RSA -keysize 4096 -validity 10000 `
  -alias upload
```

> **Note:** The Gradle `release` signing config in `app/build.gradle.kts` uses `keyAlias = "upload"`. Keep `-alias upload` unless you also update the signing config in your standalone repo.

## 2. Back Up the Keystore Offline

Store at least **two encrypted offline copies** of `trueseekr-gecko-release.jks` along with its store password, key password, and alias (e.g., password manager + offline encrypted USB drive). Losing the keystore prevents publishing updates under `com.eteroverseer.trueseekr.gecko`.

## 3. Base64-Encode the Keystore

### Linux / macOS

```bash
base64 -w 0 trueseekr-gecko-release.jks > keystore.b64
```

(On macOS: `base64 -i trueseekr-gecko-release.jks | tr -d '\n' > keystore.b64`)

### Windows (PowerShell)

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("trueseekr-gecko-release.jks")) | Out-File -NoNewline keystore.b64
```

Delete `keystore.b64` after pasting it into GitHub Secrets.

## 4. Configure GitHub Actions Secrets

In your **separate** GitHub repository (`EterOverseer/TrueSeekr-GeckoBrowser`), go to **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret Name | Description |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Single-line Base64 contents of `trueseekr-gecko-release.jks` |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_PASSWORD` | Key password |
| `RELEASE_KEY_ALIAS` | Key alias (default `upload` to match `app/build.gradle.kts`) |

## 5. Run the First Signed Release

1. Update `versionCode` and `versionName` in `app/build.gradle.kts` if cutting a new version.
2. Push a version tag matching `v*` (for example `v1.0.0`), **or** trigger **Actions → Release → Run workflow** manually.
3. The workflow validates that all four signing secrets are present (**it fails loudly instead of publishing a Debug APK as a Release**), runs unit tests, builds the signed APK, generates `SHA256SUMS.txt`, uploads the artifact, and publishes the GitHub Release.

## 6. Preserve Compatibility Across Updates

- Always sign updates with the **same** `trueseekr-gecko-release.jks`.
- Always increment `versionCode` monotonically.
- Never change `applicationId` (`com.eteroverseer.trueseekr.gecko`) after the first release.
