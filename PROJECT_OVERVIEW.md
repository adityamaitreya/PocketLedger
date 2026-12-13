# Pocket Ledger project overview

## Architecture

Flutter owns the Android app’s screens. A Java activity connects those screens to Android APIs and the database through the Flutter method channel `pocket/ledger`. Android also delivers events directly to a Java SMS receiver and notification listener. These native entry points can write expenses without starting a Flutter screen. All three input paths share one private database, `ledger.db`.

| Input | Entry point | Processing | Result |
|---|---|---|---|
| Manual purchase | Flutter expense editor | Native bridge validates the amount and writes the supplied fields | Editable manual expense |
| Bank SMS | Android SMS broadcast receiver | Match sender, join message parts, parse debit, check duplicates | Tracked expense or a possible duplicate |
| Payment alert | Android notification listener | Match app package, read title and body, parse outgoing payment, check duplicates | Tracked expense or a possible duplicate |
| SMS sample | Flutter bank editor | Run the SMS parser and return preview fields | Preview only. Saving a bank stores the sample with that profile |

## Source map

Java filenames below are relative to `android/app/src/main/java/in/pocket/logbook/`.

| Component | Responsibility |
|---|---|
| `lib/main.dart` | Material theme and navigation, Expenses, Monthly and Tracking screens, payment details, category assignment, filter state and refresh callbacks. |
| `lib/expense_editor.dart` | Full-screen add/edit form. Validates the amount, collects purchase details and closes after the native save succeeds. |
| `lib/bank_editor.dart` | Create or edit bank names, sender IDs and sample messages. Imports text, opens the example and displays parser previews. |
| `lib/spending.dart` | Computes the expense day, groups confirmed expenses by month and category, sums integer amounts, and matches case-insensitive text or currency searches. |
| `MainActivity.java` | Hosts Flutter, implements method-channel commands, requests permissions, opens settings and receives file-picker results. |
| `Sms.java` | Receives Android’s SMS delivery broadcast, checks sender identity and forwards accepted message parts to the ledger. |
| `Alerts.java` | Receives posted notifications for supported payment apps and forwards selected alerts. |
| `Rules.java` | Kotak sender list, bank-specific and generic debit parsing, timestamp extraction and duplicate matching. |
| `BankProfiles.java` | Creates and queries bank and sender tables, seeds Utkarsh, validates edits and resolves an exact enabled sender ID to a bank. |
| `Ledger.java` | SQLite creation and migrations, capture transactions, repeat-event detection, duplicate review, payee rules and change broadcasts. |
| `Test.java` | Standalone Java assertions for sender checks, debit parsing, excluded messages, timestamps and duplicate decisions. Run with assertions enabled. |
| `android/app/src/main/AndroidManifest.xml` | Declares the launcher activity, SMS permission and receiver, notification listener and backup setting. |
| `pubspec.yaml`, `pubspec.lock`, `assets/` | Flutter dependencies and versions, bundled logo and import example. Launcher icon variants are in Android resources. |
| Android Gradle files, `run.sh`, `build.sh` | Configure and build the Android host, run Flutter on a development device, or produce a release-mode APK. |
| Top-level `src/main/` | Earlier Java-only activity and manifest. The active Flutter Android host lives under `android/app/src/main/`. |

## From bank SMS to expense

1. **Delivery.** Android dispatches `android.provider.Telephony.SMS_RECEIVED` to the manifest receiver. The app requests runtime `RECEIVE_SMS` permission. The receiver declaration requires senders of the broadcast to hold `BROADCAST_SMS`. The app listens for incoming broadcasts and does not query an inbox history.
2. **Sender selection.** The receiver reads the originating address. Kotak uses the saved tracking preference and a built-in exact-ID list. Other banks use an exact normalized sender lookup joined to an enabled bank profile. A carrier prefix alone is insufficient.
3. **Multipart handling.** Every SMS part must have the same originating address. The receiver joins the message bodies in order and passes the text, source, event identifier and message timestamp to the capture routine.
4. **Parsing.** The Kotak UPI format can provide amount, recipient UPI ID, bank date and reference. The Utkarsh SuperCard format provides amount, date, 12-hour time and UPI reference. A missing payee stays empty. A generic parser also recognizes certain outgoing-payment phrases and currency formats. Filters reject common OTP, credit, failure, reversal, pending and request messages. These are text rules and their coverage depends on the exact wording.
5. **Time.** Supported explicit bank timestamps are interpreted in India time. For the Utkarsh format without a year, the parser uses the SMS timestamp to choose a current-year or previous-year date. If only a bank date is available, it can still determine the reporting day. The screen labels an SMS or notification timestamp when the exact transaction time is unavailable. Older rows fall back to the stored capture time.
6. **Persistence.** Accepted amounts are converted to integer paise. Capture runs in a database transaction, checks for repeats, applies remembered categories and inserts or updates the matching expense. Ignored text produces no expense.
7. **Refresh.** After a change the native code sends the app-scoped broadcast `in.pocket.logbook.CHANGED`. While the activity is started, its receiver calls Flutter’s `changed` handler. Flutter requests fresh state. Opening or resuming the ledger also refreshes it.

