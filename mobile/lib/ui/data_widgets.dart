import 'dart:math';

import 'package:flutter/material.dart';

import '../core/api/api_exception.dart';
import '../core/models/candidate_models.dart';
import 'theme.dart';
import 'widgets.dart';

/// Veri gösteren ortak bileşenler: puan halkası, durum rozeti, yetkinlik etiketleri, yükleniyor/hata/boş durumları.
/// Aday (6b) ve İK (6c) ekranları birlikte kullanır.

const _months = [
  'Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', //
  'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık',
];

/// "10 Aralık 2026". intl'in tarih verisini yüklemeden Türkçe ay adı (tek biçim yetiyor).
String formatDate(DateTime? date) =>
    date == null ? '' : '${date.day} ${_months[date.month - 1]} ${date.year}';

/// Uygulamanın imza öğesi (web'deki ScoreRing ile aynı): 0–100 puanı mavi bir halka ve ortada sayı olarak gösterir.
/// Puan yoksa (analiz sürüyor) halka boş, ortada tire.
class ScoreRing extends StatelessWidget {
  const ScoreRing({super.key, required this.score, this.size = 64, this.onDark = false, this.label});

  final int? score;
  final double size;

  /// Azur bant üzerinde: halka beyaz bir diskin içinde durur (bandın açık ucunda da okunsun diye).
  final bool onDark;

  /// Ekran okuyucu için ad (ör. "Uyum puanı").
  final String? label;

  @override
  Widget build(BuildContext context) {
    final value = score?.clamp(0, 100);
    return Semantics(
      label: '${label ?? 'Puan'}: ${value == null ? 'henüz yok' : '100 üzerinden $value'}',
      excludeSemantics: true,
      child: Container(
        width: size,
        height: size,
        padding: onDark ? EdgeInsets.all(size * 0.08) : EdgeInsets.zero,
        decoration: onDark
            ? BoxDecoration(
                color: Colors.white,
                shape: BoxShape.circle,
                border: Border.all(color: Colors.white.withValues(alpha: 0.35), width: 4),
                boxShadow: [
                  BoxShadow(
                    color: const Color(0xFF0A3C96).withValues(alpha: 0.35),
                    blurRadius: 24,
                    offset: const Offset(0, 10),
                  ),
                ],
              )
            : null,
        child: CustomPaint(
          painter: _RingPainter(fraction: (value ?? 0) / 100),
          child: Center(
            child: Text(
              value == null ? '–' : '$value',
              style: TextStyle(
                color: AppColors.ink,
                fontWeight: FontWeight.w800,
                fontSize: size * (onDark ? 0.27 : 0.32),
                fontFeatures: const [FontFeature.tabularFigures()],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _RingPainter extends CustomPainter {
  const _RingPainter({required this.fraction});

  final double fraction;

  @override
  void paint(Canvas canvas, Size size) {
    final stroke = size.width * 0.1;
    final rect = (Offset.zero & size).deflate(stroke / 2);
    final track = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = stroke
      ..color = AppColors.ice;
    canvas.drawArc(rect, 0, 2 * pi, false, track);
    if (fraction <= 0) return;
    final arc = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = stroke
      ..strokeCap = StrokeCap.round
      ..shader = const SweepGradient(
        colors: [AppColors.sky, AppColors.brand, AppColors.sky],
        transform: GradientRotation(-pi / 2),
      ).createShader(rect);
    canvas.drawArc(rect, -pi / 2, 2 * pi * fraction, false, arc);
  }

  @override
  bool shouldRepaint(_RingPainter old) => old.fraction != fraction;
}

/// Başvuru durum rozeti. Renk yanında metin de vardır: durum yalnızca renkle anlatılmaz.
class StatusChip extends StatelessWidget {
  const StatusChip(this.status, {super.key});

  final ApplicationStatus status;

  @override
  Widget build(BuildContext context) {
    final (background, foreground) = switch (status) {
      ApplicationStatus.processing => (AppColors.ice, AppColors.brandDeep),
      ApplicationStatus.analyzed => (AppColors.sheet, AppColors.brandDeep),
      ApplicationStatus.failed => (AppColors.dangerSoft, AppColors.danger),
      // Yeşil zeminde küçük metin: koyu yeşil (4.5:1 üstü)
      ApplicationStatus.shortlisted => (AppColors.successSoft, AppColors.successDeep),
      ApplicationStatus.rejected => (AppColors.paper, AppColors.inkSoft),
      ApplicationStatus.withdrawn => (AppColors.paper, AppColors.inkFaint),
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
          if (status == ApplicationStatus.processing) ...[
            SizedBox.square(
              dimension: 10,
              child: CircularProgressIndicator(strokeWidth: 1.6, color: foreground),
            ),
            const SizedBox(width: 6),
          ],
          // Büyük yazı ayarında dar ekranda taşmasın: sığmazsa "…" ile kısalır, tam metin ekran okuyucuda
          Flexible(
            child: Text(
              status.label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(color: foreground, fontSize: 12, fontWeight: FontWeight.w700),
            ),
          ),
        ],
      ),
    );
  }
}

/// Yetkinlik etiketleri. [marked]: eşleşen içerik (sarı fosforlu `marker`); eksikler gök mavisi çerçeveli.
class SkillChips extends StatelessWidget {
  const SkillChips(this.skills, {super.key, this.marked = false, this.missing = false});

  final List<String> skills;
  final bool marked;
  final bool missing;

  @override
  Widget build(BuildContext context) {
    return Wrap(
      spacing: 6,
      runSpacing: 6,
      children: [
        for (final skill in skills)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
            decoration: BoxDecoration(
              color: marked ? AppColors.marker : (missing ? AppColors.sheet : AppColors.ice),
              borderRadius: BorderRadius.circular(999),
              // Eksik yetkinlik: içi boş, gök mavisi çerçeveli hap (web'deki kesik çizgili hap)
              border: missing ? Border.all(color: AppColors.sky, width: 1.2) : null,
            ),
            child: Text(
              skill,
              style: TextStyle(
                color: marked ? AppColors.markerInk : (missing ? AppColors.brandDeep : AppColors.ink),
                fontSize: 13,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
      ],
    );
  }
}

/// Madde listesi (güçlü yönler, geri bildirim noktaları).
class BulletList extends StatelessWidget {
  const BulletList(this.items, {super.key, this.icon = Icons.check_rounded, this.color = AppColors.brand});

  final List<String> items;
  final IconData icon;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final item in items)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Padding(
                  padding: const EdgeInsets.only(top: 2),
                  child: Icon(icon, size: 18, color: color),
                ),
                const SizedBox(width: 8),
                Expanded(child: Text(item)),
              ],
            ),
          ),
      ],
    );
  }
}

/// Yükleniyor göstergesi (ekran okuyucuya ne yüklendiğini söyler).
class LoadingView extends StatelessWidget {
  const LoadingView({super.key, this.label = 'Yükleniyor'});

