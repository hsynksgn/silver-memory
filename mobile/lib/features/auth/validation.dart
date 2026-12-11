import '../../core/models/user.dart';

/// İstemci tarafı form kontrolleri. Backend'deki Bean Validation kurallarıyla aynıdır (`RegisterRequest`,
/// `LoginRequest`); amaç gönderim beklemeden yön göstermek. Asıl kontrol yine backend'dedir ve oradan gelen
/// alan hataları da aynı alanlarda gösterilir.

// Backend ile aynı basit e-posta kontrolü: tam RFC doğrulaması yerine bariz hataları yakalar
final _emailPattern = RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$');
// En az bir harf (Türkçe harfler dahil) ve bir rakam
final _letter = RegExp(r'\p{L}', unicode: true);
final _digit = RegExp(r'\d');

/// Şifre alanının altındaki ipucu.
const passwordHint = 'En az 8 karakter; en az bir harf ve bir rakam.';

/// Giriş formu: alan adı → hata mesajı (hatasız alanlar yok).
Map<String, String> validateLogin({required String email, required String password}) {
  final errors = <String, String>{};
  final trimmed = email.trim();
  if (trimmed.isEmpty) {
    errors['email'] = 'E-posta boş olamaz';
  } else if (!_emailPattern.hasMatch(trimmed)) {
    errors['email'] = 'Geçerli bir e-posta adresi girin';
  }
  if (password.isEmpty) errors['password'] = 'Şifre boş olamaz';
  return errors;
}

/// Kayıt formu.
Map<String, String> validateRegister(RegisterRequest request) {
  final errors = <String, String>{};
  final fullName = request.fullName.trim();
  if (fullName.isEmpty) {
    errors['fullName'] = 'Ad soyad boş olamaz';
  } else if (fullName.length > 100) {
    errors['fullName'] = 'Ad soyad en fazla 100 karakter olabilir';
  }

  final email = request.email.trim();
  if (email.isEmpty) {
    errors['email'] = 'E-posta boş olamaz';
  } else if (!_emailPattern.hasMatch(email)) {
    errors['email'] = 'Geçerli bir e-posta adresi girin';
  } else if (email.length > 150) {
    errors['email'] = 'E-posta en fazla 150 karakter olabilir';
  }

  final password = request.password;
  if (password.isEmpty) {
    errors['password'] = 'Şifre boş olamaz';
  } else if (password.length < 8 || password.length > 72) {
    errors['password'] = 'Şifre 8-72 karakter arasında olmalıdır';
  } else if (!_letter.hasMatch(password) || !_digit.hasMatch(password)) {
    errors['password'] = 'Şifre en az bir harf ve bir rakam içermelidir';
  }

  if (request.title.trim().length > 100) errors['title'] = 'Unvan en fazla 100 karakter olabilir';
  if (!request.kvkkConsent) errors['kvkkConsent'] = 'Kayıt olmak için aydınlatma metnini onaylamalısın';
  return errors;
}
