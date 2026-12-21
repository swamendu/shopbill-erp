# Building the APK without a computer

You only need a phone. Two ways, easiest first.

## Way 1 — GitHub builds it for you (recommended)

GitHub's servers do the compiling, free, and hand you a finished APK. You never install
anything on the phone.

1. In the phone browser, go to github.com and sign in.
2. Tap **+ → New repository**. Name it `shopbill-erp`, choose **Private**, tap **Create**.
3. Get the project into that repository — either:
   - **Ask me to push it for you.** I have the project and the workflow file ready; I only
     need the repository name. This is the least work.
   - **Or upload it yourself** with a Git app such as *MGit* or *Termux* (`pkg install git`),
     or upload the files through GitHub's web upload screen.
4. Once the code is in the repository, the build starts by itself on the first push.
   To run it again later: **Actions** tab → **Build APK** → **Run workflow**.
5. Wait about 4–6 minutes. Open the finished run, scroll to **Artifacts**, tap
   **ShopBill-<stage>-apk** (for example `ShopBill-P6S2-apk`). The phone downloads a zip containing
   `ShopBill-ERP-v<version>-code<code>-real-release.apk`. The same file is also committed to `builds/`
   in the repository, where `builds/ShopBill-ERP-latest.apk` is always the newest one.
6. Unzip it (Files app) and tap the APK to install. Allow "install unknown apps" for your
   browser or Files app when Android asks.

### Keeping the same signature (so updates install over your existing app)

Android refuses to update an app whose signing key changed. The release keystore from the
earlier build is `shopbill-release-keystore.jks` with the password given in chat.

Either add it to the repository root as `keystore.jks` plus a `keystore.properties` file:

```
storeFile=../keystore.jks
storePassword=your-password
keyAlias=shopbill
```

or, cleaner, keep the key out of the repo and add three repository secrets under
**Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | the .jks file, base64 encoded |
| `KEYSTORE_PASSWORD` | your keystore password |
| `KEYSTORE_ALIAS` | `shopbill` |

If no key is supplied the build still succeeds, but the APK is debug-signed and will not
install over your current app — you would have to uninstall first, which erases the shop data
unless you took a backup from Settings.

## Way 2 — build on the phone itself (Termux, no internet build service)

Works, but it is slow and fiddly on a phone, and Android SDK build-tools are not published
for phone CPUs, so expect several failed attempts.

```
pkg update && pkg install openjdk-17 git wget unzip
# Android command line tools + platform 34 + build-tools 34, then:
export ANDROID_HOME=$HOME/android-sdk
gradle assembleDebug
```

Not recommended unless you enjoy the debugging. GitHub Actions is faster and free.

## What you cannot do

There is no way to "open" a Gradle project in an Android app and press build. The app you
install must be compiled ahead of time, which is why either a build service or a computer
is involved.
