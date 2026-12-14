import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/recruiter_api.dart';
import '../../core/models/candidate_models.dart';
import '../../core/models/recruiter_models.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import 'job_validation.dart';

/// Yeni ilan veya ilan düzenleme formu (web `JobFormPage` ile aynı alanlar ve kurallar). [job] verilirse
/// düzenleme. Kaydedilince ekran kapanır ve kaydedilen ilanı döndürür; vazgeçilirse null.
/// Kaydedilmemiş değişiklik varken geri gitmek onay ister (uzun ilan metni yanlışlıkla kaybolmasın).
class JobFormScreen extends StatefulWidget {
  const JobFormScreen({super.key, this.job});

  final Job? job;

  @override
  State<JobFormScreen> createState() => _JobFormScreenState();
}

class _JobFormScreenState extends State<JobFormScreen> {
  /// Formda alanı olan istek alanları; backend bunlardan birine hata dönerse hata o alanın altında gösterilir.
  static const _formFields = ['title', 'companyName', 'description', 'requiredSkills', 'minExperienceYears'];

  late final _title = TextEditingController(text: widget.job?.title);
  late final _company = TextEditingController(text: widget.job?.companyName);
  late final _description = TextEditingController(text: widget.job?.description);
  // Sayı alanı boş bırakılabilsin diye metin olarak tutulur
  late final _years = TextEditingController(text: '${widget.job?.minExperienceYears ?? 0}');
  final _skillDraft = TextEditingController();
  late List<String> _skills = [...?widget.job?.requiredSkills];
  Map<String, String> _errors = {};
  String? _skillError;
  String? _formError;
  bool _busy = false;
  bool _dirty = false;

  bool get _editing => widget.job != null;

  @override
  void initState() {
    super.initState();
    for (final controller in [_title, _company, _description, _years, _skillDraft]) {
      controller.addListener(_markDirty);
    }
  }

  @override
  void dispose() {
    for (final controller in [_title, _company, _description, _years, _skillDraft]) {
      controller.dispose();
    }
    super.dispose();
  }

  void _markDirty() {
    if (!_dirty) setState(() => _dirty = true);
  }

  /// Yazılan yetkinliği (virgülle ayrılmış birden çok olabilir) listeye ekler.
  void _commitSkills() {
    if (_skillDraft.text.trim().isEmpty) return;
    final result = addSkills(_skills, _skillDraft.text);
    setState(() {
      _skills = result.skills;
      _skillError = result.error;
      _dirty = true;
      if (result.error == null) _errors.remove('requiredSkills');
    });
    if (result.error == null) _skillDraft.clear();
  }

  void _removeSkill(String skill) => setState(() {
    _skills = _skills.where((item) => item != skill).toList();
    _skillError = null;
    _dirty = true;
  });

  JobInput get _input => JobInput(
    title: _title.text,
    companyName: _company.text,
    description: _description.text,
    requiredSkills: _skills,
    minExperienceYears: int.tryParse(_years.text.trim()),
  );

