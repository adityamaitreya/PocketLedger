import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'spending.dart';
import 'bank_editor.dart';
part 'expense_editor.dart';
part 'udhari.dart';

const ink = Color(0xff101b2c);
const panel = Color(0xff1c2c42);
const accent = Color(0xff9ac8ff);
const moneyInColor = Color(0xff8fdcb0);
const moneyOutColor = Color(0xffffb4ab);
const categories = {
  'Food': Icons.restaurant,
  'Groceries': Icons.shopping_basket_outlined,
  'Travel': Icons.directions_bus,
  'Shopping': Icons.shopping_bag_outlined,
  'Bills': Icons.receipt_long,
  'Health': Icons.medical_services_outlined,
  'Education': Icons.school_outlined,
  'Other': Icons.more_horiz,
};
const payments = ['Cash', 'UPI', 'Card', 'Bank transfer', 'Other'];

void main() => runApp(
  MaterialApp(
    debugShowCheckedModeBanner: false,
    title: "Pocket Ledger",
    theme: ThemeData(
      brightness: Brightness.dark,
      useMaterial3: true,
      scaffoldBackgroundColor: ink,
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: panel,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(16),
          borderSide: BorderSide.none,
        ),
      ),
      checkboxTheme: CheckboxThemeData(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(7)),
      ),
      colorScheme: ColorScheme.fromSeed(
        seedColor: accent,
        brightness: Brightness.dark,
        primary: accent,
      ),
    ),

    home: const LedgerPage(),
  ),
);

const channel = MethodChannel('pocket/ledger');
const appNames = {
  'com.google.android.apps.nbu.paisa.user': 'Google Pay',
  'com.phonepe.app': 'PhonePe',
  'net.one97.paytm': 'Paytm',
  'com.msf.kbank.mobile': 'Kotak',
  'com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge':
      'Kotak811',
};
String money(int cents) =>
    '${cents < 0 ? '−' : ''}₹${cents.abs() ~/ 100}.${(cents.abs() % 100).toString().padLeft(2, '0')}';

class LedgerPage extends StatefulWidget {
  const LedgerPage({super.key});
  @override
  State<LedgerPage> createState() => _LedgerPageState();
}

