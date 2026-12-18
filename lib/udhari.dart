part of 'main.dart';

const moneyInFilter = 'Money in';

String balanceText(int balance) => balance > 0
    ? 'You will get ${money(balance)}'
    : balance < 0
    ? 'You will give ${money(-balance)}'
    : 'All clear';

Color? balanceColor(int balance) => balance > 0
    ? moneyInColor
    : balance < 0
    ? moneyOutColor
    : null;

/// Starts at zero on the day this was installed. Spending and lending raise it,
/// credits, repayments and loans lower it.
class NetSpendCard extends StatelessWidget {
  const NetSpendCard({
    super.key,
    required this.totals,
    required this.from,
    required this.onAddMoney,
  });
  final Totals totals;
  final int from;
  final VoidCallback onAddMoney;

  Widget part(String label, int amount, Color? color) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Text(label, style: const TextStyle(fontSize: 12)),
      Text(
        money(amount),
        style: TextStyle(fontWeight: FontWeight.w700, color: color),
      ),
    ],
  );

  @override
  Widget build(BuildContext context) {
    final since = MaterialLocalizations.of(
      context,
    ).formatShortDate(DateTime.fromMillisecondsSinceEpoch(from));
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.fromLTRB(22, 18, 22, 10),
      decoration: BoxDecoration(
        color: panel,
        borderRadius: BorderRadius.circular(28),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Net spend since $since'),
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(
              money(totals.net),
              style: const TextStyle(fontSize: 32, fontWeight: FontWeight.w800),
            ),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 24,
            runSpacing: 8,
            children: [
              part('Spent', totals.spent, null),
              part('Credited', totals.credited, moneyInColor),
              if (totals.udhari != 0)
                part(
                  totals.udhari > 0 ? 'Udhar given' : 'Udhar taken',
                  totals.udhari.abs(),
                  totals.udhari > 0 ? moneyOutColor : moneyInColor,
                ),
            ],
          ),
          Align(
            alignment: Alignment.centerRight,
            child: TextButton.icon(
              onPressed: onAddMoney,
              icon: const Icon(Icons.add),
              label: const Text('Add money'),
            ),
          ),
        ],
      ),
    );
  }
}

extension UdhariScreens on _LedgerPageState {
  Widget udhari() {
    final people = List<Map>.from(data['people'])
      ..sort((a, b) {
        final open = (a['balance'] == 0 ? 1 : 0) - (b['balance'] == 0 ? 1 : 0);
        return open != 0 ? open : b['balance'].abs() - a['balance'].abs();
      });
    int sum(bool Function(int) test) => people
        .map((p) => p['balance'] as int)
        .where(test)
        .fold(0, (a, b) => a + b.abs());
    Widget total(String label, int amount, Color color) => Expanded(
      child: Card(
        color: panel,
        elevation: 0,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(label),
              FittedBox(
                fit: BoxFit.scaleDown,
                child: Text(
                  money(amount),
                  style: TextStyle(
                    fontSize: 24,
                    fontWeight: FontWeight.w800,
                    color: color,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 88),
      children: [
        Row(
          children: [
            total('You will get', sum((b) => b > 0), moneyInColor),
            total('You will give', sum((b) => b < 0), moneyOutColor),
          ],
        ),
        const SizedBox(height: 8),
        if (people.isEmpty)
          const ListTile(
            title: Text('No udhari yet'),
            subtitle: Text(
              'Add money you gave or took as udhar. You can also open an expense and choose "I gave this as udhar".',
            ),
          ),
        for (final person in people)
          Card(
            color: panel,
            elevation: 0,
            child: ListTile(
              leading: CircleAvatar(
                backgroundColor: ink,
                foregroundColor: accent,
                child: Text(
                  String.fromCharCode(person['name'].runes.first).toUpperCase(),
                ),
              ),
              title: Text(person['name']),
              subtitle: Text(
                balanceText(person['balance']),
                style: TextStyle(color: balanceColor(person['balance'])),
              ),
              trailing: const Icon(Icons.chevron_right),
              onTap: () => Navigator.push(
                context,
                MaterialPageRoute<void>(
                  builder: (_) => PersonPage(page: this, id: person['id']),
                ),
              ),
            ),
          ),
      ],
    );
  }

  /// Opens the sheet for a new entry, or for an existing manual one.
  Future<void> editMove(String kind, {Map? move, int? personId}) async {
    final saved = await showModalBottomSheet<bool>(
      context: context,
      useSafeArea: true,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (_) => MoveSheet(
        people: List<Map>.from(data['people']),
        kind: kind,
        move: move,
        personId: personId,
      ),
    );
    if (saved == true) await refresh();
  }

  Widget reviewIncoming(List<Map> pending) => Card(
    color: panel,
    margin: const EdgeInsets.only(top: 12),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const Padding(
          padding: EdgeInsets.fromLTRB(16, 16, 16, 0),
          child: Text(
            'Check money received',
            style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold),
          ),
        ),
        for (final m in pending)
          ListTile(
            title: Text(
              '${money(m['amount'])} from ${(m['name'] ?? '') == '' ? 'unknown' : m['name']}',
            ),
            subtitle: Text(
              m['review'] == 1
                  ? 'Possible duplicate, not counted yet'
                  : 'Is this your udhar coming back? Not counted yet',
            ),
            trailing: const Icon(Icons.chevron_right),
            onTap: () => manageMove(m),
          ),
      ],
    ),
  );

