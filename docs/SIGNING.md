# The release key

Still's release builds are signed with one permanent key. The key itself never enters this repo: CI reads it
from repository secrets, and a local release build reads it from a git-ignored `keystore.properties`.

Until the secrets are set, `assembleRelease` falls back to the debug key so that a fresh clone, a fork and every
pull request still build. That fallback is the reason earlier releases install over each other; the first
release-key build has to be installed over a debug-key build **once** after uninstalling it.

## 1. Make the key (once, on your machine)

Needs a JDK (`keytool` ships with it).

```bash
keytool -genkeypair -v \
  -keystore still-release.jks \
  -alias still \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Still, O=Harshit Nimje, C=IN"
```

On Windows, PowerShell does not understand the trailing `\` — it reads it as another argument and keytool
answers `Illegal option: \`. Either write it on one line:

```powershell
keytool -genkeypair -v -keystore still-release.jks -alias still -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Still, O=Harshit Nimje, C=IN"
```

or continue the line with a backtick (`` ` ``) instead of a backslash.

It asks for a store password and a key password. Use a long random one from a password manager, and use the
**same** value for both: Play and `apksigner` are happier that way, and there is one secret to keep instead of two.

`-validity 10000` is about 27 years. Google requires the key to outlive every update you will ever ship.

Check it:

```bash
keytool -list -v -keystore still-release.jks -alias still | grep -E 'Alias|SHA256|Valid'
```

On Windows: `keytool -list -v -keystore still-release.jks -alias still | Select-String 'Alias|SHA256|Valid'`

Keep the `SHA256` line. That fingerprint is how you prove a build is yours, and it is the only way to recover
the key if you ever have to ask Google about it.

## 2. Back it up, twice

Losing this file means you can never update the app under the same identity again. Play App Signing (below)
softens that, but a local-only key does not.

- one copy in a password manager's file store or an encrypted archive,
- one copy offline (an encrypted USB stick, a printed recovery sheet in a safe).

Never in this repo, never in Drive, never in a chat.

## 3. Give it to GitHub Actions

Four repository secrets, at **Settings → Secrets and variables → Actions → New repository secret**, or with `gh`:

```bash
base64 -w0 still-release.jks > still-release.jks.b64     # macOS: base64 -i still-release.jks -o still-release.jks.b64

gh secret set RELEASE_KEYSTORE_BASE64 < still-release.jks.b64
gh secret set RELEASE_KEYSTORE_PASSWORD    # paste the store password
gh secret set RELEASE_KEY_ALIAS --body still
gh secret set RELEASE_KEY_PASSWORD         # same value as the store password
```

`base64 -w0` writes the whole file on one line with no wrapping. A wrapped file decodes to a corrupt keystore
and the build fails at `validateSigningRelease` with `Keystore was tampered with, or password was incorrect`.

On Windows, PowerShell has no `<` redirection and no `-w0`; use these instead:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("still-release.jks")) | Set-Content -NoNewline still-release.jks.b64

gh secret set RELEASE_KEYSTORE_BASE64 --body (Get-Content -Raw still-release.jks.b64)
gh secret set RELEASE_KEYSTORE_PASSWORD    # paste the store password
gh secret set RELEASE_KEY_ALIAS --body still
gh secret set RELEASE_KEY_PASSWORD         # same value as the store password
```

Then delete the `.b64` file. It is git-ignored, but it is the key in another form.

From the next push to `main`, `.github/workflows/build.yml` decodes the secret into the runner's temp directory,
signs the release APK and the Play bundle, and prints the signing certificate in the log under
**Check the signature**. If the log says `CN=Android Debug`, the secret did not reach the build.

## 4. Build a signed release locally

Create `keystore.properties` in the repo root (git-ignored):

```properties
storeFile=/absolute/path/to/still-release.jks
storePassword=the-store-password
keyAlias=still
keyPassword=the-key-password
```

Then:

```bash
gradle :app:assembleRelease :app:bundleRelease
```

Environment variables work too, and win nothing over the file: `STILL_KEYSTORE`, `STILL_KEYSTORE_PASSWORD`,
`STILL_KEY_ALIAS`, `STILL_KEY_PASSWORD`.

Verify what came out:

```bash
$ANDROID_HOME/build-tools/*/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

## 5. On Play, use Play App Signing

When you first upload, let Google hold the **app signing key** and treat `still-release.jks` as the
**upload key**. Google then re-signs what it ships, and if the upload key is ever lost you can ask for it to be
reset instead of losing the app. Upload the `.aab` from the release, not the `.apk`.

## What each file is

| File | What it is |
| --- | --- |
| `still-release.jks` | The key. Never committed, backed up twice. |
| `keystore.properties` | Local pointer to it. Git-ignored. |
| `RELEASE_KEYSTORE_BASE64` | The same key, base64, for CI. Repository secret. |
| `app/build/outputs/apk/release/app-release.apk` | Signed APK for sideloading. |
| `app/build/outputs/bundle/release/app-release.aab` | Signed bundle for Play. |
