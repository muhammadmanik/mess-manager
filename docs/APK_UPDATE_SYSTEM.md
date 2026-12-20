# Self-Hosted APK Distribution & In-App Update System (Cloudflare R2)

This guide covers building, signing, hosting, and releasing **Mess Manager** APK updates directly to 200+ customers using **Cloudflare R2** public HTTPS hosting—without Google Play Store, Firebase Storage, Cloud Functions, or paid Firebase Blaze plans.

---

## 1. Architecture Overview

1. **Cloudflare R2 (Public HTTPS Bucket / Custom Domain)** serves:
   - `latest.json` (version metadata, release notes, SHA-256 checksum, exact file size, HTTPS APK download URL)
   - Versioned signed `.apk` binaries (for example `releases/v1.1.0/mess-manager-v1.1.0-release.apk`)
2. **Android App (`com.aistudio.messmanager.bdtkrm`)**:
   - Reads the configured HTTPS metadata URL from `BuildConfig.UPDATE_METADATA_URL`.
   - Performs non-blocking background update checks on launch (at most once every 24 hours unless the previous check failed) and on-demand manual checks in **Customer Profile** and **Admin Settings**.
   - Evaluates optional vs. mandatory updates (`forceUpdate` or `installedVersionCode < minimumSupportedVersion`), with offline cached mandatory policy fallback.
   - Downloads APK over HTTPS with HTTP `Range` resume support, storage space verification (`StatFs`), live progress, cancellation, exact byte-size + SHA-256 verification, and Android package ID / `versionCode` / signing-certificate compatibility verification before invoking the system package installer via `FileProvider`.

**Security Guarantee:** No Cloudflare R2 API keys, S3 credentials, or secret tokens are ever embedded in the Android app. R2 buckets expose read-only public HTTPS GET access only.

---

## 2. Project & Signing Compatibility Findings (Phase 0)

Inspected from the current project configuration:
- **Module:** `:app`
- **Package / Namespace:** `com.example`
- **Application ID:** `com.aistudio.messmanager.bdtkrm`
- **Current Version:** `versionCode = 1`, `versionName = "1.0"`
- **Existing Build Signing State:**
  - `app/build.gradle.kts` defines `signingConfigs.release` reading:
    - `KEYSTORE_PATH` (defaults to `my-upload-key.jks` at project root)
    - `STORE_PASSWORD`
    - `keyAlias = "upload"`
    - `KEY_PASSWORD`
  - Existing pre-built APKs (`app-debug.apk`, `.build-outputs/app-debug.apk`) are signed with `debug.keystore`:
    - SHA-1: `F9:FF:E3:A2:63:ED:A8:E3:39:8B:25:7C:AE:8B:00:E2:44:9A:FA:A2`
    - SHA-256: `8F:70:0C:AE:6A:59:88:75:8C:68:53:15:2F:70:6D:01:AD:C2:9B:64:31:34:5E:A0:10:7F:5A:B7:6F:1F:8B:7B`
  - `app/google-services.json` currently registers only the debug SHA-1 above.

### CRITICAL SIGNING MIGRATION WARNING
Android **never** allows an app signed with Keystore A (`debug.keystore`) to update over-the-top to an APK signed with Keystore B (a new production release keystore) without uninstalling first:
- **If customers have NOT yet installed any APK:** Generate your permanent production release keystore (`my-upload-key.jks`) first, register its SHA-1 & SHA-256 in Firebase Console, build signed release APKs (`assembleRelease`), and distribute ONLY that release APK from day one.
- **If customers ALREADY installed the `debug.keystore` APK:** Future in-app updates signed with a new production release keystore will fail Android's signature check (`PackageInstaller` rejects different signing certificates). Customers will need a **one-time manual uninstall + clean install** of the production release APK; every subsequent release signed with the same release keystore will then update seamlessly forever.

---

## 3. Setting Up Cloudflare R2 (Free Tier / Zero Egress)

1. Log in to the **Cloudflare Dashboard** -> **R2 Object Storage**.
2. Click **Create bucket** (e.g., `mess-manager-releases`).
3. Enable public read access using **either**:
   - **Recommended:** Connect a Custom Domain (e.g., `updates.yourdomain.com`) under **Bucket Settings -> Public Access -> Custom Domains** (gives stable HTTPS + clean CDN cache control), **or**
   - Enable the managed **`r2.dev` subdomain** (`https://pub-<id>.r2.dev`).
