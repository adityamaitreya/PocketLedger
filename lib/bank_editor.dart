import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

class BankEditor extends StatefulWidget {
  final Map? bank;
  final MethodChannel channel;
  const BankEditor({super.key, required this.bank, required this.channel});
  @override
  State<BankEditor> createState() => _BankEditorState();
}

class _BankEditorState extends State<BankEditor> {
  late final name = TextEditingController(text: widget.bank?['name']);
  late final senders = TextEditingController(
    text: (widget.bank?['senders'] as List?)?.join('\n'),
  );
  late final sample = TextEditingController(text: widget.bank?['sample']);
  String? message;
  bool busy = false;
  @override
  void dispose() {
    name.dispose();
    senders.dispose();
    sample.dispose();
    super.dispose();
  }

  Future<void> showExample() async {
    final text = (await rootBundle.loadString('assets/example.txt')).trim();
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: const Text('example.txt'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Save one complete outgoing payment SMS as a UTF-8 .txt file (up to 16 KB). Enter the sender ID separately in the bank form.',
              ),
              const SizedBox(height: 16),
              SelectableText(text),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog),
            child: const Text('Close'),
          ),
          TextButton.icon(
            icon: const Icon(Icons.copy_outlined),
            label: const Text('Copy SMS'),
            onPressed: () async {
              await Clipboard.setData(ClipboardData(text: text));
              if (dialog.mounted) Navigator.pop(dialog);
            },
          ),
        ],
      ),
    );
  }

  Future<void> run(String command) async {
    setState(() {
      busy = true;
      message = null;
    });
    try {
      if (command == 'import') {
        final value = await widget.channel.invokeMethod<String>('sampleFile');
        if (mounted && value != null) sample.text = value.trim();
      } else if (command == 'preview') {
        final row = await widget.channel.invokeMapMethod(
          'previewSms',
          sample.text,
        );
        if (!mounted) return;
        message = row == null
            ? 'No payment recognized.'
            : [
                '${row["incoming"] ? "Money received" : "Amount"} ₹${(row["amount"] / 100).toStringAsFixed(2)}',
                if (row['merchant'] != '')
                  '${row["incoming"] ? "From" : "Payee"} ${row["merchant"]}',
                if (row['ref'] != '') 'Reference ${row["ref"]}',
              ].join('\n');
      } else {
        await widget.channel.invokeMethod('saveBank', {
          'id': widget.bank?['id'],
          'name': name.text,
          'senders': senders.text,
          'sample': sample.text.trim(),
        });
        if (mounted) Navigator.pop(context, true);
      }
    } on PlatformException catch (e) {
      message = e.message ?? 'Unable to complete this action';
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(widget.bank == null ? 'Add SMS bank' : 'Edit SMS bank'),
    ),
    body: SafeArea(
      child: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          TextField(
            controller: name,
            decoration: const InputDecoration(
              labelText: 'Bank name',
              hintText: 'Central Bank of India',
            ),
          ),
          const SizedBox(height: 16),
          TextField(
            controller: senders,
            minLines: 2,
            maxLines: 5,
            decoration: const InputDecoration(
              labelText: 'Full SMS sender IDs',
              helperText: 'Separate IDs with commas or new lines.',
            ),
          ),
          const SizedBox(height: 16),
          TextField(
            controller: sample,
            minLines: 3,
            maxLines: 7,
            maxLength: 16384,
            onChanged: (_) => setState(() => message = null),
            decoration: const InputDecoration(
              labelText: 'Sample payment SMS',
              helperText: 'Use one message. You can mask account numbers.',
            ),
          ),
          Wrap(
            spacing: 8,
            children: [
              TextButton.icon(
                onPressed: busy ? null : () => run('import'),
                icon: const Icon(Icons.file_open_outlined),
                label: const Text('Import .txt'),
              ),
              TextButton.icon(
                onPressed: busy || sample.text.trim().isEmpty
                    ? null
                    : () => run('preview'),
                icon: const Icon(Icons.preview_outlined),
                label: const Text('Test sample'),
              ),
            ],
          ),
          Align(
            alignment: Alignment.centerLeft,
            child: TextButton.icon(
              onPressed: showExample,
              icon: const Icon(Icons.description_outlined),
              label: const Text('View example.txt'),
            ),
          ),
          if (message != null)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 12),
              child: Text(message!, semanticsLabel: message),
            ),
          FilledButton(
            onPressed: busy ? null : () => run('save'),
            child: const Text('Save bank'),
          ),
        ],
      ),
    ),
  );
}
