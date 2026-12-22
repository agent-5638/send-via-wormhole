# Send via Wormhole

Share one file from an Android 10+ gallery or file manager to a foreground
`wormhole-rs` session. This share target has no launcher icon.

## Setup

1. Install [Termux](https://f-droid.org/packages/com.termux/) first. Run the following in Termux and grant storage access.

   ```sh
   pkg install magic-wormhole-rs
   termux-setup-storage
   mkdir -p ~/.termux
   printf '\nallow-external-apps=true\n' >> ~/.termux/termux.properties
   termux-reload-settings
   ```

2. Download the **SendViaWormhole** artifact from a successful [Build APK run](../../actions/workflows/apk.yml), unzip and install the APK.
3. Choose **Share → Send via Wormhole → Send**. Grant the Termux command permission. If prompted manually, find it under Android Settings → Apps → Send via Wormhole → Permissions → Additional permissions.
4. Open Termux if Android keeps it in the background. Give the displayed one-time code privately to the recipient. Keep both devices online.

Only grant [command access](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent) to trusted apps. It allows running arbitrary commands as Termux. This app passes the filename as a separate argument to a fixed script.

A temporary copy in shared `Download/Wormhole/<random-id>/` needs as much free space as the file. Other apps with storage access may read the copy. The script removes it on normal exit. Check this folder for leftovers after interruption, setup errors or a failed launch. Some filenames are sanitized. Your original stays in place.

## Building

Use **Actions → Build APK → Run workflow** on main. Each clean build creates a fresh test signing key, so uninstall an older test APK before installing a different build. Locally run `bash build.sh` with JDK 17, zip and ANDROID_HOME pointing to an SDK with platform 35 and build-tools 35.0.0. Keep build/test.jks private.

Licensed under [GPL-3.0-only](LICENSE).
