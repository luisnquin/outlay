# Outlay

A personal Android calendar of the user's subscriptions. It answers three questions: what they are subscribed to, what it costs per month and per year, and when each one charges next. One-off payments do not belong here, and the app refuses them.

The phone is the only store. There is no server, account or sync. The app goes online only to fetch an icon from a URL the user types.

## What to expect

- The user updates it mostly through agents: they read emails, receipts or statements, push the subscriptions here, and query them for financial coaching. The app is for looking and quick fixes.
- Simple and fast: one screen and one edit sheet. The calendar is always on top and never moves; the lists go below it.
- The current month lists the active subscriptions by next charge; any other month lists its charges, ended subscriptions included. The current month can also be grouped by payment method, with what each one pays per month. A row opens to show its details. The totals are what the active ones cost per month and per year. Never "left to pay".
- Cancelling sets `until` to the day before the next charge and keeps the history. Until that day the current month lists it under Cancelled, outside every total; afterwards only its past months show it. It does not cancel anything with the service.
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
2. Build the array. `id`, `name`, `amount`, `currency`, `date` and `repeat` are required.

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

3. `outlay push`, then `outlay pull` to confirm.

How the data behaves:

- `source` says where the data was found: mailbox, sender, subject and date. The user sees it when they open the subscription.
- `method` is the card or wallet that pays it now, as bank and last four digits ("BCP 1234") or a name ("Yape"). The app groups by its exact text, so reuse the spelling already in the data. Take it from the receipt or the bank's alert, and leave it out when neither says.
- `next_method` is what the user expects to pay the next charge, when they are moving it to another card or it has not charged yet. The app groups by it. When that charge arrives, compare its receipt or alert: if it was paid as expected, move the value to `method` and drop `next_method`; if something else paid it, set `method` to what did, keep `next_method`, and tell the user the move did not happen.
- A cancelled subscription ends (`until`) the day before the charge that will not come. If a charge arrives after `until`, tell the user.
- Same `id`, same subscription: a push replaces it whole. A field left out is erased, and losing `until` revives a cancelled subscription. Start from the pulled object.
- Push one entry per subscription, dated at its first charge, not one per receipt.
- For a price change, end the old entry with `until` and add a new one under another id.
- A push is all or nothing: one invalid entry refuses the whole array and names it.

### Answer questions

`pull` returns the stored entries, not each charge. Work the rest out as the app does:

- **Charges in a period** (a month's movements, what comes next): step from `date` by `repeat`, up to and including `until`. Count every step from `date`, so one that starts on the 31st falls on the last day of a short month and returns to the 31st.
- **Active**: it has a charge after today. Count these to say how many subscriptions there are, not the entries, because a price change makes a new one.
- **Cancelled but still running**: `until` is today or later and no charge is left before it. If another active entry has the same name, it was a price change instead.
- **Cost**: add up `amount` over the active ones, times 52, 12 or 1 for weekly, monthly or yearly. That is the cost per year; a twelfth of it is the cost per month.
- **By payment method**: use `next_method` for the next charge when it is there, else `method`.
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
