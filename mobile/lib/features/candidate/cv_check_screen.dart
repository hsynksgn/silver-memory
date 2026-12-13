import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
import '../../core/models/candidate_models.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';

/// Başvurmadan önce CV kontrolü: seçilen PDF ilana göre değerlendirilir, uyum ve ATS raporu gösterilir.
///
/// Bölümler ve etiketler web'deki rapor (`CvCheckReport.tsx`) ile aynıdır: genel tablo → ilanın şartları → ATS
/// uygunluğu → yapılacaklar → mülakatta sorulabilecekler. Alttaki "Bu CV ile başvur" yalnızca kontrol edilen
/// dosyayla başvurur ve oluşan başvuruyla ekranı kapatır (`Navigator.pop<Application>`); ilan ekranı kendini
/// bu başvuruyla yeniler.
class CvCheckScreen extends StatefulWidget {
  const CvCheckScreen({super.key, required this.job, required this.file});

  final Job job;

  /// Kontrol edilen ve başvuruda gönderilecek dosya.
  final PdfFile file;

  @override
  State<CvCheckScreen> createState() => _CvCheckScreenState();
}

class _CvCheckScreenState extends State<CvCheckScreen> {
  late Future<CvCheckReport> _future;
  bool _applying = false;
  String? _applyError;

  @override
  void initState() {
    super.initState();
    _future = _load();
  }

  Future<CvCheckReport> _load() => context.read<ApiClient>().checkCv(widget.job.id, widget.file);

  void _reload() => setState(() => _future = _load());

  Future<void> _apply() async {
    setState(() {
      _applying = true;
      _applyError = null;
    });
    final navigator = Navigator.of(context);
    try {
      final application = await context.read<ApiClient>().apply(widget.job.id, widget.file);
      if (!mounted) return;
      navigator.pop<Application>(application);
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _applyError = ApiException.from(error).message;
        _applying = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<CvCheckReport>(
      future: _future,
      builder: (context, snapshot) {
        final report = snapshot.connectionState == ConnectionState.done ? snapshot.data : null;
        return PageFrame(
          title: 'CV kontrolü',
          eyebrow: widget.job.title,
          subtitle: widget.file.name,
          showBack: true,
          heroExtra: report == null ? null : _HeroScores(report),
          bottomBar: report == null ? null : _applyBar(),
          children: [
            if (report != null)
              ..._sections(report)
            else if (snapshot.hasError && snapshot.connectionState == ConnectionState.done)
              Panel(
                child: ErrorView(error: snapshot.error!, onRetry: _reload),
              )
            else
              const Panel(
                description: 'Yapay zekâ CV’ni ilanla karşılaştırıyor; bu bir dakikayı bulabilir.',
                child: LoadingView(label: 'CV kontrol ediliyor'),
              ),
          ],
        );
      },
    );
  }

  Widget _applyBar() => Column(
    mainAxisSize: MainAxisSize.min,
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      if (_applyError != null) ...[MessageBanner(_applyError!), const SizedBox(height: 10)],
      FilledButton(
        onPressed: _applying ? null : _apply,
        child: Text(_applying ? 'Gönderiliyor' : 'Bu CV ile başvur'),
      ),
    ],
  );

  List<Widget> _sections(CvCheckReport report) => [
    _Overview(report),
    if (report.requirements.isNotEmpty) _Requirements(report.requirements),
    _AtsSection(report.ats),
    if (report.improvements.isNotEmpty) _Improvements(report.improvements),
    if (report.interviewQuestions.isNotEmpty)
      Panel(
        title: 'Mülakatta sorulabilecekler',
        description: 'CV’ne ve ilana dair; cevaplarını önceden düşünmek işine yarar.',
        child: BulletList(report.interviewQuestions, icon: Icons.help_outline),
      ),
  ];
}

/// Bant üstünde uyum ve ATS puanları; dar ekranda alt alta kayar.
class _HeroScores extends StatelessWidget {
  const _HeroScores(this.report);

