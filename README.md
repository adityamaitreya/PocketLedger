# Pocket Ledger

Pocket Ledger is a local Android expense manager built with Flutter, Java and SQLite. Add cash purchases yourself or let the phone record supported outgoing payments from bank SMS and selected payment-app notifications. The app runs on the phone after installation and requires no server, account or bank API key.

## Install and run

Use Flutter with its bundled Dart SDK (the project requires Dart 3.10 or later in the 3.x series), the Android SDK and a compatible JDK. The Android code targets Java 17 and supports Android API 26 and above. Run these commands from the folder containing `pubspec.yaml`. For a physical phone, enable USB debugging and authorize the computer on the phone.

```bash
flutter doctor
flutter pub get
flutter devices
./run.sh
```

If multiple devices appear, use `./run.sh -d DEVICE_ID`. Press `r` for Flutter hot reload. Restart the build when changing Java code, Android permissions or database initialization.

## Build an APK

```bash
./build.sh
adb install -r build/app/outputs/flutter-apk/app-release.apk
```

The first command builds the APK. The second installs it on a connected Android device. The Gradle release configuration currently uses the local debug signing key for personal-device installation. An in-place update needs the same application ID and compatible signing key to retain the installed ledger.

## Track a first payment

1. Open **Tracking**, enable the bank and grant Android SMS permission. Kotak ships with 27 exact sender IDs and starts switched off. A newly seeded Utkarsh Small Finance Bank profile includes 13 IDs and starts enabled.
2. A new outgoing-payment SMS from a supported sender can create an expense. Tracking begins with incoming messages after setup. Historical inbox messages are outside this flow.
3. To add another bank, choose **Add SMS bank**, enter its name and full sender IDs, and paste a sample or import one UTF-8 text file up to 16 KB. **View example.txt** shows the expected file layout. **Test sample** previews the amount, payee and reference where available. Check the payment amount, particularly in messages that also contain a balance. Save the profile and enable its switch.
4. For payment-app alerts, select the apps under **Payment notifications** and grant Android notification access. Alerts from a selected UPI app can represent payments from several linked banks.

## Use the ledger

- **Expenses** shows today’s spending, the monthly total, and net spend with the amounts spent and credited since version 8 was installed. Add a manual expense with an amount, category, optional payee, date, time, payment method and note. Tap a manual entry to edit it.
- **Add money** records money received, such as salary or a refund, or udhar that someone returned. Supported bank SMS and payment alerts for money received are added automatically. A credit that may be a duplicate or a repayment waits under **Check money received**.
- **Udhari** tracks money per person with four choices: **I gave (udhar diya)**, **I got it back (wapas mila)**, **I took (udhar liya)** and **I returned it (wapas kiya)**. Part payments work, and **Mark fully paid** clears the rest. To turn an expense into udhar, tap it and choose **I gave this as udhar**. Money you gave is not counted as spending.
- **Search** supports merchant or UPI ID, reference, amount, category and note. Category filters can narrow the results further.
- **Categorization** lets you label a tracked payment and remember the choice for future payments to that payee.
- **Monthly** groups spending by category. Change month and expand a category to inspect its transactions. Unconfirmed possible duplicates stay outside totals.
- **Transaction details** lets you inspect dates, times and references, delete an entry or confirm a possible duplicate.

## Developer checks

```bash
flutter analyze
flutter test
mkdir -p build/rule-tests
apps=$(grep -o 'apps={[^;]*' android/app/src/main/java/in/pocket/logbook/Alerts.java)
echo "package in.pocket.logbook; class Alerts{static final String[] $apps;}" > build/rule-tests/Alerts.java  # stand-in for the Android class
javac -encoding UTF-8 -d build/rule-tests android/app/src/main/java/in/pocket/logbook/Rules.java Test.java build/rule-tests/Alerts.java
java -ea -cp build/rule-tests in.pocket.logbook.Test
```

For a device check, add a manual expense, verify its monthly total, then test a masked SMS in the bank editor. Sample preview exercises parsing. A real incoming SMS on an authorized device exercises Android delivery as well.

## Local files and documentation

Keep local API settings in an ignored file such as `.env.local` or under `private/`. Put personal SMS fixtures under `sms-samples/private/`. The committed sample in `assets/example.txt` is demonstration data. App data and custom bank profiles belong to each installation. Uninstalling or clearing app storage removes them.

See [Project overview](PROJECT_OVERVIEW.md) for the source map, event flows, parser rules, database schema, timestamp handling and duplicate detection.
# PocketLedger
