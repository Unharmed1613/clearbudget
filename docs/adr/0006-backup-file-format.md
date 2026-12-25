# Backup is a ZIP with JSON, optionally inside an encrypted stream

A **Backup** is a ZIP file. Its first entry is `data.json`: all tables with their ids, the settings and `formatVersion` (now 1); after it come the **Receipts** as `receipts/<uuid>.jpg`. `data.json` lists the photos the file contains, so a missing one is noticed. Amounts are whole numbers in the smallest unit (ADR 0001), dates are ISO dates. The classes for it are separate from the database tables, so a table can change without changing the file. A file with a higher `formatVersion` is refused, unknown fields are ignored.

With a password, the ZIP is written through this envelope:

| Bytes | Content |
| --- | --- |
| 8 | `CLRBUDG1` in ASCII |
| 4 | number of PBKDF2 rounds, big-endian, now 600,000; 100,000 to 10,000,000 are accepted |
| 16 | random salt |
| rest | Tink AES256-GCM-HKDF streaming: HMAC-SHA256, 32-byte derived key, segments of 1 MiB, first segment offset 0 |

The 32-byte key comes from PBKDF2 with HMAC-SHA256 over the password in Unicode NFC, encoded as UTF-8. The first 28 bytes are the associated data of the stream, so changing them is noticed. The last segment is marked, so a cut file is noticed too, but only when the stream is read to its end.

Restoring first unpacks and checks the whole file in a separate folder and then replaces everything. A marker file makes the replacement repeatable: if the app dies in between, the next start completes it before anything can be entered.

Not part of a backup: whether receipts are also shown in the gallery. That is a choice for one phone and may need a permission there.

## Considered Options

- Own encryption scheme: rejected, it is easy to get wrong.
- A Tink keyset instead of a raw key: rejected. It adds a second format to the file, and `AesGcmHkdfStreamingKey.create` is closed to other code (`@RestrictedApi`). The class from Tink's `subtle` package takes the key directly.
- Encrypting each file in the ZIP: rejected, names, number and sizes of the photos would stay visible.
- Leaving out the check after writing: rejected, a backup that fails only when it is needed is worse than none.