  final CvCheckReport report;

  @override
  Widget build(BuildContext context) {
    Widget ring(String name, int value) => Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        ScoreRing(score: value, size: 84, onDark: true, label: '$name puanı'),
        const SizedBox(height: 6),
        ExcludeSemantics(
          child: Text(
            name,
            style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700),
          ),
        ),
      ],
    );
    return Wrap(
      spacing: 20,
      runSpacing: 12,
      children: [ring('Uyum', report.matchScore), ring('ATS', report.ats.score)],
    );
  }
}

/// Küçük bölüm başlığı (panel içindeki alt başlıklar).
class _Subheading extends StatelessWidget {
  const _Subheading(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Semantics(
    header: true,
    child: Text(
      text,
      style: const TextStyle(color: AppColors.inkSoft, fontWeight: FontWeight.w700, fontSize: 14),
    ),
  );
}

/// Genel tablo: hüküm, özet ve uyum puanının dört kategorisi.
class _Overview extends StatelessWidget {
  const _Overview(this.report);

  final CvCheckReport report;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Panel(
      title: 'Genel tablo',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(report.verdict, style: textTheme.titleLarge?.copyWith(height: 1.3)),
          if (report.summary.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(
              report.summary,
              style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft, height: 1.5),
            ),
          ],
          for (final item in report.scoreBreakdown) ...[const SizedBox(height: 16), _BreakdownRow(item)],
        ],
      ),
    );
  }
}

class _BreakdownRow extends StatelessWidget {
  const _BreakdownRow(this.item);

  final ScoreItem item;

  @override
  Widget build(BuildContext context) {
    final score = item.score.clamp(0, 100);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          container: true,
          label: '${item.category.label}: 100 üzerinden $score',
          excludeSemantics: true,
          child: Row(
            children: [
              Expanded(
                child: Text(item.category.label, style: const TextStyle(fontWeight: FontWeight.w700)),
              ),
              const SizedBox(width: 8),
              Text(
                '$score',
                style: const TextStyle(
                  color: AppColors.brandDeep,
                  fontWeight: FontWeight.w700,
                  fontFeatures: [FontFeature.tabularFigures()],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 6),
        ClipRRect(
          borderRadius: BorderRadius.circular(99),
          child: LinearProgressIndicator(
            value: score / 100,
            minHeight: 8,
            backgroundColor: AppColors.ice,
            color: AppColors.brand,
            semanticsLabel: '',
          ),
        ),
        if (item.comment.isNotEmpty) ...[
          const SizedBox(height: 6),
          Text(item.comment, style: const TextStyle(color: AppColors.inkSoft, fontSize: 13)),
        ],
      ],
    );
  }
}

/// Şart durumu rozeti: simge + metin (renk yalnızca destek).
class _StatusTag extends StatelessWidget {
  const _StatusTag(this.status);

  final RequirementStatus status;

  @override
  Widget build(BuildContext context) {
    final (icon, background, foreground) = switch (status) {
      RequirementStatus.met => (Icons.check_rounded, AppColors.successSoft, AppColors.successDeep),
      RequirementStatus.partial => (Icons.contrast_rounded, AppColors.warningSoft, AppColors.warning),
      RequirementStatus.missing => (Icons.close_rounded, AppColors.dangerSoft, AppColors.danger),
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(99),
        border: Border.all(color: foreground.withValues(alpha: 0.3)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 14, color: foreground),
          const SizedBox(width: 4),
          Flexible(
            child: Text(
              status.label,
              style: TextStyle(color: foreground, fontSize: 12, fontWeight: FontWeight.w700),
            ),
          ),
        ],
      ),
    );
  }
}

/// İlanın şartları: her şart alt alta bir blok (durum, şart ve önemi, CV'deki karşılığı).
class _Requirements extends StatelessWidget {
  const _Requirements(this.items);