  Future<void> _submit() async {
    FocusScope.of(context).unfocus();
    // Kutuda kalmış, henüz eklenmemiş yetkinlik de gönderilsin
    _commitSkills();
    if (_skillError != null) return;
    final input = _input;
    final errors = validateJob(input);
    setState(() {
      _errors = errors;
      _formError = null;
    });
    if (errors.isNotEmpty) return;

    setState(() => _busy = true);
    final api = context.read<ApiClient>();
    final job = widget.job;
    try {
      final saved = job == null ? await api.createJob(input) : await api.updateJob(job.id, input);
      if (!mounted) return;
      _dirty = false;
      Navigator.of(context).pop(saved);
    } on ApiException catch (error) {
      if (!mounted) return;
      setState(() {
        _errors = _serverFieldErrors(error);
        _formError = _errors.keys.any(_formFields.contains) ? null : error.message;
      });
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  /// Backend'in "requiredSkills[2]" gibi liste elemanı hatalarını listenin alanına bağlar.
  Map<String, String> _serverFieldErrors(ApiException error) {
    final result = <String, String>{};
    for (final MapEntry(:key, :value) in error.fieldErrorMap.entries) {
      result.putIfAbsent(key.replaceFirst(RegExp(r'\[\d+\]$'), ''), () => value);
    }
    return result;
  }

  Future<bool> _confirmDiscard() async {
    final discard = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Değişiklikler kaydedilmedi'),
        content: Text(
          _editing ? 'Çıkarsan ilandaki değişikliklerin kaybolur.' : 'Çıkarsan yazdığın ilan kaybolur.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Düzenlemeye dön')),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: AppColors.danger),
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Çık'),
          ),
        ],
      ),
    );
    return discard ?? false;
  }

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return PopScope<Job>(
      canPop: !_dirty,
      onPopInvokedWithResult: (didPop, _) async {
        if (didPop || _busy) return;
        final navigator = Navigator.of(context);
        if (await _confirmDiscard() && mounted) {
          setState(() => _dirty = false);
          navigator.pop();
        }
      },
      child: PageFrame(
        title: _editing ? 'İlanı düzenle' : 'Yeni ilan',
        eyebrow: widget.job?.companyName,
        subtitle: _editing
            ? 'Yetkinlikleri değiştirirsen yeni başvurular güncel listeye göre puanlanır; mevcut puanlar değişmez.'
            : 'Aranan yetkinlikleri net yaz: CV’ler bu listeye göre okunur ve puanlanır.',
        showBack: true,
        bottomBar: FilledButton(
          onPressed: _busy ? null : _submit,
          child: _busy
              ? const SizedBox.square(
                  dimension: 22,
                  child: CircularProgressIndicator(strokeWidth: 2.5, color: Colors.white),
                )
              : Text(_editing ? 'Değişiklikleri kaydet' : 'İlanı yayınla'),
        ),
        children: [
          if (_formError != null) MessageBanner(_formError!),
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                TextField(
                  controller: _title,
                  maxLength: JobLimits.title,
                  textCapitalization: TextCapitalization.sentences,
                  textInputAction: TextInputAction.next,
                  decoration: InputDecoration(
                    labelText: 'Pozisyon',
                    hintText: 'Örn. Backend Geliştirici',
                    errorText: _errors['title'],
                    counterText: '',
                  ),
                ),
                const SizedBox(height: 14),
                TextField(
                  controller: _company,
                  maxLength: JobLimits.companyName,
                  textCapitalization: TextCapitalization.words,
                  textInputAction: TextInputAction.next,
                  decoration: InputDecoration(
                    labelText: 'Şirket',
                    errorText: _errors['companyName'],
                    counterText: '',
                  ),
                ),
                const SizedBox(height: 14),
                TextField(
                  controller: _years,
                  keyboardType: TextInputType.number,
                  inputFormatters: [
                    FilteringTextInputFormatter.digitsOnly,
                    LengthLimitingTextInputFormatter(2),
                  ],
                  textInputAction: TextInputAction.next,
                  decoration: InputDecoration(
                    labelText: 'En az deneyim (yıl)',
                    helperText: '0–40 arası',
                    errorText: _errors['minExperienceYears'],
                  ),
                ),
              ],
            ),
          ),
          Panel(
            title: 'Aranan yetkinlikler',
            description: 'Adayların CV’leri bu listeye göre puanlanır. En fazla 30 yetkinlik.',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_skills.isNotEmpty) ...[
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: [
                      for (final skill in _skills)
                        InputChip(
                          label: Text(skill),
                          onDeleted: () => _removeSkill(skill),
                          deleteButtonTooltipMessage: '$skill yetkinliğini kaldır',
                        ),
                    ],
                  ),
                  const SizedBox(height: 12),
                ],
                TextField(
                  controller: _skillDraft,
                  textInputAction: TextInputAction.done,
                  onSubmitted: (_) => _commitSkills(),
                  onChanged: (value) {
                    // Virgül yazınca o ana kadarki değer eklenir (web'deki gibi)
                    if (value.contains(',')) _commitSkills();
                    if (_skillError != null) setState(() => _skillError = null);
                  },
                  decoration: InputDecoration(
                    labelText: 'Yetkinlik ekle',
                    hintText: _skills.isEmpty ? 'Örn. Java, Spring Boot, PostgreSQL' : null,
                    helperText: 'Virgülle ayırabilir veya klavyeden onaylayabilirsin.',
                    helperMaxLines: 2,
                    errorText: _skillError ?? _errors['requiredSkills'],
                    errorMaxLines: 2,
                    suffixIcon: IconButton(
                      tooltip: 'Yetkinliği ekle',
                      onPressed: _commitSkills,
                      icon: const Icon(Icons.add),
                    ),
                  ),
                ),
              ],
            ),
          ),
          Panel(
            title: 'İlan metni',
            description:
                'Sorumluluklar, ekip ve beklentiler. Yapay zekâ adayları bu metne ve yetkinlik listesine göre '
                'değerlendirir.',
            child: TextField(
              controller: _description,
              maxLength: JobLimits.description,
              minLines: 6,
              maxLines: 14,
              keyboardType: TextInputType.multiline,
              textCapitalization: TextCapitalization.sentences,
              style: textTheme.bodyMedium,
              decoration: InputDecoration(
                labelText: 'İlan metni',
                alignLabelWithHint: true,
                errorText: _errors['description'],
                errorMaxLines: 2,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