  Widget moveTile(BuildContext context, Map m, {bool showPerson = true}) {
    final label = moveLabels[m['kind']]!;
    final name = showPerson ? m['person'] ?? m['name'] ?? '' : '';
    return Card(
      color: panel,
      elevation: 0,
      child: ListTile(
        leading: CircleAvatar(
          backgroundColor: ink,
          foregroundColor: isMoneyIn(m) ? moneyInColor : moneyOutColor,
          child: Icon(isMoneyIn(m) ? Icons.south_west : Icons.north_east),
        ),
        title: Text(name == '' ? label : name),
        trailing: Text(
          '${isMoneyIn(m) ? '+' : '−'}${money(m['amount'])}',
          style: TextStyle(color: isMoneyIn(m) ? moneyInColor : moneyOutColor),
        ),
        subtitle: Text(
          [
            transactionLabel(context, {...m, 'timeKind': 'manual'}),
            [
              if (name != '') label,
              if (m['entry_id'] != null)
                'From an expense${(m['name'] ?? '') == '' ? '' : ': ${m['name']}'}'
              else
                appNames[m['source']] ??
                    (m['source'] == 'Manual' ? 'Added by you' : m['source']),
            ].join(' · '),
            if ((m['note'] ?? '') != '') m['note'],
          ].join('\n'),
        ),
        onTap: () => manageMove(m),
      ),
    );
  }

  Future<void> manageMove(Map m) async {
    final people = List<Map>.from(data['people']);
    final suggested = people.where((p) => p['id'] == m['suggest']).firstOrNull;
    final tracked = m['source'] != 'Manual' && m['entry_id'] == null;
    final choice = await showDialog<String>(
      context: context,
      builder: (c) {
        Widget option(String value, String text) => SimpleDialogOption(
          onPressed: () => Navigator.pop(c, value),
          child: Text(text),
        );
        Widget detail(String text) => Padding(
          padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 8),
          child: SelectableText(text),
        );
        return SimpleDialog(
          title: Text(
            [
              money(m['amount']),
              m['person'] ?? m['name'] ?? '',
            ].where((t) => t != '').join(' · '),
          ),
          children: [
            detail(
              '${moveLabels[m['kind']]}\n${transactionLabel(c, {...m, 'timeKind': 'manual'})}',
            ),
            if ((m['note'] ?? '') != '') detail(m['note']),
            if ((m['ref'] ?? '') != '') detail('Reference  ${m['ref']}'),
            if (tracked) ...[
              if (suggested != null)
                option('suggested', '${suggested['name']} returned my money'),
              if (m['review'] != 0 || m['kind'] != 'add')
                option('add', 'Normal money, not udhar'),
              if (people.isNotEmpty)
                option(
                  'received',
                  suggested == null
                      ? 'Someone returned my money'
                      : 'Someone else returned my money',
                ),
              option('borrowed', 'I took this as udhar'),
            ],
            if (m['entry_id'] != null)
              option('delete', 'Not udhar, count as an expense')
            else ...[
              if (m['source'] == 'Manual') option('edit', 'Edit'),
              option(
                'delete',
                m['review'] == 1 ? 'Delete duplicate' : 'Delete',
              ),
            ],
            option('cancel', 'Cancel'),
          ],
        );
      },
    );
    if (!mounted) return;
    switch (choice) {
      case 'edit':
        await editMove(m['kind'], move: m);
      case 'delete':
        await action('deleteMove', m['id']);
      case 'add':
        await action('confirmIncoming', {'id': m['id'], 'kind': 'add'});
      case 'suggested':
        await action('confirmIncoming', {
          'id': m['id'],
          'kind': 'received',
          'personId': suggested!['id'],
        });
      case 'received' || 'borrowed':
        final person = await pickPerson(
          context,
          people,
          choice == 'received'
              ? 'Who returned your money?'
              : 'Who gave you this?',
          allowNew: choice == 'borrowed',
        );
        if (person != null)
          await action('confirmIncoming', {
            'id': m['id'],
            'kind': choice,
            ...person,
          });
    }
  }
}

