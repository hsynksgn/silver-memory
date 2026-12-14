import 'package:ai_hire_mobile/core/api/recruiter_api.dart';
import 'package:ai_hire_mobile/core/models/recruiter_models.dart';
import 'package:ai_hire_mobile/features/recruiter/job_validation.dart';
import 'package:flutter_test/flutter_test.dart';

/// İlan formu kuralları (backend `CreateJobRequest` ile aynı) ve CV dosya adı okuma.
void main() {
  JobInput input({
    String title = 'Backend',
    String company = 'Mavi',
    String description = 'Açıklama',
    List<String> skills = const ['Java'],
    int? years = 2,
  }) => JobInput(
    title: title,
    companyName: company,
    description: description,
    requiredSkills: skills,
    minExperienceYears: years,
  );

  test('geçerli ilan hatasızdır; sınır değerler kabul edilir', () {
    expect(validateJob(input()), isEmpty);
    expect(validateJob(input(title: 'a' * 150, company: 'b' * 100, years: 40)), isEmpty);
    expect(validateJob(input(years: 0)), isEmpty);
  });

  test('sınırı aşan ve boş alanlar backend mesajlarıyla reddedilir', () {
    expect(validateJob(input(title: '   ')), {'title': 'Pozisyon başlığı boş olamaz'});
    expect(validateJob(input(title: 'a' * 151)), {'title': 'Başlık en fazla 150 karakter olabilir'});
    expect(validateJob(input(company: 'b' * 101)), {
      'companyName': 'Şirket adı en fazla 100 karakter olabilir',
    });
    expect(validateJob(input(description: 'c' * 20001)), {
      'description': 'Açıklama en fazla 20.000 karakter olabilir',
    });
    expect(validateJob(input(skills: [for (var i = 0; i < 31; i++) 's$i'])), {
      'requiredSkills': 'En fazla 30 yetkinlik girilebilir',
    });
    expect(validateJob(input(years: null)), {'minExperienceYears': 'Minimum deneyim yılı girilmelidir'});
    expect(validateJob(input(years: 41)), {'minExperienceYears': 'Deneyim yılı en fazla 40 olabilir'});
  });

  test('gönderilen metinler kırpılır', () {
    expect(input(title: ' Backend ', company: ' Mavi ').toJson(), containsPair('title', 'Backend'));
    expect(input(company: ' Mavi ').toJson(), containsPair('companyName', 'Mavi'));
  });

  test('yetkinlikler virgülle eklenir; tekrar Türkçe büyük/küçük harf kuralıyla yakalanır', () {
    expect(addSkills([], ' Java, , Spring Boot ').skills, ['Java', 'Spring Boot']);
    expect(addSkills(['Java'], 'JAVA, java').skills, ['Java']);
    // Türkçe kural: "İŞ" ile "iş" aynı, "I" ile "i" farklı harftir
    expect(addSkills(['İş analizi'], 'iş analizi').skills, ['İş analizi']);
    expect(addSkills(['CI'], 'ci').skills, ['CI', 'ci']);
  });

  test('çok uzun yetkinlik ve 30’u aşan liste reddedilir; o ana kadar eklenenler kalır', () {
    final long = addSkills([], 'Go, ${'x' * 51}');
    expect(long.skills, ['Go']);
    expect(long.error, 'Yetkinlik en fazla 50 karakter olabilir');

    final full = addSkills([for (var i = 0; i < 30; i++) 's$i'], 'yeni');
    expect(full.skills, hasLength(30));
    expect(full.error, 'En fazla 30 yetkinlik girilebilir');
  });

  test('CV dosya adı Content-Disposition başlığından okunur', () {
    expect(fileNameFromDisposition('attachment; filename="cv-10.pdf"'), 'cv-10.pdf');
    expect(
      fileNameFromDisposition("attachment; filename=\"cv.pdf\"; filename*=UTF-8''Ay%C5%9Fe%20CV.pdf"),
      'Ayşe CV.pdf',
    );
    // Yol ayırıcısı cihazda klasöre yazmaya yol açmasın
    expect(fileNameFromDisposition('attachment; filename="../../x.pdf"'), 'x.pdf');
    expect(fileNameFromDisposition(null), isNull);
    expect(fileNameFromDisposition('attachment'), isNull);
  });
}
