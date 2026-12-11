import 'package:flutter/material.dart';

import '../features/home/home_shell.dart';
import 'theme.dart';
import 'widgets.dart';

/// Oturum açıkken her ekranın iskeleti: üstte koyu mavi bant (başlık, alt başlık, isteğe bağlı ek içerik), altta
/// bandın üstüne binen içerik. Sekme ekranlarında bantta marka çubuğu, açılan ekranlarda geri düğmesi bulunur.
/// [onRefresh] verilirse aşağı çekince yenilenir.
class PageFrame extends StatelessWidget {
  const PageFrame({
    super.key,
    required this.title,
    required this.children,
    this.subtitle,
    this.eyebrow,
    this.heroExtra,
    this.onRefresh,
    this.showBack = false,
    this.bottomBar,
  });

  final String title;
  final String? subtitle;

  /// Başlığın üstündeki kısa bağlam (ör. şirket adı).
  final String? eyebrow;

  /// Bandın altına eklenen içerik (ör. puan halkası).
  final Widget? heroExtra;
  final List<Widget> children;
  final Future<void> Function()? onRefresh;
  final bool showBack;

  /// Ekranın altına sabitlenen eylem alanı.
  final Widget? bottomBar;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    // Bant ve içerik tek sütunda: içerik yukarı kaydırılıp bandın üstüne biner. Ayrı liste öğeleri olsalardı
    // örtüşen şeride yapılan dokunuş (kartın üst kenarı) alttaki banda giderdi; sütunda son çocuk önce denenir.
    final list = ListView(
      padding: EdgeInsets.zero,
      physics: const AlwaysScrollableScrollPhysics(),
      children: [
        Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            HeroBand(
              padding: EdgeInsets.fromLTRB(20, MediaQuery.paddingOf(context).top + 10, 20, 60),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (showBack)
                    Align(
                      alignment: Alignment.centerLeft,
                      child: IconButton(
                        tooltip: 'Geri',
                        style: IconButton.styleFrom(
                          backgroundColor: Colors.white.withValues(alpha: 0.22),
                          foregroundColor: Colors.white,
                        ),
                        onPressed: () => Navigator.of(context).maybePop(),
                        icon: const Icon(Icons.arrow_back),
                      ),
                    )
                  else
                    const AppTopBar(),
                  const SizedBox(height: 22),
                  if (eyebrow != null)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 4),
                      child: Text(
                        eyebrow!,
                        style: textTheme.titleSmall?.copyWith(color: Colors.white.withValues(alpha: 0.92)),
                      ),
                    ),
                  Semantics(
                    header: true,
                    child: Text(title, style: textTheme.headlineMedium?.copyWith(color: Colors.white)),
                  ),
                  if (subtitle != null) ...[
                    const SizedBox(height: 6),
                    Text(
                      subtitle!,
                      style: textTheme.bodyMedium?.copyWith(
                        color: Colors.white.withValues(alpha: 0.92),
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                  if (heroExtra != null) ...[const SizedBox(height: 18), heroExtra!],
                ],
              ),
            ),
            Transform.translate(
              offset: const Offset(0, -36),
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    for (var i = 0; i < children.length; i++) ...[
                      if (i > 0) const SizedBox(height: 12),
                      children[i],
                    ],
                  ],
                ),
              ),
            ),
          ],
        ),
      ],
    );
    return Scaffold(
      backgroundColor: AppColors.paper,
      body: onRefresh == null ? list : RefreshIndicator(onRefresh: onRefresh!, child: list),
      bottomNavigationBar: bottomBar == null
          ? null
          : SafeArea(
              top: false,
              child: Container(
                padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
                decoration: const BoxDecoration(
                  color: AppColors.sheet,
                  border: Border(top: BorderSide(color: AppColors.rule)),
                ),
                child: bottomBar,
              ),
            ),
    );
  }
}