/// Returns `{personId: id}` or, for someone new, `{person: name}`.
Future<Map<String, Object>?> pickPerson(
  BuildContext context,
  List<Map> people,
  String title, {
  bool allowNew = true,
}) => showDialog<Map<String, Object>>(
  context: context,
  builder: (_) =>
      _PersonDialog(people: people, title: title, allowNew: allowNew),
);

class _PersonDialog extends StatefulWidget {
  const _PersonDialog({
    required this.people,
    required this.title,
    required this.allowNew,
  });
  final List<Map> people;
  final String title;
  final bool allowNew;
  @override
  State<_PersonDialog> createState() => _PersonDialogState();
}

class _PersonDialogState extends State<_PersonDialog> {
  String name = '';
  void addNew() => Navigator.pop(context, {'person': name});
  @override
  Widget build(BuildContext context) => AlertDialog(
    title: Text(widget.title),
    content: SizedBox(
      width: double.maxFinite,
      child: ListView(
        shrinkWrap: true,
        children: [
          for (final p in widget.people)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(p['name']),
              subtitle: Text(balanceText(p['balance'])),
              onTap: () => Navigator.pop(context, {'personId': p['id']}),
            ),
          if (widget.allowNew)
            TextField(
              autofocus: widget.people.isEmpty,
              textCapitalization: TextCapitalization.words,
              decoration: const InputDecoration(labelText: 'New person'),
              onChanged: (v) => setState(() => name = v.trim()),
              onSubmitted: (_) => name.isEmpty ? null : addNew(),
            ),
        ],
      ),
    ),
    actions: [
      TextButton(
        onPressed: () => Navigator.pop(context),
        child: const Text('Cancel'),
      ),
      if (widget.allowNew)
        FilledButton(
          onPressed: name.isEmpty ? null : addNew,
          child: const Text('Use new person'),
        ),
    ],
  );
}

/// Adds or edits money received (opened with kind `add`) or an udhari entry.
class MoveSheet extends StatefulWidget {
  const MoveSheet({
    super.key,
    required this.people,
    required this.kind,
    this.move,
    this.personId,
  });
  final List<Map> people;
  final String kind;
  final Map? move;
  final int? personId;
  @override
  State<MoveSheet> createState() => _MoveSheetState();
}

class _MoveSheetState extends State<MoveSheet> {
  static const newPerson = -1;
  final form = GlobalKey<FormState>();
  late final bool income = widget.kind == 'add';
  late String kind = widget.kind;
  late int? personId = widget.move?['person_id'] ?? widget.personId;
  late String amount = widget.move == null
      ? ''
      : money(widget.move!['amount']).substring(1);
  late String name = widget.move?['name'] ?? '';
  late String note = widget.move?['note'] ?? '';
  late DateTime date = widget.move == null
      ? DateTime.now()
      : DateTime.fromMillisecondsSinceEpoch(
          widget.move!['eventAt'] ?? widget.move!['time'],
        );
  String person = '';
  bool saving = false;
  String? failure;

  bool get repayment => kind == 'received' || kind == 'repaid';

  /// Add money only offers people who owe something.
  List<Map> get choices => income
      ? widget.people.where((p) => p['balance'] > 0).toList()
      : widget.people;

