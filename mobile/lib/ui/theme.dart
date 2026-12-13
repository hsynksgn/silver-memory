import 'package:flutter/material.dart';

/// Marka renkleri: web uygulamasıyla aynı "canlı azur" palet (web/src/index.css `@theme`).
abstract final class AppColors {
  /// Yumuşak lacivert metin.
  static const ink = Color(0xFF13294B);
  static const inkSoft = Color(0xFF4A6185);
  static const inkFaint = Color(0xFF5D7091);

  /// Azur: eylemler ve veriler (beyaz zeminde küçük metinde de 4.5:1).
  static const brand = Color(0xFF1A73E8);
  static const brandDeep = Color(0xFF0F5BC4);

  /// Gök mavisi: geçişler ve vurgular.
  static const sky = Color(0xFF4FB3FF);

  /// Açık mavi yüzeyler.
  static const ice = Color(0xFFE6F2FF);

  /// Fosforlu kalem: yalnızca "eşleşen" içerik (CV'de bulunan yetkinlik) zemini ve üstündeki metin.
  static const marker = Color(0xFFFFF1A8);
  static const markerInk = Color(0xFF5C4500);

  /// Sayfa zemini, kart yüzeyi, ayırıcı çizgiler.
  static const paper = Color(0xFFF2F8FF);
  static const sheet = Color(0xFFFFFFFF);
  static const rule = Color(0xFFE1ECFA);

  static const danger = Color(0xFFC62E3A);

  /// Hata yumuşak zemini; üstünde [danger] metni 4.8:1.
  static const dangerSoft = Color(0xFFFDECEE);
  static const success = Color(0xFF138A5B);

  /// Başarı yumuşak zemini ve üstündeki metin rengi: [success] bu zeminde 3.9:1'de kalıyor, [successDeep] 5.1:1
  /// (web `success-deep`).
  static const successSoft = Color(0xFFE1F5EC);
  static const successDeep = Color(0xFF0F7352);

  /// "Kısmen" durumu: uyarı metni ve zemini (4.7:1). Sarı `marker` yalnızca eşleşen içerik içindir, burada kullanılmaz.
  static const warning = Color(0xFFB45309);
  static const warningSoft = Color(0xFFFFF8D6);
}

/// Gömülü yazı tiplerinin pubspec'teki aile adları.
abstract final class AppFonts {
  static const display = 'BricolageGrotesque';
  static const body = 'PublicSans';
}

/// Uygulama teması (Material 3).
///
/// Başlıklar Bricolage Grotesque, metin Public Sans (web ile aynı). İkisi de uygulamaya gömülüdür
/// (`assets/fonts`, pubspec `fonts`).
ThemeData buildTheme() {
  final scheme = ColorScheme.fromSeed(
    seedColor: AppColors.brand,
    primary: AppColors.brand,
    onPrimary: Colors.white,
    secondary: AppColors.sky,
    surface: AppColors.sheet,
    onSurface: AppColors.ink,
    error: AppColors.danger,
  );
  final base = ThemeData(
    useMaterial3: true,
    colorScheme: scheme,
    scaffoldBackgroundColor: AppColors.paper,
    fontFamily: AppFonts.body,
  );
  var textTheme = base.textTheme.apply(bodyColor: AppColors.ink, displayColor: AppColors.ink);
  TextStyle? display(TextStyle? style) => style?.copyWith(fontFamily: AppFonts.display);
  textTheme = textTheme.copyWith(
    displayLarge: display(textTheme.displayLarge),
    displayMedium: display(textTheme.displayMedium),
    displaySmall: display(textTheme.displaySmall),
    headlineLarge: display(textTheme.headlineLarge),
    headlineMedium: display(textTheme.headlineMedium),
    headlineSmall: display(textTheme.headlineSmall),
    titleLarge: display(textTheme.titleLarge),
  );
  // Başlıklar kalın ve sıkı: web'deki display başlıklarıyla aynı his
  textTheme = textTheme.copyWith(
    displaySmall: textTheme.displaySmall?.copyWith(
      fontWeight: FontWeight.w700,
      height: 1.08,
      letterSpacing: -0.8,
    ),
    headlineMedium: textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.w700, letterSpacing: -0.5),
    headlineSmall: textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700, letterSpacing: -0.3),
    titleLarge: textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700),
    titleMedium: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w600),
  );

  final fieldRadius = BorderRadius.circular(14);
  return base.copyWith(
    textTheme: textTheme,
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: AppColors.sheet,
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 16),
      border: OutlineInputBorder(
        borderRadius: fieldRadius,
        borderSide: const BorderSide(color: AppColors.rule),
      ),
      enabledBorder: OutlineInputBorder(
        borderRadius: fieldRadius,
        borderSide: const BorderSide(color: AppColors.rule),
      ),
      focusedBorder: OutlineInputBorder(
        borderRadius: fieldRadius,
        borderSide: const BorderSide(color: AppColors.brand, width: 2),
      ),
      errorBorder: OutlineInputBorder(
        borderRadius: fieldRadius,
        borderSide: const BorderSide(color: AppColors.danger),
      ),
      focusedErrorBorder: OutlineInputBorder(
        borderRadius: fieldRadius,
        borderSide: const BorderSide(color: AppColors.danger, width: 2),
      ),
      labelStyle: const TextStyle(color: AppColors.inkSoft),
      helperMaxLines: 2,
      errorMaxLines: 3,
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(54),
        backgroundColor: AppColors.brand,
        foregroundColor: Colors.white,
        textStyle: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        minimumSize: const Size(0, 48),
        foregroundColor: AppColors.brandDeep,
        side: BorderSide(color: AppColors.brand.withValues(alpha: 0.3)),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      ),
    ),
    textButtonTheme: TextButtonThemeData(
      style: TextButton.styleFrom(
        // Açık zeminde azur küçük metin 4.2:1'de kalıyor; bağlantılar koyu azur (6:1)
        foregroundColor: AppColors.brandDeep,
        textStyle: textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w700),
      ),
    ),
    checkboxTheme: CheckboxThemeData(shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(5))),
    cardTheme: CardThemeData(
      color: AppColors.sheet,
      // Hafif mavi gölge: kartlar azur bandın ve açık zeminin üstünde yüzer
      elevation: 3,
      shadowColor: AppColors.brand.withValues(alpha: 0.22),
      surfaceTintColor: Colors.transparent,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(22),
        side: const BorderSide(color: AppColors.rule),
      ),
    ),
    snackBarTheme: const SnackBarThemeData(
      behavior: SnackBarBehavior.floating,
      backgroundColor: AppColors.ink,
    ),
  );
}
