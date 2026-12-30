# Outlay

A personal Android calendar of the user's subscriptions and recurring bills. It answers three questions: what they are subscribed to, what each month costs, and when each one charges next. One-off payments do not belong here, and the app refuses them.

The phone is the only store. There is no server, account or sync. The app goes online only to fetch an icon from a URL the user types.

## What to expect

- The user updates it mostly through agents: they read emails, receipts or statements, push the subscriptions here, and query them for financial coaching. The app is for looking and quick fixes.
- Simple and fast: one screen, one edit sheet and a small settings sheet (language, where the data is). The calendar is always on top and never moves; the lists go below it.
- The current month lists the active subscriptions by next charge; any other month lists its charges, ended subscriptions included. The current month can also be grouped by payment method. A subscription changing payment method shows both, old → new, from the day the move is recorded until its first charge on the new one; grouped by method, those come first, under both. A row opens to show its details: what it has charged so far (earlier prices included) and, for the next charge of a fixed one, what cancelling today would mean. A price change shows the new price on the old entry and the old one on the first charge of the new. The total is what the shown month charges, paid or not, never "left to pay"; tapping it opens the sum, item by item and by payment method. Below it is what the active ones cost per year.
- Cancelling sets `until` to the day before the next charge and keeps the history. Until that day it stays under Cancelled, outside every total, in the current month and in each later one it still reaches; afterwards only its past months show it. It does not cancel anything with the service.
- A bill that varies (electricity, water, gas) goes from estimated to billed to paid. An estimate is one amount marked "≈", as is any total that includes one. Bills not paid yet come first in the current month, under To settle, where the user enters the amount and marks them as paid. A paid one keeps showing what was paid until the month ends; the next estimate comes with the next month.
- UI text exists in English (`values`) and Spanish (`values-es`).

## Exchange data with the phone

The `outlay` CLI talks to the app over adb, through the `phone` command where that is installed. From this directory (elsewhere, put its path in place of the dot):

```sh
export OUTLAY_DEVICE=<phone>  # a serial from `adb devices`, or a name from `phone device list`
outlay() { nix run . -- "$@"; }

outlay --help                # every command and the full expense format
outlay pull                  # all subscriptions, as JSON
outlay push expenses.json    # add or update a JSON array; reads stdin without a file
outlay rm gmail:18f3c2       # delete by id
outlay icons netflix         # find an icon id
```

There is no default phone: if `$OUTLAY_DEVICE` is unset and you do not know which one holds the user's data, ask. Try changes to the app on another one. With `phone`, each command holds the device for you, so finish with `phone release -t "$OUTLAY_DEVICE"`.

### Import

1. `outlay pull` and look for the subscription by name and brand as well as id: entries made on the phone have random ids.
2. Search the mail in two passes:
   - For each active subscription, find every email its company sent since the last charge, by sender or name only. Open each one and work out from its content what it means for the subscription: a cancellation, a price change, a failed payment, or nothing. Do not filter or dismiss them by subject. If a store bills it (Google Play, Apple), do the same with the store's emails about it.
   - Then receipts, invoices and bank alerts, for subscriptions that are not here yet.
3. Check that each new one is the user's. Reaching their mailbox does not prove it, nor does being paid from their card or wallet: it may be someone else's. If it names another person, or nothing says what the charge is for, do not push it: ask the user.
4. Build the array. `id`, `name`, `amount`, `currency`, `date` and `repeat` are required.

   ```json
   [
     {
       "id": "gmail:18f3c2",
       "name": "Claude Pro",
       "amount": "20.00",
       "currency": "USD",
       "date": "2026-11-04",
       "repeat": "monthly",
       "brand": "Anthropic",
       "source": "Gmail: billing@anthropic.com, 'Your receipt', 2026-11-04"
     }
   ]
   ```

5. `outlay push`, then `outlay pull` to confirm. Tell the user what was added, changed and left out, and which active subscriptions had no mail to check.

How the data behaves:

- `source` says where the data was found: mailbox, sender, subject and date. The user sees it when they open the subscription.
- `method` is the card or wallet that pays it, from the first charge, as bank and last four digits ("BCP 1234") or a name ("Yape"). The app groups by its exact text, so reuse the spelling already in the data. Take it from the receipt or the bank's alert, and leave it out when neither says.
- `moves` says what takes over the payments and from which date: `{"2027-01-10": "BCP 1234"}`. Charges before that date keep the old one, so leave `method` as it was. When the first charge after a move arrives, compare its receipt or alert: if something else paid it, correct the move and tell the user it did not happen.
- `amount_max` makes the entry a bill that varies: `amount` is the least it charges and `amount_max` the most. Take both from past receipts. For a single receipt, use its amount for both.
- `billed` holds what a bill asks for before it is paid, by due date: `{"2027-01-05": "26.30"}`. Add it when the bill arrives, and remove it when the payment goes into `paid`.
- `paid` holds what a bill really charged, by payment date: `{"2026-12-05": "24.10"}`. When a receipt arrives, add it there. A payment settles the due date nearest to it.
- A cancelled subscription ends (`until`) the day before the charge that will not come. If a charge arrives after `until`, tell the user.
- Same `id`, same subscription: a push replaces it whole. A field left out is erased, and losing `until` revives a cancelled subscription. Start from the pulled object.
- Push one entry per subscription, dated at its first charge, not one per receipt.
- For a price change, end the old entry with `until` and add a new one under another id.
- A push is all or nothing: one invalid entry refuses the whole array and names it.

### Answer questions

`pull` returns the stored entries, not each charge. Work the rest out as the app does:

- **Charges in a period** (a month's movements, what comes next): step from `date` by `repeat`, up to and including `until`. Count every step from `date`, so one that starts on the 31st falls on the last day of a short month and returns to the 31st. For a bill that varies, use the dates and amounts in `paid`, then the steps after the due date nearest the last of them, each at its amount in `billed` or else at the estimate: the median of the last six amounts in `paid`, rounded to a whole unit. With nothing paid, the estimate is halfway between `amount` and `amount_max`.
- **Active**: it has a charge after today. Count these to say how many subscriptions there are, not the entries, because a price change makes a new one.
- **Cancelled but still running**: `until` is today or later and no charge is left before it. If another active entry has the same name, it was a price change instead.
- **Cost of a month**: add up its charges.
- **Cost per year**: add up `amount` over the active ones, times 52, 12 or 1 for weekly, monthly or yearly, with the estimate for a bill that varies. During a price change count only the new entry. Say which figures include estimates.
- **By payment method**: for each charge, the last of `moves` dated on or before it, else `method`.
- Keep currencies apart: the app never converts them.

These are the charges due, not proof of payment. To say whether one went through, look for its receipt or bank alert.

## Work on the app

```sh
just test
just build
just deploy <phone>          # test, build, upgrade in place
```

- Kotlin and Jetpack Compose, in `src/main/kotlin/com/luisnquin/outlay`. `Expense.kt` has the model, date rules and JSON; `Home.kt` and `Editor.kt` the screens; `Bridge.kt` the CLI's side of the app.
- Upgrades keep the data. Uninstalling the app or clearing its storage deletes it, and there is no other copy.
- A new field touches `Expense.kt` (class, read and write), the round-trip test in `ExpenseTest.kt`, and the format in `bin/outlay`.
- Icons come from Iconify at build time (`nix/icons.nix`), so build inside `nix develop`, as `just` does. Peruvian banks and wallets are image files in `nix/banks`, named by slug.
