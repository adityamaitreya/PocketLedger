String expenseDay(Map row) =>
    row['bankDate'] ??
    DateTime.fromMillisecondsSinceEpoch(
      row['eventAt'] ?? row['time'],
    ).toIso8601String().substring(0, 10);

String expenseCategory(Map row) => row['category'] ?? 'Uncategorized';

Map<String, List<Map>> monthlyGroups(Iterable<Map> rows, String month) {
  final groups = <String, List<Map>>{};
  for (final row in rows) {
    if (row['review'] == 0 && expenseDay(row).startsWith(month)) {
      groups.putIfAbsent(expenseCategory(row), () => []).add(row);
    }
  }
  return groups;
}

int sumExpenses(Iterable<Map> rows) =>
    rows.fold(0, (sum, row) => sum + (row['amount'] as int));

bool matchesExpense(Map row, String text) {
  final query = text.trim().toLowerCase();
  if (query.isEmpty) return true;
  final fields = [row['name'], row['ref'], row['note'], expenseCategory(row)];
  if (fields.any(
    (value) => value != null && value.toString().toLowerCase().contains(query),
  ))
    return true;
  final amount = RegExp(
    r'^(?:₹\s*)?([\d,]+)(?:\.(\d{1,2}))?$',
  ).firstMatch(query);
  if (amount == null) return false;
  final cents = int.tryParse(
    amount[1]!.replaceAll(',', '') + (amount[2] ?? '').padRight(2, '0'),
  );
  return cents == row['amount'];
}
