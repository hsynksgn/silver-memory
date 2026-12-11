import 'dart:math';

import 'package:flutter/material.dart';

import '../core/sse/sse_client.dart';
import 'theme.dart';

/// Sayfaları açan koyu mavi bant: lacivertten elektrik mavisine degrade, üstünde ince nokta dokusu ve sağ üstte
/// gök mavisi bir parıltı. Web'deki `.hero-band` ile aynı görsel kimlik.
class HeroBand extends StatelessWidget {
  const HeroBand({super.key, required this.child, this.padding = const EdgeInsets.fromLTRB(24, 16, 24, 32)});

  final Widget child;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [AppColors.ink, AppColors.brandDeep, AppColors.brand],
          stops: [0, 0.55, 1],
        ),
      ),
      child: CustomPaint(
        painter: const _DotTexturePainter(),
        child: Padding(
          padding: padding,
          child: DefaultTextStyle.merge(
            style: const TextStyle(color: Colors.white),
            child: child,
          ),
        ),
      ),
    );
  }
}

class _DotTexturePainter extends CustomPainter {
  const _DotTexturePainter();

  @override
  void paint(Canvas canvas, Size size) {
    // Sağ üstte gök mavisi parıltı
    final glowCenter = Offset(size.width * 0.9, size.height * 0.05);
    final glowRadius = max(size.width, size.height) * 0.7;
    canvas.drawCircle(
      glowCenter,
      glowRadius,
      Paint()
        ..shader = RadialGradient(
          colors: [AppColors.sky.withValues(alpha: 0.45), AppColors.sky.withValues(alpha: 0)],
        ).createShader(Rect.fromCircle(center: glowCenter, radius: glowRadius)),
    );
    // Nokta dokusu: dekor değil, bandı düz bir renk alanından ayırır
    final dot = Paint()..color = Colors.white.withValues(alpha: 0.08);
    const spacing = 18.0;
    for (var y = spacing / 2; y < size.height; y += spacing) {
      for (var x = spacing / 2; x < size.width; x += spacing) {
        canvas.drawCircle(Offset(x, y), 1, dot);
      }
    }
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
      SseStatus.connecting || SseStatus.reconnecting => ('Bağlanıyor', AppColors.sky),
      SseStatus.closed => ('Çevrimdışı', Colors.white38),
    };
    return Semantics(
      label: 'Canlı bildirim: $label',
      excludeSemantics: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        decoration: BoxDecoration(
          color: Colors.white.withValues(alpha: 0.1),
          borderRadius: BorderRadius.circular(99),
          border: Border.all(color: Colors.white.withValues(alpha: 0.15)),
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
