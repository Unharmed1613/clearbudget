# clearsubs handoff arrives as due entries, by file and by intent

clearsubs (ADR 0004 there) made its documented, versioned JSON export the handoff to clearbudget, with a direct handoff to follow once clearbudget exists. clearbudget supports both: it reads a clearsubs export and proposes recurring entries from the subs (own share, interval, next charge), and it accepts single charges through a documented Android intent (amount in minor units, currency, date, name, category hint, a unique id so the same charge is never added twice). Both end up as due entries (ADR 0002). clearbudget documents the intent in this repo; clearsubs sends it only when clearbudget is installed. Neither app waits for the other, and there is no shared database or content provider.

A charge in another currency arrives with the foreign amount as a hint and an empty amount field, because clearbudget has one currency (ADR 0001).

## Considered Options

- A content provider in either app: a stable API with no second consumer, rejected.
- Booking handed-off charges directly: rejected for the same reason as ADR 0002.
