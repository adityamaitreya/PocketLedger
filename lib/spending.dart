String expenseDay(Map row) =>
    row['bankDate'] ??
    DateTime.fromMillisecondsSinceEpoch(
      row['eventAt'] ?? row['time'],
    ).toIso8601String().substring(0, 10);

String expenseCategory(Map row) => row['category'] ?? 'Uncategorized';

/// Labels for `money_moves.kind`.
const moveLabels = {
  'add': 'Money received',
  'lent': 'I gave (udhar diya)',
  'borrowed': 'I took (udhar liya)',
  'received': 'I got it back (wapas mila)',
  'repaid': 'I returned it (wapas kiya)',
};

bool isMoneyIn(Map move) =>
    const ['add', 'borrowed', 'received'].contains(move['kind']);

/// Money lent to someone is expected back, so it is not spending.
bool isSpending(Map row) => row['review'] == 0 && row['udhari'] == null;

/// [spent] and [credited] exclude udhari. [udhari] is the money lent or paid
/// back minus the money borrowed or received back.
class Totals {
  const Totals(this.spent, this.credited, this.udhari);
  final int spent, credited, udhari;
  int get net => spent - credited + udhari;
}

/// Totals of everything recorded at or after [from] (milliseconds).
Totals totalsSince(Iterable<Map> rows, Iterable<Map> moves, int from) {
  final counted = moves.where((m) => m['review'] == 0 && m['time'] >= from);
  return Totals(
    sumExpenses(rows.where((r) => isSpending(r) && r['time'] >= from)),
    sumExpenses(counted.where((m) => m['kind'] == 'add')),
    counted
        .where((m) => m['kind'] != 'add')
        .fold(
          0,
          (sum, m) => isMoneyIn(m)
              ? sum - m['amount'] as int
              : sum + m['amount'] as int,
        ),
  );
}

int creditedInMonth(Iterable<Map> moves, String month) => sumExpenses(
  moves.where(
    (m) =>
        m['kind'] == 'add' &&
        m['review'] == 0 &&
        expenseDay(m).startsWith(month),
  ),
);

/// Unconfirmed rows first, then the newest day and time.
int compareNewest(Map a, Map b) {
  final review = ((b['review'] as int) == 0 ? 0 : 1).compareTo(
    (a['review'] as int) == 0 ? 0 : 1,
  );
  if (review != 0) return review;
  final day = expenseDay(b).compareTo(expenseDay(a));
  if (day != 0) return day;
  return ((b['eventAt'] ?? b['time']) as int).compareTo(
    (a['eventAt'] ?? a['time']) as int,
  );
}

Map<String, List<Map>> monthlyGroups(Iterable<Map> rows, String month) {
  final groups = <String, List<Map>>{};
  for (final row in rows) {
    if (isSpending(row) && expenseDay(row).startsWith(month)) {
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
  final fields = [
    row['name'],
    row['ref'],
    row['note'],
    row['person'] ?? row['udhari'],
    row['kind'] == null ? expenseCategory(row) : moveLabels[row['kind']],
  ];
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
