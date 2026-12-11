import 'package:flutter/material.dart';

import '../../ui/theme.dart';
import '../../ui/widgets.dart';

/// Giriş ve kayıt ekranlarının ortak düzeni: üstte marka bandı ve ürünün ne yaptığını anlatan cümle,
/// altta bandın üstüne binen beyaz form yaprağı.
class AuthScaffold extends StatelessWidget {
  const AuthScaffold({
    super.key,
    required this.title,
    required this.subtitle,
    required this.form,
    this.showBack = false,
  });

  final String title;
  final Widget subtitle;
  final Widget form;
  final bool showBack;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Scaffold(
      // Zemin yaprakla aynı renk: kısa formlarda yaprağın altında koyu boşluk kalmaz
      backgroundColor: AppColors.paper,
      body: SingleChildScrollView(
        child: ConstrainedBox(
          constraints: BoxConstraints(minHeight: MediaQuery.sizeOf(context).height),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              HeroBand(
                curved: false,
                padding: EdgeInsets.fromLTRB(24, MediaQuery.paddingOf(context).top + 16, 24, 56),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        if (showBack)
                          IconButton(
                            onPressed: () => Navigator.of(context).maybePop(),
                            icon: const Icon(Icons.arrow_back, color: Colors.white),
                            tooltip: 'Geri',
                          ),
                        const Logo(),
                      ],
                    ),
                    const SizedBox(height: 28),
                    Text(
                      'CV’ni ilana göre okuyan, seni mülakata hazırlayan asistan.',
                      style: textTheme.headlineMedium?.copyWith(color: Colors.white, height: 1.12),
                    ),
                    const SizedBox(height: 12),
                    Text(
                      'Eşleşen yetkinliklerin işaretlenir, eksiklerin için 4 haftalık plan çıkar, aynı ilan için '
                      'canlı teknik mülakat pratiği yaparsın.',
                      style: textTheme.bodyMedium?.copyWith(
                        color: Colors.white.withValues(alpha: 0.78),
                        height: 1.45,
                      ),
                    ),
                  ],
                ),
              ),
              // Beyaz yaprak bandın üstüne biner: form sayfanın odağı olur
              Transform.translate(
                offset: const Offset(0, -28),
                child: Container(
                  decoration: const BoxDecoration(
                    color: AppColors.paper,
                    borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
                  ),
                  padding: const EdgeInsets.fromLTRB(24, 28, 24, 32),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(title, style: textTheme.headlineMedium),
                      const SizedBox(height: 6),
                      DefaultTextStyle.merge(
                        style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft),
                        child: subtitle,
                      ),
                      const SizedBox(height: 24),
                      form,
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