4. Never upload signing keystores (`.jks`), `.env`, or secret files into the R2 bucket.

### Recommended R2 Object Layout
```text
mess-manager-releases/
├── releases/
│   ├── latest.json
│   ├── v1.0.0/
│   │   └── mess-manager-v1.0.0-release.apk
│   └── v1.1.0/
│       └── mess-manager-v1.1.0-release.apk
```

---

## 4. Required HTTP Headers in R2

Set object metadata / Cloudflare Transform Rules appropriately:

| File | `Content-Type` | `Cache-Control` |
| --- | --- | --- |
| `releases/latest.json` | `application/json` | `no-cache, no-store, must-revalidate` |
| `releases/vX.Y.Z/*.apk` | `application/vnd.android.package-archive` | `public, max-age=31536000, immutable` |

> Keeping `latest.json` uncached (`no-cache`) ensures customers receive new releases and mandatory update switches immediately without stale CDN responses. Because each APK sits in a unique versioned folder (`v1.1.0/...`), APKs can be safely cached long-term.

---

## 5. Configuring the Metadata URL in Android Builds

`app/build.gradle.kts` exposes `BuildConfig.UPDATE_METADATA_URL` using the Gradle property `APP_UPDATE_METADATA_URL`:

Build with your real Cloudflare R2 URL (without modifying source code each time):
```bash
./gradlew assembleRelease \
  -PAPP_UPDATE_METADATA_URL="https://updates.yourdomain.com/releases/latest.json"
```

Or add `APP_UPDATE_METADATA_URL=https://updates.yourdomain.com/releases/latest.json` to your CI/build environment properties (never commit secrets; this public URL contains no credentials).

---

## 6. Generating & Securing Your Production Release Keystore

**Do NOT lose your release keystore.** If lost, none of your 200+ customers can receive in-app updates without uninstalling.

Generate a dedicated keystore outside Git version control:
```bash
keytool -genkeypair -v \
  -keystore ~/secure-keys/mess-manager-release.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

Print the release certificate fingerprints:
```bash
keytool -list -v \
  -keystore ~/secure-keys/mess-manager-release.jks \
  -alias upload
```

1. Copy the **SHA-1** and **SHA-256** fingerprints into **Firebase Console -> Project Settings -> Your Android App -> Add fingerprint**, then download the updated `google-services.json` so Google Sign-In / Firebase Auth works in release builds.
2. Store **encrypted backups** of `mess-manager-release.jks`, the store password, key alias (`upload`), and key password in at least two offline locations (e.g., encrypted password manager + offline USB drive). Never commit `.jks` or `.keystore` files to Git.

Build a signed release APK:
```bash
KEYSTORE_PATH=~/secure-keys/mess-manager-release.jks \
STORE_PASSWORD="<store_password>" \
KEY_PASSWORD="<key_password>" \
./gradlew assembleRelease \
  -PAPP_UPDATE_METADATA_URL="https://updates.yourdomain.com/releases/latest.json"
```

Verify APK signature before release:
```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

---

## 7. Versioning Checklist (Every Release)

Before building a new release in `app/build.gradle.kts`:
1. **Strictly increment `versionCode`** (`1` -> `2` -> `3`, never reuse or decrease).
2. **Update `versionName`** using semantic versioning (e.g., `"1.0"` -> `"1.1.0"`).
3. Keep `applicationId` **exact**: `com.aistudio.messmanager.bdtkrm`.
4. Never wipe or alter Firestore schema / user data structures in breaking ways.

---

## 8. Generating SHA-256 & File Size for `latest.json`

Linux:
```bash
sha256sum mess-manager-v1.1.0-release.apk
stat -c%s mess-manager-v1.1.0-release.apk
```

macOS:
```bash
shasum -a 256 mess-manager-v1.1.0-release.apk
stat -f%z mess-manager-v1.1.0-release.apk
```

