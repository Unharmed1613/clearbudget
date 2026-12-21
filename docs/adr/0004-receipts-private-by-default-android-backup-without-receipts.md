# Receipts private by default; Android backup on, but without receipts

Receipt photos are stored in the app's private storage by default, so gallery apps and photo cloud sync never see bank statements and till slips. A visible folder (Pictures/clearbudget) can be switched on in the settings. Receipts are part of the app's own backup file and its export.

Android's own backup to Google is allowed for entries, categories and settings, unlike clearsubs and clearsum, where it is off: the owner prefers an easy phone change for this app. Receipts are excluded from it, because Android backs up at most 25 MB per app and skips the whole backup when the data is larger, which a few hundred photos would cause.
