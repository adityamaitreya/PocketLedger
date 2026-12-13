part of 'main.dart';

class ExpenseEditor extends StatefulWidget {
  const ExpenseEditor({super.key, this.row});
  final Map? row;
  @override
  State<ExpenseEditor> createState() => _ExpenseEditorState();
}

class _ExpenseEditorState extends State<ExpenseEditor> {
  final form = GlobalKey<FormState>();
  late String amount, name, note, category;
  String? payment;
  late DateTime date;
  TimeOfDay? pickedTime;
  bool saving = false;
  String? failure;

  @override
  void initState() {
    super.initState();
    final row = widget.row;
    final now = DateTime.now();
    amount = row == null ? '' : money(row['amount']).substring(1);
    name = row?['name'] ?? '';
    note = row?['note'] ?? '';
    category = row?['category'] ?? 'Other';
    payment = row?['payment'];
    date = row == null ? now : DateTime.parse(expenseDay(row));
    pickedTime = row == null
        ? TimeOfDay.fromDateTime(now)
        : row['eventAt'] == null
        ? null
        : TimeOfDay.fromDateTime(
            DateTime.fromMillisecondsSinceEpoch(row['eventAt']),
          );
  }

  Future<void> save() async {
    if (saving || !form.currentState!.validate()) return;
    setState(() {
      saving = true;
      failure = null;
    });
    try {
      await channel.invokeMethod(widget.row == null ? 'add' : 'edit', {
        'id': widget.row?['id'],
        'name': name,
        'amount': amount,
        'note': note,
        'category': category,
        'payment': payment,
        'eventAt': pickedTime == null
            ? null
            : DateTime(
                date.year,
                date.month,
                date.day,
                pickedTime!.hour,
                pickedTime!.minute,
              ).millisecondsSinceEpoch,
        'date': date.toIso8601String().substring(0, 10),
      });
      if (mounted) Navigator.pop(context, true);
    } on PlatformException catch (e) {
      if (mounted)
        setState(() {
          saving = false;
          failure = e.message ?? 'Could not save expense. Try again.';
        });
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(widget.row == null ? 'Add expense' : 'Edit expense'),
      actions: [
        Padding(
          padding: const EdgeInsets.only(right: 12),
          child: FilledButton(
            onPressed: saving ? null : save,
            child: Text(saving ? 'Saving…' : 'Save'),
          ),
        ),
      ],
    ),
    body: SafeArea(
      child: Form(
        key: form,
        child: SingleChildScrollView(
          keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
          padding: const EdgeInsets.fromLTRB(20, 12, 20, 24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 14,
            children: [
              if (failure != null)
                Text(
                  failure!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              TextFormField(
                initialValue: amount,
                textInputAction: TextInputAction.next,
                decoration: const InputDecoration(
                  labelText: 'Amount',
                  prefixText: '₹ ',
                ),
                keyboardType: const TextInputType.numberWithOptions(
                  decimal: true,
                ),
                onChanged: (v) => amount = v.trim(),
                validator: (_) =>
                    RegExp(r'^\d{1,15}(\.\d{1,2})?$').hasMatch(amount) &&
                        double.parse(amount) > 0
                    ? null
                    : 'Enter a positive amount with up to two decimal places',
              ),
              TextFormField(
                initialValue: name,
                decoration: const InputDecoration(
                  labelText: 'Paid to (optional)',
                ),
                onChanged: (v) => name = v.trim(),
              ),
              Text('Category', style: Theme.of(context).textTheme.titleSmall),
              Wrap(
                spacing: 8,
                runSpacing: 4,
                children: [
                  for (final c in categories.entries)
                    ChoiceChip(
                      avatar: Icon(c.value, size: 18),
                      label: Text(c.key),
                      selected: category == c.key,
                      showCheckmark: false,
                      onSelected: (_) => setState(() => category = c.key),
                    ),
                ],
              ),
              ExpansionTile(
                tilePadding: EdgeInsets.zero,
                title: const Text('More details'),
                subtitle: Text(
                  [
                    payment,
                    MaterialLocalizations.of(context).formatMediumDate(date),
                    pickedTime?.format(context),
                  ].whereType<String>().join(' · '),
                ),
                initiallyExpanded: widget.row != null,
                maintainState: true,
                children: [
                  DropdownButtonFormField<String>(
                    initialValue: payment,
                    decoration: const InputDecoration(
                      labelText: 'Payment method (optional)',
                    ),
                    items: [
                      for (final p in payments)
                        DropdownMenuItem(value: p, child: Text(p)),
                    ],
                    onChanged: (v) => setState(() => payment = v),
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
                        lastDate: DateTime.now().isAfter(date)
                            ? DateTime.now()
                            : date,
                      );
                      if (picked != null && context.mounted)
                        setState(() => date = picked);
                    },
                  ),
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: const Icon(Icons.schedule),
                    title: const Text('Time'),
                    trailing: Text(pickedTime?.format(context) ?? 'Set time'),
                    onTap: () async {
                      final value = await showTimePicker(
                        context: context,
                        initialTime: pickedTime ?? TimeOfDay.now(),
                      );
                      if (value != null && context.mounted)
                        setState(() => pickedTime = value);
                    },
                  ),
                  TextFormField(
                    initialValue: note,
                    decoration: const InputDecoration(
                      labelText: 'Note (optional)',
                    ),
                    onChanged: (v) => note = v.trim(),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    ),
  );
}