  Future<void> save() async {
    if (saving || !form.currentState!.validate()) return;
    setState(() {
      saving = true;
      failure = null;
    });
    try {
      await channel.invokeMethod('saveMove', {
        'id': widget.move?['id'],
        'kind': kind,
        'amount': amount,
        'name': kind == 'add' ? name : '',
        'note': note,
        'eventAt': date.millisecondsSinceEpoch,
        if (kind != 'add')
          if (personId == newPerson) 'person': person else 'personId': personId,
      });
      if (mounted) Navigator.pop(context, true);
    } on PlatformException catch (e) {
      if (mounted)
        setState(() {
          saving = false;
          failure = e.message ?? 'Could not save. Try again.';
        });
    }
  }

  List<Widget> personFields() => [
    DropdownButtonFormField<int>(
      key: ValueKey(repayment),
      initialValue:
          choices.any((p) => p['id'] == personId) ||
              (personId == newPerson && !repayment)
          ? personId
          : null,
      isExpanded: true,
      decoration: const InputDecoration(labelText: 'Person'),
      items: [
        for (final p in choices)
          DropdownMenuItem(
            value: p['id'],
            child: Text(
              '${p['name']} · ${balanceText(p['balance'])}',
              overflow: TextOverflow.ellipsis,
            ),
          ),
        if (!repayment)
          const DropdownMenuItem(value: newPerson, child: Text('New person')),
      ],
      validator: (v) => v == null ? 'Choose a person' : null,
      onChanged: (v) => setState(() => personId = v),
    ),
    if (personId == newPerson && !repayment)
      TextFormField(
        textCapitalization: TextCapitalization.words,
        decoration: const InputDecoration(labelText: 'Name'),
        onChanged: (v) => person = v.trim(),
        validator: (_) => person.isEmpty ? 'Enter a name' : null,
      ),
  ];

  @override
  Widget build(BuildContext context) => SingleChildScrollView(
    padding: EdgeInsets.fromLTRB(
      20,
      0,
      20,
      24 + MediaQuery.viewInsetsOf(context).bottom,
    ),
    child: Form(
      key: form,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 14,
        children: [
          Text(
            widget.move != null
                ? 'Edit entry'
                : income
                ? 'Add money'
                : 'Add udhari',
            style: Theme.of(context).textTheme.titleLarge,
          ),
          if (failure != null)
            Text(
              failure!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          if (!income)
            Wrap(
              spacing: 8,
              runSpacing: 4,
              children: [
                for (final k in const [
                  'lent',
                  'received',
                  'borrowed',
                  'repaid',
                ])
                  ChoiceChip(
                    label: Text(moveLabels[k]!),
                    selected: kind == k,
                    showCheckmark: false,
                    onSelected: (_) => setState(() => kind = k),
                  ),
              ],
            ),
          TextFormField(
            initialValue: amount,
            autofocus: widget.move == null,
            decoration: const InputDecoration(
              labelText: 'Amount',
              prefixText: '₹ ',
            ),
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            onChanged: (v) => amount = v.trim(),
            validator: (_) =>
                RegExp(r'^\d{1,15}(\.\d{1,2})?$').hasMatch(amount) &&
                    double.parse(amount) > 0
                ? null
                : 'Enter a positive amount with up to two decimal places',
          ),
          if (income)
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Is someone returning your udhar?'),
              subtitle: choices.isEmpty
                  ? const Text('No one has to give you money right now')
                  : null,
              value: kind == 'received',
              onChanged: choices.isEmpty
                  ? null
                  : (v) => setState(() => kind = v ? 'received' : 'add'),
            ),
          if (kind == 'add')
            TextFormField(
              initialValue: name,
              textCapitalization: TextCapitalization.sentences,
              decoration: const InputDecoration(
                labelText: 'From (optional)',
                hintText: 'Salary, refund, gift',
              ),
              onChanged: (v) => name = v.trim(),
            )
          else
            ...personFields(),
          TextFormField(
            initialValue: note,
            decoration: const InputDecoration(labelText: 'Note (optional)'),
            onChanged: (v) => note = v.trim(),
          ),
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: const Icon(Icons.calendar_today_outlined),
            title: const Text('Date'),
            trailing: Text(
              MaterialLocalizations.of(context).formatMediumDate(date),
            ),
            onTap: () async {
              final picked = await showDatePicker(
                context: context,
                initialDate: date,
                firstDate: DateTime(1900),
                lastDate: DateTime.now().isAfter(date) ? DateTime.now() : date,
              );
              if (picked != null && mounted)
                setState(
                  () => date = DateTime(
                    picked.year,
                    picked.month,
                    picked.day,
                    date.hour,
                    date.minute,
                  ),
                );
            },
          ),
          FilledButton(
            onPressed: saving ? null : save,
            child: Text(saving ? 'Saving…' : 'Save'),
          ),
        ],
      ),
    ),
  );
}