  final List<RequirementCheck> items;

  @override
  Widget build(BuildContext context) {
    int count(RequirementStatus status) => items.where((item) => item.status == status).length;
    return Panel(
      title: 'İlanın şartları',
      description:
          '${items.length} şarttan ${count(RequirementStatus.met)} tanesi karşılanıyor, '
          '${count(RequirementStatus.partial)} tanesi kısmen, ${count(RequirementStatus.missing)} tanesi eksik.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (var i = 0; i < items.length; i++) ...[
            if (i > 0) const Divider(height: 28, color: AppColors.rule),
            _RequirementRow(items[i]),
          ],
        ],
      ),
    );
  }
}

class _RequirementRow extends StatelessWidget {
  const _RequirementRow(this.item);

  final RequirementCheck item;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        _StatusTag(item.status),
        const SizedBox(height: 8),
        Text(item.requirement, style: const TextStyle(fontWeight: FontWeight.w700, height: 1.35)),
        const SizedBox(height: 2),
        Text(
          item.importance.label,
          style: const TextStyle(color: AppColors.brandDeep, fontSize: 12, fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 8),
        if (item.evidence.isNotEmpty)
          Semantics(
            container: true,
            label: 'CV’den alıntı: ${item.evidence}',
            excludeSemantics: true,
            child: Container(
              padding: const EdgeInsets.only(left: 10),
              decoration: BoxDecoration(
                border: Border(left: BorderSide(color: AppColors.brand.withValues(alpha: 0.4), width: 2)),
              ),
              child: Text('“${item.evidence}”', style: const TextStyle(height: 1.45)),
            ),
          ),
        if (item.note.isNotEmpty)
          Padding(
            padding: EdgeInsets.only(top: item.evidence.isNotEmpty ? 6 : 0),
            child: Text(item.note, style: const TextStyle(color: AppColors.inkSoft, height: 1.45)),
          ),
        if (item.evidence.isEmpty && item.note.isEmpty)
          Text(
            item.status == RequirementStatus.missing ? 'CV’de karşılığı yok.' : '—',
            style: const TextStyle(color: AppColors.inkFaint),
          ),
      ],
    );
  }
}

/// ATS bölümü: anahtar kelimeler (sunucuda birebir aranır), biçim kontrolleri, içerik sorunları ve formül.
class _AtsSection extends StatelessWidget {
  const _AtsSection(this.ats);

  final Ats ats;

  @override
  Widget build(BuildContext context) {
    // Geçmeyen kontroller önce: adayın düzeltmesi gerekenler üstte (List.sort kararlı değil; gruplar sırayı korur)
    final checks = [
      ...ats.checks.where((check) => !check.passed),
      ...ats.checks.where((check) => check.passed),
    ];
    return Panel(
      title: 'ATS uygunluğu',
      description:
          'İşe alım yazılımları (ATS) CV’ni önce metin olarak okur ve ilandaki anahtar kelimeleri arar.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Wrap(
            spacing: 8,
            runSpacing: 4,
            alignment: WrapAlignment.spaceBetween,
            children: [
              const _Subheading('Anahtar kelimeler'),
              Text(
                'Kapsam: %${ats.keywordCoverage}',
                style: const TextStyle(color: AppColors.brandDeep, fontWeight: FontWeight.w700, fontSize: 14),
              ),
            ],
          ),
          const SizedBox(height: 10),
          if (ats.keywords.isEmpty)
            const Text('İlanda anahtar kelime bulunamadı.', style: TextStyle(color: AppColors.inkFaint))
          else
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [for (final keyword in ats.keywords) _KeywordChip(keyword)],
            ),
          const SizedBox(height: 10),
          const Text(
            'Sarı: CV’nde birebir geçiyor. Çerçeveli: CV’nde geçmiyor; gerçekten biliyorsan aynı ifadeyle ekle.',
            style: TextStyle(color: AppColors.inkSoft, fontSize: 12),
          ),
          const SizedBox(height: 22),
          const _Subheading('Biçim kontrolleri'),
          for (final check in checks) ...[const SizedBox(height: 12), _CheckRow(check)],
          if (ats.contentIssues.isNotEmpty) ...[
            const SizedBox(height: 22),
            const _Subheading('İçerik sorunları'),
            for (final item in ats.contentIssues) ...[const SizedBox(height: 10), _ContentIssueTile(item)],
          ],
          const Divider(height: 32, color: AppColors.rule),
          const Text(
            'Nasıl hesaplandı: anahtar kelime kapsamı %60, biçim kontrolleri %40.',
            style: TextStyle(color: AppColors.brandDeep, fontSize: 12),
          ),
        ],
      ),
    );
  }
}

