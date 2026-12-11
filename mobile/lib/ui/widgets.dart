import 'dart:math';

import 'package:flutter/material.dart';

import '../core/sse/sse_client.dart';
import 'theme.dart';

/// Sayfaları açan azur bant: azurdan gök mavisine parlak degrade, sağda iki yumuşak ışık halkası ve kavisli alt
/// köşeler. Web'deki `.hero-band` + `.hero-curve` ile aynı görsel kimlik. Metin solda, rengin en koyu olduğu yerde.
class HeroBand extends StatelessWidget {
  const HeroBand({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.fromLTRB(24, 16, 24, 32),
    this.curved = true,
  });

  final Widget child;
  final EdgeInsetsGeometry padding;

  /// Alt köşeler kavisli mi. Üstüne kendi yuvarlak köşeli yaprağı binen ekranlarda (giriş) kapatılır; yoksa iki
  /// kavis çakışıp köşelerde çıkıntı bırakır.
  final bool curved;

  static const _curve = BorderRadius.vertical(bottom: Radius.circular(32));

  @override
  Widget build(BuildContext context) {
    final radius = curved ? _curve : BorderRadius.zero;
    return DecoratedBox(
      decoration: BoxDecoration(
        borderRadius: radius,
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          // Beyaz metnin geçtiği her yerde kontrast en az 4.5:1 (WCAG AA); açık ton yalnızca köşe ışığında
          colors: [Color(0xFF1257CC), Color(0xFF1667DC), Color(0xFF1A6FE2)],
          stops: [0, 0.5, 1],
        ),
      ),
      child: ClipRRect(
        borderRadius: radius,
        child: CustomPaint(
          painter: const _GlowPainter(),
          child: Padding(
            padding: padding,
            child: DefaultTextStyle.merge(
              style: const TextStyle(color: Colors.white),
              child: child,
            ),
          ),
        ),
      ),
    );
  }
}

/// Bandın sağındaki yumuşak ışık halkaları: düz bir renk alanını canlı ve derinlikli gösterir.
class _GlowPainter extends CustomPainter {
  const _GlowPainter();

  @override
  void paint(Canvas canvas, Size size) {
    // Sağ üst köşe ışığı: orada yalnızca kendi zemini olan rozet ve avatar var, metin yok
    final glow = Offset(size.width, 0);
    final glowRadius = min(size.width, size.height) * 0.7;
    canvas.drawCircle(
      glow,
      glowRadius,
      Paint()
        ..shader = RadialGradient(
          colors: [
            const Color(0xFF7FD0FF).withValues(alpha: 0.45),
            const Color(0xFF7FD0FF).withValues(alpha: 0),
          ],
        ).createShader(Rect.fromCircle(center: glow, radius: glowRadius)),
    );
    canvas.drawCircle(
      Offset(size.width * 0.9, size.height * 0.12),
      min(56, size.height * 0.25),
      Paint()..color = Colors.white.withValues(alpha: 0.12),
    );
    // Alt köşe halkası metnin altında, içerik kartlarının bindiği boşlukta kalır
    canvas.drawCircle(
      Offset(size.width * 1.02, size.height * 1.15),
      min(130, size.height * 0.5),
      Paint()..color = Colors.white.withValues(alpha: 0.12),
    );
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}

/// AI-Hire logosu: puan halkasını anımsatan yarım açık halka ve yazı.
class Logo extends StatelessWidget {
  const Logo({super.key, this.color = Colors.white, this.size = 26});

  final Color color;
  final double size;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: 'AI-Hire',
      excludeSemantics: true,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          CustomPaint(size: Size.square(size), painter: _LogoRingPainter(color)),
          const SizedBox(width: 10),
          Text(
            'AI-Hire',
            style: Theme.of(
              context,
            ).textTheme.titleLarge?.copyWith(color: color, fontWeight: FontWeight.w800, letterSpacing: -0.3),
          ),
        ],
      ),
    );
  }
}

