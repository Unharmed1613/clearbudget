# Cloud backup with sign-in, and with it the internet permission

People can connect Koofr, Google Drive or Dropbox, and clearbudget then keeps a **Backup** there by itself. This gives up the promise of having no internet permission. The owner decided so on 24 December 2026. The connection follows that of clearhabits (its ADR 0005).

On 31 December 2026 the owner decided that version 1.0 starts without the cloud backup. Until a service is offered, the app has no internet permission; the code stays.

## Considered Options

- **Through the apps of the cloud services**, with Android's file dialog. Needs no permission and no registration, but someone has to think of it each time.
- **Sync between phones.** Rejected: this is a backup only, and restoring one replaces everything after a question.

## Consequences

- The app speaks to the three services only (`HttpsTransport`), and only while one is connected or being connected. There is no server of clearbudget in between. `check…Permissions` fails when a library brings another permission along.
- The file is the one of ADR 0006, encrypted unless the user decides otherwise when connecting. The password is kept with the connection, encrypted with a key of the Android keystore and outside of Android's backup. A new phone asks for it.
- A small Backup goes out about a minute after the app was left, if something has changed. One of more than 5 MB goes out once a day and only on Wi-Fi. A backup under way is not stopped by opening and leaving the app; if Android stops the job, the upload goes on as long as the process lives, and otherwise starts from the beginning. There is one file per day and installation, and the last 3 are kept. The app deletes only files of its own installation.
- An app without amounts never makes a Backup: a new phone must not replace the one it is about to restore.
- For Google, Play services keep the tokens. Dropbox and Google Drive let the app see only its own folder. Koofr has no such folder, so its permission covers all files; the app touches only `/clearbudget`.
- A service is offered once clearbudget is registered with it (`docs/cloud-registration.md`).