/// One person's balance and history.
class PersonPage extends StatelessWidget {
  const PersonPage({super.key, required this.page, required this.id});
  final _LedgerPageState page;
  final int id;

  Future<void> settle(BuildContext context, Map person) async {
    final balance = person['balance'] as int;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('Mark fully paid?'),
        content: Text(
          balance > 0
              ? '${person['name']} returned the full ${money(balance)} to you.'
              : 'You returned the full ${money(-balance)} to ${person['name']}.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(c),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(c, true),
            child: const Text('Mark fully paid'),
          ),
        ],
      ),
    );
    if (confirmed == true) await page.action('settle', id);
  }

  Future<void> edit(BuildContext context, Map person) async {
    final values = {
      'id': id,
      'name': person['name'],
      'phone': person['phone'] ?? '',
      'note': person['note'] ?? '',
    };
    final saved = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('Edit person'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            spacing: 12,
            children: [
              for (final field in const {
                'name': 'Name',
                'phone': 'Phone (optional)',
                'note': 'Note (optional)',
              }.entries)
                TextFormField(
                  initialValue: values[field.key],
                  keyboardType: field.key == 'phone'
                      ? TextInputType.phone
                      : null,
                  decoration: InputDecoration(labelText: field.value),
                  onChanged: (v) => values[field.key] = v,
                ),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(c),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(c, true),
            child: const Text('Save'),
          ),
        ],
      ),
    );
    if (saved == true) await page.action('savePerson', values);
  }

  @override
  Widget build(BuildContext context) => ValueListenableBuilder<Map>(
    valueListenable: page.ledgerData,
    builder: (context, data, _) {
      final person = List<Map>.from(
        data['people'],
      ).where((p) => p['id'] == id).firstOrNull;
      if (person == null) return const Scaffold();
      final balance = person['balance'] as int;
      final history = List<Map>.from(
        data['moves'],
      ).where((m) => m['person_id'] == id).toList();
      return Scaffold(
        appBar: AppBar(
          title: Text(person['name']),
          actions: [
            IconButton(
              tooltip: 'Edit person',
              icon: const Icon(Icons.edit_outlined),
              onPressed: () => edit(context, person),
            ),
            if (person['moves'] == 0)
              IconButton(
                tooltip: 'Delete person',
                icon: const Icon(Icons.delete_outline),
                onPressed: () async {
                  Navigator.pop(context);
                  await page.action('deletePerson', id);
                },
              ),
          ],
        ),
        floatingActionButton: FloatingActionButton.extended(
          onPressed: () =>
              page.editMove(balance > 0 ? 'received' : 'lent', personId: id),
          icon: const Icon(Icons.add),
          label: const Text('Add entry'),
        ),
        body: ListView(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 88),
          children: [
            Card(
              color: panel,
              elevation: 0,
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const SizedBox(width: double.infinity),
                    Wrap(
                      alignment: WrapAlignment.spaceBetween,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      spacing: 16,
                      runSpacing: 8,
                      children: [
                        Text(
                          balanceText(balance),
                          style: TextStyle(
                            fontSize: 20,
                            fontWeight: FontWeight.w800,
                            color: balanceColor(balance),
                          ),
                        ),
                        if (balance != 0)
                          FilledButton.tonal(
                            onPressed: () => settle(context, person),
                            child: const Text('Mark fully paid'),
                          ),
                      ],
                    ),
                    for (final detail in [person['phone'], person['note']])
                      if ((detail ?? '') != '') Text(detail),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 8),
            if (history.isEmpty) const ListTile(title: Text('No entries yet')),
            for (final m in history)
              page.moveTile(context, m, showPerson: false),
          ],
        ),
      );
    },
  );
}
