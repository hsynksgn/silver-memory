import 'package:flutter/widgets.dart' show StringCharacters;

/// Kullanıcı rolleri (backend: `UserRole`).
enum UserRole {
  candidate('CANDIDATE'),
  recruiter('RECRUITER');

  const UserRole(this.json);

  /// JSON'daki adı.
  final String json;

  /// Bilinmeyen değer aday sayılır: yetkisi en dar rol, yanlış ekrana İK yetkisi açılmaz.
  static UserRole fromJson(Object? value) => value == 'RECRUITER' ? UserRole.recruiter : UserRole.candidate;
}

/// Kullanıcının dışarıya gösterilen bilgileri (backend: `UserResponse`; şifre hash'i vb. yok).
class User {
  const User({
    required this.id,
    required this.fullName,
    required this.email,
    required this.role,
    this.title,
    this.hasProfileCv = false,
    this.talentPoolConsent = false,
  });

  final int id;
  final String fullName;
  final String email;
  final UserRole role;
  final String? title;
  final bool hasProfileCv;
  final bool talentPoolConsent;

  /// Selamlamalarda kullanılan ilk ad ("Ayşe Kara" → "Ayşe").
  String get firstName => fullName.trim().split(RegExp(r'\s+')).first;

  /// Avatar için baş harfler (en fazla iki). `toUpperCase` kullanılmaz: Dart Türkçe "i"yi "İ" değil "I" yapar;
  /// harfler kullanıcının yazdığı gibi alınır. `characters`, birleşik karakterleri (ör. emoji) bölmez.
  String get initials {
    final parts = fullName.trim().split(RegExp(r'\s+')).where((part) => part.isNotEmpty).toList();
    return parts.take(2).map((part) => part.characters.first).join();
  }

  factory User.fromJson(Map<String, dynamic> json) => User(
    id: (json['id'] as num).toInt(),
    fullName: json['fullName'] as String,
    email: json['email'] as String,
    role: UserRole.fromJson(json['role']),
    title: json['title'] as String?,
    hasProfileCv: json['hasProfileCv'] as bool? ?? false,
    talentPoolConsent: json['talentPoolConsent'] as bool? ?? false,
  );

  Map<String, dynamic> toJson() => {
    'id': id,
    'fullName': fullName,
    'email': email,
    'role': role.json,
    'title': title,
    'hasProfileCv': hasProfileCv,
    'talentPoolConsent': talentPoolConsent,
  };
}

/// Kayıt ve giriş yanıtı (backend: `AuthResponse`).
class AuthResponse {
  const AuthResponse({required this.token, required this.expiresAt, required this.user});

  final String token;
  final DateTime expiresAt;
  final User user;

  factory AuthResponse.fromJson(Map<String, dynamic> json) => AuthResponse(
    token: json['token'] as String,
    expiresAt: DateTime.parse(json['expiresAt'] as String),
    user: User.fromJson(json['user'] as Map<String, dynamic>),
  );
}

/// Kayıt isteği (backend: `RegisterRequest`). Yetenek havuzu rızası yalnızca adaylar için gönderilir.
class RegisterRequest {
  const RegisterRequest({
    required this.fullName,
    required this.email,
    required this.password,
    required this.role,
    this.title = '',
    required this.kvkkConsent,
    this.talentPoolConsent = false,
  });

  final String fullName;
  final String email;
  final String password;
  final UserRole role;
  final String title;
  final bool kvkkConsent;
  final bool talentPoolConsent;

  Map<String, dynamic> toJson() => {
    'fullName': fullName.trim(),
    'email': email.trim(),
    'password': password,
    'role': role.json,
    // Boş unvan hiç gönderilmez; backend null'ı "unvan yok" olarak saklar
    if (title.trim().isNotEmpty) 'title': title.trim(),
    'kvkkConsent': kvkkConsent,
    // Backend'de primitive boolean: alan eksik olursa istek 400 ile reddedilir, bu yüzden her zaman gönderilir
    'talentPoolConsent': role == UserRole.candidate && talentPoolConsent,
  };
}
