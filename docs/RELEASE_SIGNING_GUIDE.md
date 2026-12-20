# Permanent Production Release Signing Guide

**Application ID:** `com.aistudio.messmanager.bdtkrm`  
**Namespace:** `com.example`  
**Release Key Alias:** `upload`  
**Target Keystore Filename:** `my-upload-key.jks`

---

## 1. Current Gradle Release Signing Behavior (`app/build.gradle.kts`)

The `:app` module is configured to sign `release` builds exclusively with your permanent upload certificate:
- Reads `KEYSTORE_PATH` from environment variables (or defaults to `${rootDir}/my-upload-key.jks` when running locally).
- Reads `STORE_PASSWORD` and `KEY_PASSWORD` from environment variables.
- Uses `keyAlias = "upload"`.
- `verifyReleaseSigningCredentials` runs before `preReleaseBuild` and **fails immediately with a clear build error** if the keystore file or either password is missing—`release` builds **never** fall back to `debug.keystore`.
- `.gitignore` excludes `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `keystore.properties`, `signing.properties`, and `.env` so keystores and secrets are never committed to Git.

---

## 2. Generate Your Permanent Keystore (`my-upload-key.jks`)

> **Important:** Generate this keystore on a **secure personal machine**, outside any public repository directory (for example `~/secure-keys/my-upload-key.jks`). Never commit or upload `.jks` files to GitHub or Cloudflare R2.

Run:
```bash
mkdir -p ~/secure-keys
keytool -genkeypair -v \
  -keystore ~/secure-keys/my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

### Password & Backup Recommendations
- Use a **strong, unique passphrase** (20+ random characters from a password manager) for the keystore store password (`STORE_PASSWORD`) and key password (`KEY_PASSWORD`).
- **Offline backup rule (3-2-1):**
  1. Store `my-upload-key.jks` in an encrypted vault / password manager attachment **and** on at least two encrypted offline media drives (e.g., encrypted USB drives stored in separate secure physical locations).
  2. Store the alias (`upload`), `STORE_PASSWORD`, and `KEY_PASSWORD` in your password manager (and optionally a sealed offline recovery sheet)—never in plaintext source files, commit messages, or `.env.example`.
  3. **If this keystore or its passwords are lost, future in-app updates will fail Android signature verification** for every installed customer device.

---

## 3. Inspect Certificate SHA-1 & SHA-256 Fingerprints

Run `keytool` against your generated keystore:
```bash
keytool -list -v \
  -keystore ~/secure-keys/my-upload-key.jks \
  -alias upload
```

Copy both lines from **Certificate fingerprints**:
- `SHA1: XX:XX:...`
- `SHA256: XX:XX:...`

*(Never paste passwords in terminal logs or screenshots.)*

---

## 4. Register Fingerprints in Firebase Console & Update `google-services.json`

1. Open **Firebase Console** -> select project **`gen-lang-client-0771619958`**.
2. Go to **Project Settings** (gear icon) -> **Your apps** -> Android app **`com.aistudio.messmanager.bdtkrm`**.
3. Under **SHA certificate fingerprints**, click **Add fingerprint**:
   - Add the production **SHA-1** fingerprint.
   - Add the production **SHA-256** fingerprint.
   - *(Keep existing debug SHA-1 intact so debug emulator/development builds keep working.)*
4. **When you MUST re-download `google-services.json`:**
   - Re-download `google-services.json` into `app/google-services.json` **immediately after adding a new SHA-1 OAuth fingerprint** (especially for Google Sign-In / Credential Manager / Firebase Auth App Check) or when adding/changing Firebase apps or OAuth clients.
   - Current `app/google-services.json` only includes the debug SHA-1 (`f9ffe3a263eda8e3398b257cae8b00e2449afaa2`), so download the updated `google-services.json` after registering your production SHA-1 & SHA-256 before distributing your release APK!

---

## 5. Provide Signing Credentials Securely for Release Builds

Configure these environment variables in your secure local shell or **AI Studio Secrets panel** (never commit them):
- `KEYSTORE_PATH`: path to `my-upload-key.jks`
- `STORE_PASSWORD`: keystore password
- `KEY_PASSWORD`: `upload` key password

Local build example:
```bash
export KEYSTORE_PATH="$HOME/secure-keys/my-upload-key.jks"
read -s -p "Store Password: " STORE_PASSWORD && echo
read -s -p "Key Password: " KEY_PASSWORD && echo
export STORE_PASSWORD KEY_PASSWORD

./gradlew :app:assembleRelease
```

---

## 6. Post-Build Verification Commands

After building `app/build/outputs/apk/release/app-release.apk`:

1. **Verify signing certificate (must show your production `upload` SHA-1/SHA-256, NOT `CN=Android Debug`):**
   ```bash
   apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   ```
2. **Verify `applicationId`, `versionCode`, and `versionName`:**
   ```bash
   aapt2 dump badging app/build/outputs/apk/release/app-release.apk | head -n 5
   ```
   Expected values:
   - `package: name='com.aistudio.messmanager.bdtkrm'`
   - `versionCode='1'`
   - `versionName='1.0.0'`
3. **Compute SHA-256 and exact byte size for future Cloudflare R2 `latest.json` releases:**
   ```bash
   sha256sum app/build/outputs/apk/release/app-release.apk
   stat -c%s app/build/outputs/apk/release/app-release.apk
   ```