class _LedgerPageState extends State<LedgerPage> with WidgetsBindingObserver {
  // Screens pushed on top, such as a person's history, listen to this too.
  final ledgerData = ValueNotifier<Map>({});
  Map get data => ledgerData.value;
  int tab = 0;
  DateTime month = DateTime(DateTime.now().year, DateTime.now().month);
  final search = TextEditingController();
  String query = '';
  String? categoryFilter;
  String? error;
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    channel.setMethodCallHandler((call) async {
      if (call.method == 'changed') await refresh();
    });
    refresh();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    channel.setMethodCallHandler(null);
    search.dispose();
    ledgerData.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) refresh();
  }

  Future<void> refresh() async {
    try {
      final result = await channel.invokeMapMethod('state');
      if (mounted)
        setState(() {
          ledgerData.value = result!;
          error = null;
        });
    } on PlatformException catch (e) {
      if (mounted) setState(() => error = e.message);
    }
  }

  Future<void> action(String name, [Object? value]) async {
    try {
      await channel.invokeMethod(name, value);
      await refresh();
    } on PlatformException catch (e) {
      if (mounted)
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(e.message ?? 'Could not save change')),
        );
    }
  }

  Future<void> add([Map? row]) async {
    FocusManager.instance.primaryFocus?.unfocus();
    final saved = await Navigator.push<bool>(
      context,
      MaterialPageRoute(builder: (_) => ExpenseEditor(row: row)),
    );
    if (saved == true && mounted) await refresh();
  }

  Future<void> manage(Map row) async {
    final choice = await showDialog<String>(
      context: context,
      builder: (c) => SimpleDialog(
        title: Text('${money(row["amount"])} · ${row["name"]}'),
        children: [
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 8),
            child: Text(transactionLabel(c, row)),
          ),
          if (row['note']?.isNotEmpty == true)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 8),
              child: Text(row['note']),
            ),
          if ((row['ref'] ?? '').isNotEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 8),
              child: SelectableText('Reference  ${row["ref"]}'),
            ),
          if (row['source'] != 'Manual')
            SimpleDialogOption(
              onPressed: () => Navigator.pop(c, 'categorize'),
              child: Text(
                row['category'] == null ? 'Add category' : 'Change category',
              ),
            ),
          if (row['source'] == 'Manual')
            SimpleDialogOption(
              onPressed: () => Navigator.pop(c, 'edit'),
              child: const Text('Edit expense'),
            ),
          if (row['udhari'] == null) ...[
            SimpleDialogOption(
              onPressed: () => Navigator.pop(c, 'entryToUdhari'),
              child: const Text('I gave this as udhar'),
            ),
            SimpleDialogOption(
              onPressed: () => Navigator.pop(c, 'entryToIncoming'),
              child: const Text('This was money received'),
            ),
          ] else
            SimpleDialogOption(
              onPressed: () => Navigator.pop(c, 'deleteMove'),
              child: const Text('Not udhar, count as an expense'),
            ),
          if (row['review'] == 1)
            SimpleDialogOption(
              onPressed: () => Navigator.pop(c, 'confirm'),
              child: const Text('Count separately'),
            ),
          SimpleDialogOption(
            onPressed: () => Navigator.pop(c, 'delete'),
            child: const Text('Delete expense'),
          ),
          SimpleDialogOption(
            onPressed: () => Navigator.pop(c),
            child: const Text('Cancel'),
          ),
        ],
      ),
    );
    if (choice == 'categorize' && mounted) {
      await categorize(row);
      return;
    }
    if (choice == 'entryToUdhari') {
      if (!mounted) return;
      final person = await pickPerson(
        context,
        List<Map>.from(data['people']),
        'Who did you give this to?',
      );
      if (person != null) await action(choice!, {'id': row['id'], ...person});
    } else if (choice == 'deleteMove') {
      await action(choice!, row['moveId']);
    } else if (choice == 'edit') {
      await add(row);
    } else if (choice != null) {
      await action(choice, row['id']);
    }
  }

  Future<void> categorize(Map row) async {
    String? selected = row['category'];
    bool remember = false;
    final saved = await showModalBottomSheet<bool>(
      context: context,
      useSafeArea: true,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (sheet) => StatefulBuilder(
        builder: (context, update) => SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                'Expense category',
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 12),
              Wrap(
                spacing: 8,
                children: [
                  for (final item in categories.entries)
                    ChoiceChip(
                      avatar: Icon(item.value, size: 18),
                      label: Text(item.key),
                      selected: selected == item.key,
                      onSelected: (_) => update(() => selected = item.key),
                    ),
                ],
              ),
              if ((row['name'] ?? '').trim().isNotEmpty)
                CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Remember for future payments'),
                  subtitle: Text(row['name']),
                  value: remember,
                  onChanged: (v) => update(() => remember = v ?? false),
                ),
              FilledButton(
                onPressed: selected == null
                    ? null
                    : () => Navigator.pop(sheet, true),
                child: const Text('Save category'),
              ),
            ],
          ),
        ),
      ),
    );
    if (saved == true)
      await action('categorize', {
        'id': row['id'],
        'category': selected,
        'remember': remember,
      });
  }

  String transactionLabel(BuildContext context, Map row) {
    final locale = MaterialLocalizations.of(context);
    final date = locale.formatShortDate(DateTime.parse(expenseDay(row)));
    final stamp = DateTime.fromMillisecondsSinceEpoch(
      row['eventAt'] ?? row['time'],
    );
    final stampDate = stamp.toIso8601String().substring(0, 10);
    final label = switch (row['timeKind']) {
      'sms' => 'SMS time ',
      'notification' => 'Alert time ',
      'manual' || 'bank' => '',
      _ => 'Time ',
    };
    final clock = TimeOfDay.fromDateTime(stamp).format(context);
    final extra = stampDate == expenseDay(row)
        ? ''
        : '${locale.formatShortDate(stamp)} ';
    return '$date · $label$extra$clock';
  }

  Widget ledger() {
    final rows = List<Map>.from(data['rows']);
    final moves = List<Map>.from(data['moves']);
    final pending = moves.where((m) => m['review'] != 0).toList();
    final now = DateTime.now().toIso8601String();
    int total(int length) => rows
        .where(
          (r) =>
              isSpending(r) &&
              expenseDay(r).startsWith(now.substring(0, length)),
        )
        .fold<int>(0, (a, r) => a + (r['amount'] as int));
    // Linked udhari moves are already visible as their expense row.
    final visible = [
      ...rows.where(
        (r) =>
            categoryFilter == null ||
            (r['udhari'] == null && expenseCategory(r) == categoryFilter),
      ),
      ...moves.where(
        (m) =>
            m['review'] == 0 &&
            m['entry_id'] == null &&
            (categoryFilter == null ||
                (categoryFilter == moneyInFilter && isMoneyIn(m))),
      ),
    ].where((r) => matchesExpense(r, query)).toList()..sort(compareNewest);
    return ListView.builder(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 88),
      itemCount: visible.length + 1,
      itemBuilder: (c, i) {
        if (i == 0)
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              SpendingCard(today: total(10), month: total(7)),
              const SizedBox(height: 12),
              NetSpendCard(
                totals: totalsSince(rows, moves, data['totalsFrom']),
                from: data['totalsFrom'],
                onAddMoney: () => editMove('add'),
              ),
              if (pending.isNotEmpty) reviewIncoming(pending),
              const Padding(
                padding: EdgeInsets.fromLTRB(4, 24, 0, 8),
                child: Text(
                  'Transactions',
                  style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
                ),
              ),
              TextField(
                controller: search,
                onChanged: (text) => setState(() => query = text),
                decoration: InputDecoration(
                  hintText: 'Payee, amount or reference',
                  prefixIcon: const Icon(Icons.search),
                  suffixIcon: query.isEmpty
                      ? null
                      : IconButton(
                          tooltip: 'Clear search',
                          icon: const Icon(Icons.close),
                          onPressed: () {
                            search.clear();
                            setState(() => query = '');
                          },
                        ),
                ),
              ),
              const SizedBox(height: 8),
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: Row(
                  spacing: 8,
                  children: [
                    for (final key in <String?>[
                      null,
                      moneyInFilter,
                      ...categories.keys,
                      if (rows.any((r) => r['category'] == null) ||
                          categoryFilter == 'Uncategorized')
                        'Uncategorized',
                    ])
                      FilterChip(
                        avatar: Icon(
                          key == null
                              ? Icons.apps
                              : key == moneyInFilter
                              ? Icons.south_west
                              : categories[key] ?? Icons.receipt_long_outlined,
                          size: 16,
                        ),
                        label: Text(key ?? 'All'),
                        selected: key == categoryFilter,
                        showCheckmark: false,
                        onSelected: (selected) => setState(
                          () => categoryFilter = selected ? key : null,
                        ),
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 8),
              if (visible.isEmpty)
                ListTile(
                  title: Text(
                    rows.isEmpty && moves.isEmpty
                        ? 'No transactions yet'
                        : query.isEmpty
                        ? 'Nothing in this category yet'
                        : 'No matching transactions',
                  ),
                ),
            ],
          );
        final row = visible[i - 1];
        return row['kind'] == null ? expenseTile(c, row) : moveTile(c, row);
      },
    );
  }

  Widget expenseTile(BuildContext c, Map r) {
    return Card(
      color: panel,
      elevation: 0,
      child: ListTile(
        leading: CircleAvatar(
          backgroundColor: ink,
          foregroundColor: accent,
          child: Icon(categories[r['category']] ?? Icons.receipt_long_outlined),
        ),
        title: Text(r['name'] == '' ? (r['category'] ?? 'Expense') : r['name']),
        trailing: Text(money(r['amount'])),
        subtitle: Text(
          '${transactionLabel(c, r)}\n${[if (r['udhari'] != null) 'Udhar to ${r['udhari']}, not in spending', if (r['category'] != null) r['category'], r['payment'] ?? appNames[r['source']] ?? (r['source'] == 'Manual' ? 'Added by you' : r['source'])].join(' · ')}${r["review"] == 1 ? "\nPossible duplicate · tap to review" : ""}',
        ),
        onTap: () => manage(r),
      ),
    );
  }

  Widget breakdown() {
    final key = month.toIso8601String().substring(0, 7);
    final groups = monthlyGroups(List<Map>.from(data['rows']), key);
    final totals = {
      for (final g in groups.entries) g.key: sumExpenses(g.value),
    };
    final spent = totals.values.fold<int>(0, (a, b) => a + b);
    final credited = creditedInMonth(List<Map>.from(data['moves']), key);
    final names = totals.keys.toList()
      ..sort((a, b) => totals[b]!.compareTo(totals[a]!));
    final now = DateTime.now();
    void move(int offset) =>
        setState(() => month = DateTime(month.year, month.month + offset));
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            IconButton(
              tooltip: 'Previous month',
              icon: const Icon(Icons.chevron_left),
              onPressed: () => move(-1),
            ),
            Text(
              MaterialLocalizations.of(context).formatMonthYear(month),
              style: Theme.of(context).textTheme.titleLarge,
            ),
            IconButton(
              tooltip: 'Next month',
              icon: const Icon(Icons.chevron_right),
              onPressed: month.isBefore(DateTime(now.year, now.month))
                  ? () => move(1)
                  : null,
            ),
          ],
        ),
        Card(
          color: panel,
          child: ListTile(
            title: const Text('Total spent'),
            subtitle: credited == 0
                ? null
                : Text(
                    'Credited ${money(credited)} · Net ${money(spent - credited)}',
                  ),
            trailing: Text(
              money(spent),
              style: Theme.of(context).textTheme.titleLarge,
            ),
          ),
        ),
        if (names.isEmpty)
          const ListTile(title: Text('No spending this month')),
        for (final name in names)
          ExpansionTile(
            key: PageStorageKey('$key/$name'),
            leading: Icon(categories[name] ?? Icons.receipt_long_outlined),
            title: Text(name),
            subtitle: Text(money(totals[name]!)),
            children: [for (final r in groups[name]!) expenseTile(context, r)],
          ),
      ],
    );
  }

  Future<void> editBank([Map? bank]) async {
    final saved = await Navigator.push<bool>(
      context,
      MaterialPageRoute(
        builder: (_) => BankEditor(bank: bank, channel: channel),
      ),
    );
    if (saved == true && mounted) await refresh();
  }

  Widget tracking() => ListView(
    children: [
      SwitchListTile(
        title: const Text('Track Kotak SMS'),
        value: data['enabled'],
        onChanged: (v) => action('sms', v),
        subtitle: Text(
          data['enabled']
              ? (data['granted']
                    ? 'Listening for new payment messages'
                    : 'SMS permission required')
              : 'Off',
        ),
      ),
      if (!data['granted'] &&
          (data['enabled'] ||
              (data['banks'] as List).any((b) => b['enabled'] == true)))
        ListTile(
          title: const Text('Open app permissions'),
          onTap: () => action('permissions'),
        ),
      ExpansionTile(
        title: Text('Bank message senders (${data["senders"].length})'),
        children: [
          Padding(
            padding: const EdgeInsets.all(16),
            child: SelectableText(data['senders'].join('   ')),
          ),
        ],
      ),
      for (final bank in data['banks'])
        ListTile(
          title: Text(bank['name']),
          subtitle: Text('${bank["senders"].length} sender IDs · Tap to edit'),
          onTap: () => editBank(bank),
          trailing: Switch(
            value: bank['enabled'],
            onChanged: (v) =>
                action('bankEnabled', {'id': bank['id'], 'enabled': v}),
          ),
        ),
      ListTile(
        leading: const Icon(Icons.add_business_outlined),
        title: const Text('Add SMS bank'),
        onTap: () => editBank(),
      ),
      const ListTile(
        title: Text('Payment notifications'),
        subtitle: Text(
          'Selected apps can report payments from any linked bank.',
        ),
      ),
      for (final e in (data['apps'] as Map).entries)
        CheckboxListTile(
          title: Text(appNames[e.key] ?? e.key),
          value: e.value,
          onChanged: (v) => action('app', {'pkg': e.key, 'on': v}),
        ),
      ListTile(
        title: const Text('Open notification access'),
        onTap: () => action('access'),
      ),
    ],
  );
  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      leading: Padding(
        padding: const EdgeInsets.all(8),
        child: ClipRRect(
          borderRadius: BorderRadius.circular(12),
          child: Image.asset(
            'assets/pocket_ledger.png',
            excludeFromSemantics: true,
          ),
        ),
      ),
      title: Text(
        [
          'Pocket Ledger',
          'Monthly breakdown',
          'Udhari',
          'Automatic tracking',
        ][tab],
      ),
    ),
    body: SafeArea(
      child: error != null
          ? ListTile(title: Text(error!), onTap: refresh)
          : data.isEmpty
          ? const Center(child: CircularProgressIndicator())
          : tab == 3
          ? tracking()
          : tab == 2
          ? udhari()
          : tab == 1
          ? breakdown()
          : ledger(),
    ),
    floatingActionButton: tab == 3 || data.isEmpty
        ? null
        : tab == 2
        ? FloatingActionButton.extended(
            onPressed: () => editMove('lent'),
            icon: const Icon(Icons.add),
            label: const Text('Add udhari'),
          )
        : FloatingActionButton.extended(
            onPressed: add,
            icon: const Icon(Icons.add),
            label: const Text('Add expense'),
          ),
    bottomNavigationBar: NavigationBar(
      selectedIndex: tab,
      onDestinationSelected: (i) => setState(() => tab = i),
      destinations: const [
        NavigationDestination(
          icon: Icon(Icons.receipt_long),
          label: 'Expenses',
        ),
        NavigationDestination(
          icon: Icon(Icons.bar_chart_rounded),
          label: 'Monthly',
        ),
        NavigationDestination(
          icon: Icon(Icons.handshake_outlined),
          label: 'Udhari',
        ),
        NavigationDestination(
          icon: Icon(Icons.sms_outlined),
          label: 'Tracking',
        ),
      ],
    ),
  );
}