  final String label;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 40),
      child: Center(
        child: Semantics(label: label, child: const CircularProgressIndicator()),
      ),
    );
  }
}

/// Yükleme hatası ve "Tekrar dene".
class ErrorView extends StatelessWidget {
  const ErrorView({super.key, required this.error, required this.onRetry});

  final Object error;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          MessageBanner(ApiException.from(error).message),
          const SizedBox(height: 12),
          Align(
            alignment: Alignment.centerLeft,
            child: OutlinedButton.icon(
              onPressed: onRetry,
              icon: const Icon(Icons.refresh),
              label: const Text('Tekrar dene'),
            ),
          ),
        ],
      ),
    );
  }
}

/// Boş durum: ne olduğunu ve ne yapılabileceğini söyler.
class EmptyView extends StatelessWidget {
  const EmptyView({super.key, required this.icon, required this.title, required this.message, this.action});

  final IconData icon;
  final String title;
  final String message;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 24),
      child: Column(
        children: [
          Container(
            width: 56,
            height: 56,
            decoration: const BoxDecoration(color: AppColors.ice, shape: BoxShape.circle),
            child: Icon(icon, color: AppColors.brand),
          ),
          const SizedBox(height: 14),
          Text(title, style: textTheme.titleMedium, textAlign: TextAlign.center),
          const SizedBox(height: 6),
          Text(
            message,
            textAlign: TextAlign.center,
            style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft),
          ),
          if (action != null) ...[const SizedBox(height: 16), action!],
        ],
      ),
    );
  }
}
