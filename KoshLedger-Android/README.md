# Account Ledger (Android)

Personal money ledger: accounts, transactions, combined balance, profit & loss,
budgets, on-device smart entry and insights, PIN lock, backups. All data stays on your phone.

## Get the APK (no computer setup needed)
1. Create a free GitHub account and a new **private** repository.
2. Upload everything in this folder (keep the `.github` folder; on github.com use "Add file > Upload files" and drag the whole folder contents in).
3. Open the **Actions** tab. The "Build APK" job runs on its own (about 3–5 minutes).
4. Open the finished run, download **app-debug.apk**, unzip it and copy `app-debug.apk` to your phone.
5. Tap it and allow "Install unknown apps" when Android asks.

## Or build with Android Studio
Open this folder in Android Studio, then Build > Build App Bundle(s) / APK(s) > Build APK(s).

## Updating the app
Replace `app/src/main/assets/index.html` and rebuild. Your data stays as long as you
install over the old app (don't uninstall first). Take a backup from Settings before updates.
