import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/candidate_api.dart';
import '../../core/models/candidate_models.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/widgets.dart';
import 'job_card.dart';

/// Açık ilanlar: başlığa göre arama ve sayfa sayfa yükleme.
class JobsTab extends StatefulWidget {
  const JobsTab({super.key});

  @override
  State<JobsTab> createState() => _JobsTabState();
}

class _JobsTabState extends State<JobsTab> {
  final _search = TextEditingController();
  final List<Job> _jobs = [];
  int _page = 0;
  bool _last = true;
  bool _loading = false;
  Object? _error;
  String _query = '';

  @override
  void initState() {
    super.initState();
    _load(reset: true);
  }

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  Future<void> _load({required bool reset}) async {
    final page = reset ? 0 : _page + 1;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await context.read<ApiClient>().searchJobs(query: _query, page: page);
      if (!mounted) return;
      setState(() {
        if (reset) _jobs.clear();
        _jobs.addAll(result.content);
        _page = result.page;
        _last = result.last;
      });
    } catch (error) {
      if (mounted) setState(() => _error = error);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  void _submit() {
    _query = _search.text.trim();
    _load(reset: true);
  }

  @override
  Widget build(BuildContext context) {
    return PageFrame(
      title: 'Açık ilanlar',
      subtitle: 'Başlığa göre ara, ilana dokunup başvur.',
      onRefresh: () => _load(reset: true),
      heroExtra: TextField(
        controller: _search,
        textInputAction: TextInputAction.search,
        onSubmitted: (_) => _submit(),
        decoration: InputDecoration(
          hintText: 'Ör. Java, Flutter, veri',
          prefixIcon: const Icon(Icons.search),
          suffixIcon: IconButton(tooltip: 'Ara', onPressed: _submit, icon: const Icon(Icons.arrow_forward)),
        ),
      ),
      children: [
        if (_jobs.isEmpty && _loading)
          const Panel(child: LoadingView(label: 'İlanlar yükleniyor'))
        else if (_jobs.isEmpty && _error != null)
          Panel(
            child: ErrorView(error: _error!, onRetry: () => _load(reset: true)),
          )
        else if (_jobs.isEmpty)
          Panel(
            child: EmptyView(
              icon: Icons.search_off,
              title: _query.isEmpty ? 'Şu an açık ilan yok' : '“$_query” için ilan bulunamadı',
              message: _query.isEmpty
                  ? 'Yeni ilanlar açıldıkça burada görünür.'
                  : 'Başka bir kelimeyle dene.',
            ),
          )
        else ...[
          for (final job in _jobs) JobCard(job: job),
          if (_error != null) ErrorView(error: _error!, onRetry: () => _load(reset: false)),
          if (!_last)
            OutlinedButton(
              onPressed: _loading ? null : () => _load(reset: false),
              child: Text(_loading ? 'Yükleniyor' : 'Daha fazla ilan'),
            ),
        ],
      ],
    );
  }
}