class _LogoRingPainter extends CustomPainter {
  const _LogoRingPainter(this.color);

  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final stroke = size.width * 0.16;
    final rect = Offset.zero & size;
    final ring = rect.deflate(stroke / 2);
    canvas.drawArc(
      ring,
      0,
      2 * pi,
      false,
      Paint()
        ..style = PaintingStyle.stroke
        ..strokeWidth = stroke
        ..color = color.withValues(alpha: 0.25),
    );
    canvas.drawArc(
      ring,
      -pi / 2,
      2 * pi * 0.72,
      false,
      Paint()
        ..style = PaintingStyle.stroke
        ..strokeWidth = stroke
        ..strokeCap = StrokeCap.round
        ..shader = const SweepGradient(
          colors: [AppColors.sky, AppColors.brand, AppColors.sky],
        ).createShader(rect),
    );
  }

  @override
  bool shouldRepaint(covariant _LogoRingPainter oldDelegate) => oldDelegate.color != color;
}

/// Beyaz içerik paneli: başlık, isteğe bağlı açıklama ve içerik.
class Panel extends StatelessWidget {
  const Panel({super.key, this.title, this.description, required this.child, this.padding});

  final String? title;
  final String? description;
  final Widget child;
  final EdgeInsetsGeometry? padding;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Card(
      child: Padding(
        padding: padding ?? const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (title != null) Text(title!, style: textTheme.titleLarge),
            if (description != null) ...[
              const SizedBox(height: 4),
              Text(description!, style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft)),
            ],
            if (title != null || description != null) const SizedBox(height: 16),
            child,
          ],
        ),
      ),
    );
  }
}

/// Formun üstündeki hata/bilgi kutusu. Ekran okuyucu metni hemen okur.
class MessageBanner extends StatelessWidget {
  const MessageBanner(this.message, {super.key, this.isError = true});

  final String message;
  final bool isError;

  @override
  Widget build(BuildContext context) {
    final color = isError ? AppColors.danger : AppColors.brandDeep;
    return Semantics(
      liveRegion: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
        decoration: BoxDecoration(
          color: isError ? const Color(0xFFFDECEE) : AppColors.ice,
          borderRadius: BorderRadius.circular(14),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(isError ? Icons.error_outline : Icons.info_outline, color: color, size: 20),
            const SizedBox(width: 10),
            Expanded(
              child: Text(
                message,
                style: TextStyle(color: color, fontWeight: FontWeight.w600),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Canlı bildirim bağlantısının durumu: açıkken yeşil nabız, bağlanırken gök mavisi, kapalıyken soluk.
class LiveIndicator extends StatelessWidget {
  const LiveIndicator({super.key, required this.status});

  final SseStatus status;

  @override
  Widget build(BuildContext context) {
    final (label, color) = switch (status) {
      SseStatus.open => ('Canlı', const Color(0xFF34D399)),
      SseStatus.connecting || SseStatus.reconnecting => ('Bağlanıyor', Colors.white),
      SseStatus.closed => ('Çevrimdışı', Colors.white54),
    };
    return Semantics(
      label: 'Canlı bildirim: $label',
      excludeSemantics: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        decoration: BoxDecoration(
          // Köşe ışığının üstünde durduğu için zemin koyu mavi: beyaz yazı her durumda okunur
          color: AppColors.brandDeep.withValues(alpha: 0.75),
          borderRadius: BorderRadius.circular(99),
          border: Border.all(color: Colors.white.withValues(alpha: 0.35)),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 8,
              height: 8,
              decoration: BoxDecoration(color: color, shape: BoxShape.circle),
            ),
            const SizedBox(width: 6),
            Text(
              label,
              style: const TextStyle(color: Colors.white, fontSize: 12, fontWeight: FontWeight.w600),
            ),
          ],
        ),
      ),
    );
  }
}

/// Baş harfli yuvarlak avatar (degrade dolgulu).
class InitialsAvatar extends StatelessWidget {
  const InitialsAvatar({super.key, required this.initials, this.size = 36});

  final String initials;
  final double size;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      alignment: Alignment.center,
      decoration: const BoxDecoration(
        shape: BoxShape.circle,
        gradient: LinearGradient(colors: [AppColors.sky, AppColors.brand]),
      ),
      child: Text(
        initials,
        style: TextStyle(color: Colors.white, fontWeight: FontWeight.w800, fontSize: size * 0.36),
      ),
    );
  }
}
