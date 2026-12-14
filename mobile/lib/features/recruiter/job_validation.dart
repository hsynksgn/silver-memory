import '../../core/models/recruiter_models.dart';

/// İlan formu kuralları: backend `CreateJobRequest` / `UpdateJobRequest` ve web `jobValidation.ts` ile aynı.
/// Amaç gönderim beklemeden yön göstermek; asıl kontrol backend'dedir.
abstract final class JobLimits {
  static const title = 150;
  static const companyName = 100;
  static const description = 20000;
  static const skills = 30;
  static const skill = 50;
  static const maxExperience = 40;
}

/// İlan formu: alan adı → hata mesajı (hatasız alanlar yok). Alan adları backend'inkilerle aynıdır.
Map<String, String> validateJob(JobInput input) {
  final errors = <String, String>{};
  final title = input.title.trim();
  if (title.isEmpty) {
    errors['title'] = 'Pozisyon başlığı boş olamaz';
  } else if (title.length > JobLimits.title) {
    errors['title'] = 'Başlık en fazla 150 karakter olabilir';
  }

  final company = input.companyName.trim();
  if (company.isEmpty) {
    errors['companyName'] = 'Şirket adı boş olamaz';
  } else if (company.length > JobLimits.companyName) {
    errors['companyName'] = 'Şirket adı en fazla 100 karakter olabilir';
  }

  final description = input.description.trim();
  if (description.isEmpty) {
    errors['description'] = 'İlan açıklaması boş olamaz';
  } else if (description.length > JobLimits.description) {
    errors['description'] = 'Açıklama en fazla 20.000 karakter olabilir';
  }

  if (input.requiredSkills.isEmpty) {
    errors['requiredSkills'] = 'En az bir yetkinlik girilmelidir';
  } else if (input.requiredSkills.length > JobLimits.skills) {
    errors['requiredSkills'] = 'En fazla 30 yetkinlik girilebilir';
  }

  final years = input.minExperienceYears;
  if (years == null) {
    errors['minExperienceYears'] = 'Minimum deneyim yılı girilmelidir';
  } else if (years < 0) {
    errors['minExperienceYears'] = 'Deneyim yılı negatif olamaz';
  } else if (years > JobLimits.maxExperience) {
    errors['minExperienceYears'] = 'Deneyim yılı en fazla 40 olabilir';
  }
  return errors;
}

/// [addSkills] sonucu: güncel liste ve (varsa) yeni değerin neden eklenemediği.
typedef SkillsResult = ({List<String> skills, String? error});

/// Yeni yetkinlikleri listeye ekler: virgülle ayrılmış birden çok değer kabul edilir, baştaki/sondaki boşluk
/// atılır, tekrarlar eklenmez. Çok uzun değer veya 30'u aşan liste reddedilir (o ana kadar eklenenler kalır).
SkillsResult addSkills(List<String> current, String raw) {
  final skills = [...current];
  for (final part in raw.split(',')) {
    final skill = part.trim();
    if (skill.isEmpty) continue;
    if (skill.length > JobLimits.skill) {
      return (skills: skills, error: 'Yetkinlik en fazla 50 karakter olabilir');
    }
    // Büyük/küçük harf farkı gözetilmez (web'deki toLocaleLowerCase('tr') ile aynı: "Java" ile "java" tekrar)
    if (skills.any((existing) => turkishLower(existing) == turkishLower(skill))) continue;
    if (skills.length >= JobLimits.skills) {
      return (skills: skills, error: 'En fazla 30 yetkinlik girilebilir');
    }
    skills.add(skill);
  }
  return (skills: skills, error: null);
}

/// Türkçe küçük harf: Dart'ın toLowerCase'i I/İ kuralını uygulamadığı için önce I→ı, İ→i çevrilir.
/// Yalnızca karşılaştırma içindir; kullanıcıya gösterilen metin değiştirilmez.
String turkishLower(String value) => value.replaceAll('I', 'ı').replaceAll('İ', 'i').toLowerCase();