/// Anahtar kelime hapı: CV'de bulunan sarı `marker` (eşleşen içerik), bulunmayan gök mavisi çerçeveli.
class _KeywordChip extends StatelessWidget {
  const _KeywordChip(this.keyword);

  final KeywordMatch keyword;

  @override
  Widget build(BuildContext context) {
    final required = keyword.importance == RequirementImportance.required;
    final color = keyword.found ? AppColors.markerInk : AppColors.brandDeep;
    return Semantics(
      container: true,
      label: '${keyword.term}${required ? ' (zorunlu)' : ''}: ${keyword.found ? 'CV’de var' : 'CV’de yok'}',
      excludeSemantics: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        decoration: BoxDecoration(
          color: keyword.found ? AppColors.marker : AppColors.sheet,
          borderRadius: BorderRadius.circular(999),
          border: keyword.found ? null : Border.all(color: AppColors.sky, width: 1.2),
        ),
        child: Text.rich(
          TextSpan(
            children: [
              WidgetSpan(
                alignment: PlaceholderAlignment.middle,
                child: Icon(
                  keyword.found ? Icons.check_rounded : Icons.close_rounded,
                  size: 14,
                  color: color,
                ),
              ),
              TextSpan(text: ' ${keyword.term}'),
              if (required) const TextSpan(text: ' · zorunlu', style: TextStyle(fontSize: 11)),
            ],
          ),
          style: TextStyle(color: color, fontSize: 13, fontWeight: FontWeight.w600),
        ),
      ),
    );
  }
}

class _CheckRow extends StatelessWidget {
  const _CheckRow(this.check);

  final AtsCheck check;

  @override
  Widget build(BuildContext context) {
    final color = check.passed ? AppColors.successDeep : AppColors.danger;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: 22,
          height: 22,
          margin: const EdgeInsets.only(top: 1),
          decoration: BoxDecoration(
            color: check.passed ? AppColors.successSoft : AppColors.dangerSoft,
            shape: BoxShape.circle,
          ),
          child: ExcludeSemantics(
            child: Icon(
              check.passed ? Icons.check_rounded : Icons.priority_high_rounded,
              size: 14,
              color: color,
            ),
          ),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Wrap(
                spacing: 8,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  Text(check.label, style: const TextStyle(fontWeight: FontWeight.w700)),
                  Text(
                    check.passed ? 'Uygun' : 'Düzeltilmeli',
                    style: TextStyle(color: color, fontSize: 12, fontWeight: FontWeight.w700),
                  ),
                ],
              ),
              if (check.detail.isNotEmpty) ...[
                const SizedBox(height: 2),
                Text(check.detail, style: const TextStyle(color: AppColors.inkSoft, fontSize: 13)),
              ],
            ],
          ),
        ),
      ],
    );
  }
}

class _ContentIssueTile extends StatelessWidget {
  const _ContentIssueTile(this.item);

