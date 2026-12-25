# Receipts private by default; Android backup only when switched on, and without receipts

Receipt photos are stored in the app's private storage by default, so gallery apps and photo cloud sync never see bank statements and till slips. A visible folder (Pictures/clearbudget) can be switched on in the settings. Receipts are part of the app's own backup file and its export.

Android's own backup to Google is off until the user switches it on in the settings (owner, 24 December 2026; before that it was always on). It holds entries, categories and settings. Receipts are excluded from it, because Android backs up at most 25 MB per app and skips the whole backup when the data is larger, which a few hundred photos would cause.

Android has no switch per app, so a backup agent hands over nothing while it is off. Moving to a new phone directly always works. What Google already has is not deleted at once.

With the visible folder switched on, every photo that an entry uses has a copy there and the original stays private, so switching it off or losing a copy never loses a receipt. A copy goes when its photo goes. One deleted by hand comes back only when the switch is turned off and on again or a backup is restored. The switch holds for one phone and is part of no backup. After the app was reinstalled, Android 10 and newer hide older copies from it; only the user can delete those.
