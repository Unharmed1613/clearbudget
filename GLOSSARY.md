# clearbudget

A personal money log on one phone: the user records what they spend and earn, sets monthly budgets and sees where the money goes. No accounts with a server, no bank connection.

## Entries

**Entry**:
One recorded movement of money on a date: an **Expense** or an **Income**, with an amount and a **Category**.
_Avoid_: transaction, booking, record, item

**Expense**:
An **Entry** for money spent. Counts against the **Total budget** and the **Category budget** of its **Category**.
_Avoid_: cost, payment, outgoing

**Income**:
An **Entry** for money received. Never counts against a **Budget**.
_Avoid_: earning, revenue, incoming

**Category**:
A named group with a colour and a symbol that every **Entry** belongs to. Expense categories and income categories are separate lists.
_Avoid_: tag, label, group

**Amount**:
A whole number in the smallest unit of the **Currency** (cents for the euro, yen for the yen). Never a decimal number.
_Avoid_: value, sum, price

**Currency**:
The one currency of an installation. It names the symbol and the number of decimal places; amounts are never converted.

**Quick entry**:
The screen the app opens on: a number pad where typing an **Amount** and tapping a **Category** saves an **Expense** for today.
_Avoid_: fast input, add screen

**Receipt**:
A photo attached to an **Entry**, deleted with it.
_Avoid_: attachment, image, document

## Planning

**Budget month**:
The period that budgets and overviews are computed over. It starts on the **Month start** and runs until the day before the next one.
_Avoid_: period, cycle

**Month start**:
The day of the month on which a **Budget month** begins, for example payday. The 1st unless the user chooses another day.

**Total budget**:
The amount the user plans to spend in a **Budget month** across all **Expenses**.
_Avoid_: monthly limit, overall budget

**Category budget**:
The amount the user plans to spend in one **Category** in a **Budget month**. Independent of the **Total budget**.

**Remaining**:
A **Budget** minus the **Expenses** that count against it in the current **Budget month**. Negative when overspent. Nothing carries over to the next month.
_Avoid_: left over, balance, rest

**Budget**:
Either a **Total budget** or a **Category budget**.

## Recurring and due

**Recurring entry**:
A rule that says an **Entry** of a given amount and **Category** is due every week, month, quarter, half year or year. It creates **Due entries**, never **Entries** directly.
_Avoid_: standing order, repeat, subscription, scheduled entry

**Due entry**:
A proposed **Entry** waiting for the user to add, change or skip it. Comes from a **Recurring entry** or from a **Handoff**. Counts nowhere until it is added.
_Avoid_: pending entry, suggestion, reminder

**Handoff**:
A charge passed in from clearsubs, either read from a clearsubs export or sent directly by clearsubs. Always arrives as a **Due entry**.
_Avoid_: sync, transfer, import (import is for the app's own files)

## Data

**Backup**:
One file with all data, **Receipts** included, written on demand and restorable on another phone. Optionally encrypted with a password.
_Avoid_: export (an export is for reading elsewhere), sync

**Google backup**:
The backup Android makes of the app by itself, without **Receipts**. Off until switched on in the settings.

**Cloud backup**:
A **Backup** the app puts into the person's own account at a cloud service by itself.
_Avoid_: Sync

**Export**:
A ZIP file with all **Entries** as CSV and the **Receipts** in a folder, for reading in other programs. Can be read back by the app's own import.

## Later

**Account**:
A place where money is held, such as cash, a current account or a credit card. Every **Entry** belongs to one; until several accounts exist, there is exactly one.
_Avoid_: wallet, pocket

**Transfer**:
Money moved from one **Account** to another. Neither an **Expense** nor an **Income**.
_Avoid_: withdrawal, rebooking

**Favorite**:
A saved **Amount** and **Category** that adds an **Expense** with one tap.
_Avoid_: template, preset, shortcut

**Savings goal**:
A target amount the user saves towards, with progress shown.
