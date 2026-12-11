import 'package:flutter/material.dart';

/// Marka renkleri: web uygulamasıyla aynı mavi-beyaz palet (web/src/index.css `@theme`).
abstract final class AppColors {
  /// Lacivert metin ve koyu yüzeyler.
  static const ink = Color(0xFF0A1A44);
  static const inkSoft = Color(0xFF44527A);
  static const inkFaint = Color(0xFF7D89AA);

  /// Elektrik mavisi: eylemler ve veriler.
  static const brand = Color(0xFF1D4FF5);
  static const brandDeep = Color(0xFF0B2A8A);

  /// Gök mavisi: geçişler ve vurgular.
  static const sky = Color(0xFF2FA4FF);

  /// Açık mavi yüzeyler ve "eşleşen" işaretleri.
  static const ice = Color(0xFFE8F0FF);
  static const marker = Color(0xFFCFE1FF);

  /// Sayfa zemini, kart yüzeyi, ayırıcı çizgiler.
  static const paper = Color(0xFFF4F7FF);
  static const sheet = Color(0xFFFFFFFF);
  static const rule = Color(0xFFDBE3F4);

  static const danger = Color(0xFFC62E3A);
  static const success = Color(0xFF138A5B);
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
        foregroundColor: AppColors.brand,
        textStyle: textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w700),
      ),
    ),
    checkboxTheme: CheckboxThemeData(shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(5))),
    cardTheme: CardThemeData(
      color: AppColors.sheet,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(20),
        side: const BorderSide(color: AppColors.rule),
      ),
    ),
    snackBarTheme: const SnackBarThemeData(
      behavior: SnackBarBehavior.floating,
      backgroundColor: AppColors.ink,
    ),
  );
}
