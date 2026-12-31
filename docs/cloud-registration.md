# Registering clearbudget with the cloud services

A service appears in the settings once its values are in `CloudConfig.REGISTERED` (`app/src/main/java/eu/clearbudget/app/cloud/CloudConfig.kt`). None of the values is a secret. The debug build has a package of its own, `eu.clearbudget.app.debug`, so it needs its own entries.

Version 1.0 offers no service and therefore has no internet permission. With the first service, `INTERNET` and `ACCESS_NETWORK_STATE` go back into `AndroidManifest.xml` and into the list of `CheckPermissions` in `app/build.gradle.kts`; `InternetTest` fails until both fit together. The texts that promise "no internet access" (store, website, README) change with it.

## Koofr

app.koofr.net › Preferences › Developer › OAuth applications

- Redirect URIs: `eu.clearbudget.app://oauth/koofr`, `eu.clearbudget.app.debug://oauth/koofr`
- Scopes: `mounts.read`, `files.read`, `files.edit`
- Koofr has to approve the app for public use.
- Values: `koofrClientId`, `koofrClientSecret`

## Dropbox

dropbox.com/developers › App Console › Create app

- Scoped access, access type "App folder", name clearbudget
- Permissions: `files.metadata.read`, `files.content.read`, `files.content.write`
- Redirect URIs: `eu.clearbudget.app://oauth/dropbox`, `eu.clearbudget.app.debug://oauth/dropbox`
- Value: `dropboxAppKey` (the app key; the app secret is not needed)

## Google Drive

console.cloud.google.com, in a project of its own, because all apps of one project share the hidden Drive folder

- Enable the Google Drive API
- Consent screen: external, in production, scope `https://www.googleapis.com/auth/drive.appdata`
- One OAuth client of type Android for each package and signing key, with its SHA-1: `eu.clearbudget.app` with the key of Google Play's app signing, and `eu.clearbudget.app.debug` with `keystore/debug.keystore`
- Value: `googleRegistered = true`
