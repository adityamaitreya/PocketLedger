import 'package:flutter_test/flutter_test.dart';
import 'package:pocket_ledger/main.dart' show money;
import 'package:pocket_ledger/spending.dart';

int at(int day) => DateTime(2026, 12, day, 10).millisecondsSinceEpoch;

Map expense(int amount, {int day = 20, int review = 0, String? udhari}) => {
  'amount': amount,
  'time': at(day),
  'review': review,
  'udhari': udhari,
};

Map move(String kind, int amount, {int day = 20, int review = 0}) => {
  'kind': kind,
  'amount': amount,
  'time': at(day),
  'review': review,
};

void main() {
  final start = at(19);
  List<int> totals(List<Map> rows, List<Map> moves) {
    final t = totalsSince(rows, moves, start);
    return [t.spent, t.credited, t.udhari, t.net];
  }

  test('net spend starts at zero and ignores older records', () {
    expect(totals([], []), [0, 0, 0, 0]);
    expect(totals([expense(500, day: 18)], [move('add', 300, day: 18)]), [
      0,
      0,
      0,
      0,
    ]);
  });

  test('spending raises net spend and credits lower it', () {
    expect(totals([expense(1000)], [move('add', 300)]), [1000, 300, 0, 700]);
    expect(totals([expense(100)], [move('add', 300)]), [100, 300, 0, -200]);
  });

  test('unconfirmed rows count nowhere', () {
    expect(
      totals(
        [expense(1000, review: 1)],
        [move('add', 300, review: 1), move('add', 200, review: 2)],
      ),
      [0, 0, 0, 0],
    );
  });

  test('marking an expense as udhari leaves spending but not net spend', () {
    expect(totals([expense(1000)], []), [1000, 0, 0, 1000]);
    expect(totals([expense(1000, udhari: 'Aryan')], [move('lent', 1000)]), [
      0,
      0,
      1000,
      1000,
    ]);
    expect(
      monthlyGroups([
        expense(1000, udhari: 'Aryan'),
        expense(40),
      ], '2026-12').values.map(sumExpenses),
      [40],
    );
  });

  test('repaid udhari cancels out in both directions', () {
    expect(totals([], [move('lent', 500), move('received', 500)]), [
      0,
      0,
      0,
      0,
    ]);
    expect(totals([], [move('borrowed', 500)]), [0, 0, -500, -500]);
    expect(totals([], [move('borrowed', 500), move('repaid', 200)]), [
      0,
      0,
      -300,
      -300,
    ]);
  });

  test('money shows paise and the sign', () {
    expect(money(123405), '₹1234.05');
    expect(money(-101), '−₹1.01');
    expect(money(-50), '−₹0.50');
  });
}