  final ContentIssue item;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(color: AppColors.ice, borderRadius: BorderRadius.circular(12)),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(item.issue, style: const TextStyle(fontWeight: FontWeight.w700)),
          if (item.suggestion.isNotEmpty) ...[
            const SizedBox(height: 4),
            Text.rich(
              TextSpan(
                children: [
                  const TextSpan(
                    text: 'Çözüm: ',
                    style: TextStyle(color: AppColors.ink, fontWeight: FontWeight.w700),
                  ),
                  TextSpan(text: item.suggestion),
                ],
              ),
              style: const TextStyle(color: AppColors.inkSoft, fontSize: 13),
            ),
          ],
        ],
      ),
    );
  }
}

/// Yapılacaklar: öncelik sırasıyla. CV'den alıntı (`before`) varsa önce/sonra, yoksa yalnızca öneri.
class _Improvements extends StatelessWidget {
  const _Improvements(this.items);

  final List<Improvement> items;

  @override
  Widget build(BuildContext context) {
    // Enum sırası yüksekten düşüğe; öncelik grupları aynı öncelikte modelin sırasını korur
    final ordered = [
      for (final priority in ImprovementPriority.values) ...items.where((item) => item.priority == priority),
    ];
    return Panel(
      title: 'Yapılacaklar',
      description:
          'Önerilerdeki [%X] gibi yer tutucuları kendi gerçek rakamlarınla doldur; olmayan deneyimi ekleme.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (var i = 0; i < ordered.length; i++) ...[
            if (i > 0) const SizedBox(height: 14),
            _ImprovementCard(ordered[i]),
          ],
        ],
      ),
    );
  }
}

class _ImprovementCard extends StatelessWidget {
  const _ImprovementCard(this.item);

  final Improvement item;

  @override
  Widget build(BuildContext context) {
    final (background, foreground, border) = switch (item.priority) {
      ImprovementPriority.high => (AppColors.brand, Colors.white, null),
      ImprovementPriority.medium => (AppColors.ice, AppColors.brandDeep, null),
      ImprovementPriority.low => (AppColors.sheet, AppColors.inkSoft, Border.all(color: AppColors.rule)),
    };
    final textTheme = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppColors.rule),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Wrap(
            spacing: 10,
            runSpacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Semantics(
                container: true,
                label: 'Öncelik: ${item.priority.label}',
                excludeSemantics: true,
                child: Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
                  decoration: BoxDecoration(
                    color: background,
                    borderRadius: BorderRadius.circular(99),
                    border: border,
                  ),
                  child: Text(
                    item.priority.label,
                    style: TextStyle(color: foreground, fontSize: 12, fontWeight: FontWeight.w700),
                  ),
                ),
              ),
              Text(item.title, style: textTheme.titleMedium?.copyWith(fontFamily: AppFonts.display)),
            ],
          ),
          if (item.detail.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(item.detail, style: const TextStyle(color: AppColors.inkSoft, fontSize: 13, height: 1.45)),
          ],
          if (item.before.isNotEmpty) ...[
            const SizedBox(height: 10),
            _Quote(
              label: 'Önce:',
              text: item.before,
              background: AppColors.paper,
              labelColor: AppColors.inkSoft,
            ),
          ],
          // Backend boş after kabul etmez; yine de boş öneri kutusu gösterilmez
          if (item.after.trim().isNotEmpty) ...[
            const SizedBox(height: 10),
            _Quote(
              label: item.before.isNotEmpty ? 'Sonra:' : 'Öneri:',
              text: item.after,
              background: AppColors.ice,
              labelColor: AppColors.brandDeep,
            ),
          ],
        ],
      ),
    );
  }
}

class _Quote extends StatelessWidget {
  const _Quote({required this.label, required this.text, required this.background, required this.labelColor});

  final String label;
  final String text;
  final Color background;
  final Color labelColor;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(color: background, borderRadius: BorderRadius.circular(12)),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: TextStyle(color: labelColor, fontSize: 12, fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 4),
          Text(text, style: const TextStyle(fontSize: 13, height: 1.45)),
        ],
      ),
    );
  }
}