## Payment notifications

The user must grant notification-listener access in Android settings and select the individual apps in Pocket Ledger. Supported packages are Google Pay (`com.google.android.apps.nbu.paisa.user`), PhonePe (`com.phonepe.app`), Paytm (`net.one97.paytm`) and Kotak (`com.msf.kbank.mobile`). The listener skips group summaries, reads the title plus expanded text when available, and falls back to the standard notification text. It passes the notification key and posted time into capture. Android notification access and SMS permission are independent. Actual detection depends on what the selected app includes in its alert.

## SQLite and preferences

The current schema is version 7. The application ID is `in.pocket.logbook`. Kotlin and Dart database plugins are unnecessary in this implementation because the Java bridge calls Android SQLite directly.

| Table | Fields and purpose |
|---|---|
| `entries` | `id` identifies the row. `amount` holds paise. `time` records capture time. `name`, `source` and `ref` hold payee, origin and reference. `review` marks possible duplicates. `bankDate`, `eventAt` and `timeKind` distinguish the reporting date and available time source. `category`, `payment` and `note` hold user details. |
| `seen` | Unique token derived from the incoming event identifier, amount, reference and merchant. Repeat delivery of the same token is ignored. |
| `payee_categories` | Maps a trimmed, lowercase payee to a category when the user selects **Remember for future payments**. |
| `sms_banks` | Stores a unique bank name, sample SMS and enabled flag. New user-created profiles start disabled. |
| `sms_senders` | Maps each unique full sender ID to one profile. Editing a bank replaces its sender list inside a transaction. |

Android SharedPreferences named `settings` hold the Kotak tracking choice and per-app notification switches. Android itself controls permission grants. Live SMS bodies are used during parsing. Persisted data consists of extracted fields and deduplication tokens, plus samples the user explicitly saves. The app manifest disables Android app backup.

**Installation and updates.** Kotak’s 27 IDs ship in the APK. Its switch starts off. Utkarsh’s 13 IDs are seeded on fresh installation and during the version-7 migration. Newly seeded Utkarsh profiles start enabled. The seed uses conflict-tolerant inserts to preserve existing sender ownership. Custom banks, remembered payees and expenses are local to each installation. Schema upgrades also cover the bank date, manual details, event time and source, payee rules, and bank-profile tables.

## Duplicate handling and totals

Capture compares automatic entries with the same amount. It considers recent candidates within five minutes and matching nonempty references beyond that window. Equal references can identify the same payment. Distinct nonempty references distinguish separate transactions. For different capture sources, a matching nonempty payee within 90 seconds can also identify a duplicate. Different SMS bank sources are skipped during cross-source matching. Manual entries are excluded from this comparison.

A confirmed match can gain a bank timestamp, reference, description or remembered category from the later event. Ambiguous candidates can generate a review row. The user can count it separately or delete it. Two real purchases with the same amount and payee close together can meet the timing heuristic. Monthly and daily totals exclude review rows until confirmed; uncategorized confirmed expenses still count.

Monthly reporting uses the bank date when available, otherwise the event or capture date. The dashboard shows today’s total and the current month’s total. The ring expresses today’s share of the month. Monthly groups can be expanded to inspect contributing entries. Filtering and search run on data returned to Flutter. The native state query currently loads the ledger in one result.

## Flutter–Android interface

| Channel operation | Behavior |
|---|---|
| `state`, native callback `changed` | Load entries, banks, switches, senders and SMS permission state; request a refresh after native capture. |
| `add`, `edit`, `delete`, `confirm` | Create or edit a manual expense, remove an entry, or count a flagged entry separately. Native edit targets manual rows only. |
| `categorize` | Label a tracked expense and optionally save its payee rule in the same transaction. |
| `sms`, `bankEnabled`, `permissions` | Toggle Kotak or a bank profile, request SMS permission when enabling, or open app settings. |
| `app`, `access` | Set an eligible notification package switch or open Android notification access settings. |
| `sampleFile`, `previewSms`, `saveBank` | Pick a plain-text file through Android’s document picker, test one SMS, or persist the profile. Preview returns recognized fields without inserting an expense. |

## Extending bank support

For a sender using a recognized format, add the full ID in the phone’s bank editor. Preview a masked sample and verify that the parsed amount matches the debit. If the bank changes its wording, add a parser and a masked regression case in `Rules.java` and `Test.java`. Importing a sample does not train the parser. To distribute a profile on every installation, update native seed data and cover existing installations with a database migration. Verify a fresh install, an upgrade with existing expenses, sender matching with the switch off and on, preview parsing, and live delivery on a permitted device.

## Local configuration and Git

The core app uses Android APIs running on the phone. Its current build requires no external service credentials. The ignore rules cover local SDK paths, environment files, signing keys, local database copies and build packages. Keep any future private configuration in the documented ignored locations. Git ignore rules apply to untracked paths. They do not remove files already committed, redact source code or keep a secret embedded in a shipped APK confidential.