// Adapted from Today's summary card. The ring shows the fraction spent today.
class SpendingCard extends StatelessWidget {
  final int today, month;
  const SpendingCard({super.key, required this.today, required this.month});
  @override
  Widget build(BuildContext context) {
    final share = month == 0 ? 0.0 : today / month;
    return Container(
      padding: const EdgeInsets.all(22),
      decoration: BoxDecoration(
        color: accent,
        borderRadius: BorderRadius.circular(28),
      ),
      child: DefaultTextStyle(
        style: const TextStyle(color: ink, fontSize: 14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              MaterialLocalizations.of(
                context,
              ).formatMediumDate(DateTime.now()),
              style: const TextStyle(fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 12),
            const Text('Spent today'),
            FittedBox(
              fit: BoxFit.scaleDown,
              child: Text(
                money(today),
                style: const TextStyle(
                  fontSize: 48,
                  height: 1.15,
                  letterSpacing: -2,
                  fontWeight: FontWeight.w900,
                ),
              ),
            ),
            const Divider(color: Color(0x440f2037), height: 32),
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'This month   ${money(month)}',
                        style: const TextStyle(fontWeight: FontWeight.w700),
                      ),
                      const SizedBox(height: 4),
                      Text('${(share * 100).round()}% spent today'),
                    ],
                  ),
                ),
                SizedBox.square(
                  dimension: 40,
                  child: TweenAnimationBuilder<double>(
                    duration: Duration(
                      milliseconds: MediaQuery.disableAnimationsOf(context)
                          ? 0
                          : 260,
                    ),
                    tween: Tween<double>(begin: 0, end: share),
                    builder: (_, v, child) => CircularProgressIndicator(
                      value: v,
                      strokeCap: StrokeCap.round,
                      strokeWidth: 5,
                      color: ink,
                      backgroundColor: const Color(0xff78a7db),
                    ),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