Both values in `latest.json` MUST match the exact uploaded APK byte-for-byte (`sha256` lowercase 64 hex chars, `fileSize` exact integer bytes). Any mismatch causes the app to reject and delete the downloaded APK safely.

---

## 9. Creating `latest.json` & Safe Upload Order

See `docs/latest.json.example` for a complete template.

**Mandatory Upload Order (Never Reverse):**
1. **Upload the signed APK first** to `releases/v1.1.0/mess-manager-v1.1.0-release.apk`.
2. **Verify the live APK URL** with `curl -I` / `curl` download: confirm HTTPS `200 OK`, exact `Content-Length`, and matching SHA-256.
3. **Upload `releases/latest.json` last** with `Cache-Control: no-cache, no-store, must-revalidate`.
4. Test on a physical Android device by tapping **Check for Updates** in Settings / Profile.

---

## 10. Customer Installation & Update Flow

1. **First-time install:** Customer downloads the signed release APK over HTTPS from your link, confirms Android's browser/files prompt to allow installing apps from that source, and installs.
2. **Subsequent in-app updates:**
   - App checks `latest.json` quietly on startup (once per 24 hours, or immediately when the customer opens **Profile / Settings -> App Version & Updates -> Check for Updates**).
   - Customer taps **Update**.
   - App verifies free storage space, streams APK over HTTPS with live progress, verifies exact size + SHA-256 + `applicationId` + `versionCode` + signing certificate match.
   - If Android requires per-app unknown-sources permission (`REQUEST_INSTALL_PACKAGES`), the dialog explains it clearly and opens **Settings -> Install unknown apps** directly for Mess Manager; returning resumes installation automatically.
   - Android's system Package Installer prompts the user to confirm the update.
   - **Data safety:** Existing Firebase Authentication session, Firestore records, customer UIDs, packages, billing history, payments, and security deposits remain intact.

---

## 11. Optional vs. Mandatory Updates

- **Optional Update:** Set `"forceUpdate": false` and keep `"minimumSupportedVersion"` less than or equal to older supported `versionCode`s. Customers see **Update** and **Later** (`Later` suppresses the popup for that `versionCode`, while **Check for Updates** remains available in Profile/Settings).
- **Mandatory Update (Immediate All Old Versions):** Set `"forceUpdate": true`.
- **Mandatory Update (Only Below Version N):** Set `"forceUpdate": false` and `"minimumSupportedVersion": N` (any user with `installedVersionCode < N` gets the non-dismissible **Important Update Required** dialog without a **Later** button).
- If the user goes offline after discovering a mandatory requirement, the app remembers the mandatory policy locally and continues prompting until updated.

---

## 12. Troubleshooting

- **"APK signing certificate does not match":** The installed APK was signed with a different keystore (e.g., `debug.keystore` vs production `.jks`). Uninstall the old build once and install the release APK, or re-sign with the original keystore.
- **"Install permission denied":** User declined **Install unknown apps** in Android Settings. Tapping **Open Settings** -> toggling **Allow from this source** -> navigating back automatically re-checks and opens the installer.
- **"SHA-256 mismatch" or "size mismatch":** `latest.json` was updated before the APK finished uploading, or Cloudflare cached an old file under the same URL. Always upload APKs under a new versioned path (`v1.1.0/...`).
- **"Not enough storage space":** Device has less than `apkFileSize + 10 MB` free internal cache space. Free up space and tap **Retry**.
- **Customer doesn't see a new release immediately:** Verify `latest.json` has `Cache-Control: no-cache, no-store, must-revalidate` and ask the customer to tap **Check for Updates** in Profile/Settings.

---

## 13. Safe Rollback Procedure

Android **never permits downgrading** an installed APK to a lower `versionCode`.

To roll back a buggy release (`v1.2.0`, `versionCode = 3`):
1. Check out the previous stable Git commit (`v1.1.0`).
2. Bump `versionCode` **upward** to `4` and `versionName` to `"1.2.1"` (or `"1.1.1"`).
3. Build and sign with the same production release keystore.
4. Upload to `releases/v1.2.1/...` and update `latest.json` with `versionCode: 4` and the new APK's `sha256` & `fileSize`.
5. All users on `versionCode = 3` (and earlier) will cleanly update forward to the restored code!
