import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/models/user.dart';
import '../../core/session/session_controller.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import 'auth_scaffold.dart';
import 'validation.dart';

/// Kayıt ekranı. KVKK aydınlatma metni onayı zorunludur (backend de reddeder); yetenek havuzu rızası
/// isteğe bağlıdır ve yalnızca adaylara sorulur.
class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  /// Formda alanı olan istek alanları; backend bunlardan birine hata dönerse hata o alanın altında gösterilir.
  static const _formFields = ['fullName', 'email', 'password', 'title', 'kvkkConsent'];

  final _fullName = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _title = TextEditingController();
  UserRole _role = UserRole.candidate;
  bool _kvkkConsent = false;
  bool _talentPoolConsent = false;
  Map<String, String> _errors = {};
  String? _formError;
  bool _busy = false;
  bool _obscure = true;

  @override
  void dispose() {
    for (final controller in [_fullName, _email, _password, _title]) {
      controller.dispose();
    }
    super.dispose();
  }

  RegisterRequest get _request => RegisterRequest(
    fullName: _fullName.text,
    email: _email.text,
    password: _password.text,
    role: _role,
    title: _title.text,
    kvkkConsent: _kvkkConsent,
    talentPoolConsent: _talentPoolConsent,
  );

  Future<void> _submit() async {
    FocusScope.of(context).unfocus();
    final request = _request;
    final errors = validateRegister(request);
    setState(() {
      _errors = errors;
      _formError = null;
    });
    if (errors.isNotEmpty) return;

    setState(() => _busy = true);
    final api = context.read<ApiClient>();
    final session = context.read<SessionController>();
    try {
      final response = await api.register(request);
      // Oturum açılınca uygulama ana ekranı rol menüsüyle değiştirir ve bu sayfayı kapatır
      await session.signIn(response);
    } on ApiException catch (error) {
      if (!mounted) return;
      setState(() {
        _errors = error.fieldErrorMap;
        _formError = error.formMessage(_formFields);
      });
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return AuthScaffold(
      title: 'Hesap oluştur',
      subtitle: const Text('Bir dakikadan kısa sürer.'),
      showBack: true,
      form: AutofillGroup(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (_formError != null) ...[MessageBanner(_formError!), const SizedBox(height: 16)],
            Text('Platformu ne için kullanacaksın?', style: textTheme.titleSmall),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: _RoleOption(
                    label: 'İş arıyorum',
                    description: 'İlanlara başvur, mülakat pratiği yap',
                    icon: Icons.person_search_outlined,
                    selected: _role == UserRole.candidate,
                    onTap: () => setState(() => _role = UserRole.candidate),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: _RoleOption(
                    label: 'İşe alım yapıyorum',
                    description: 'İlan aç, adayları karşılaştır',
                    icon: Icons.work_outline,
                    selected: _role == UserRole.recruiter,
                    onTap: () => setState(() => _role = UserRole.recruiter),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 20),
            TextField(
              controller: _fullName,
              textCapitalization: TextCapitalization.words,
              textInputAction: TextInputAction.next,
              autofillHints: const [AutofillHints.name],
              decoration: InputDecoration(labelText: 'Ad soyad', errorText: _errors['fullName']),
            ),
            const SizedBox(height: 14),
            TextField(
              controller: _email,
              keyboardType: TextInputType.emailAddress,
              textInputAction: TextInputAction.next,
              autocorrect: false,
              autofillHints: const [AutofillHints.email],
              decoration: InputDecoration(labelText: 'E-posta', errorText: _errors['email']),
            ),
            const SizedBox(height: 14),
            TextField(
              controller: _password,
              obscureText: _obscure,
              textInputAction: TextInputAction.next,
              autofillHints: const [AutofillHints.newPassword],
              decoration: InputDecoration(
                labelText: 'Şifre',
                helperText: passwordHint,
                errorText: _errors['password'],
                suffixIcon: IconButton(
                  onPressed: () => setState(() => _obscure = !_obscure),
                  icon: Icon(_obscure ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                  tooltip: _obscure ? 'Şifreyi göster' : 'Şifreyi gizle',
                ),
              ),
            ),
            const SizedBox(height: 14),
            TextField(
              controller: _title,
              textInputAction: TextInputAction.done,
              decoration: InputDecoration(
                labelText: 'Unvan (isteğe bağlı)',
                hintText: 'Örn. Backend Geliştirici',
                errorText: _errors['title'],
              ),
            ),
            const SizedBox(height: 22),
            const _KvkkNotice(),
            const SizedBox(height: 8),
            _ConsentTile(
              value: _kvkkConsent,
              onChanged: (value) => setState(() => _kvkkConsent = value),
              error: _errors['kvkkConsent'],
              text: "Aydınlatma metnini okudum; CV'min yapay zekâ ile analiz edilmesine açık rıza veriyorum.",
            ),
            if (_role == UserRole.candidate)
              _ConsentTile(
                value: _talentPoolConsent,
                onChanged: (value) => setState(() => _talentPoolConsent = value),
                text:
                    'Yetenek havuzuna katılmak istiyorum: başvurmadığım ilanlar için de işe alım uzmanları '
                    "profilimi bulabilir. (İsteğe bağlı, Ayarlar'dan geri alabilirsin.)",
              ),
            const SizedBox(height: 20),
            FilledButton(
              onPressed: _busy ? null : _submit,
              child: _busy
                  ? const SizedBox.square(
                      dimension: 22,
                      child: CircularProgressIndicator(strokeWidth: 2.5, color: Colors.white),
                    )
                  : const Text('Hesap oluştur'),
            ),
          ],
        ),
      ),
    );
  }
}

/// Rol seçimi kartı (radyo düğmesi gibi davranır).
class _RoleOption extends StatelessWidget {
  const _RoleOption({
    required this.label,
    required this.description,
    required this.icon,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final String description;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Semantics(
      inMutuallyExclusiveGroup: true,
      checked: selected,
      button: true,
      child: Material(
        color: selected ? AppColors.ice : AppColors.sheet,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(16),
          side: BorderSide(color: selected ? AppColors.brand : AppColors.rule, width: selected ? 2 : 1),
        ),
        child: InkWell(
          borderRadius: BorderRadius.circular(16),
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Icon(icon, color: selected ? AppColors.brand : AppColors.inkFaint),
                const SizedBox(height: 10),
                Text(label, style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
                const SizedBox(height: 2),
                Text(description, style: textTheme.bodySmall?.copyWith(color: AppColors.inkSoft)),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Onay kutusu ve uzun açıklaması; hata varsa altında gösterilir.
class _ConsentTile extends StatelessWidget {
  const _ConsentTile({required this.value, required this.onChanged, required this.text, this.error});

  final bool value;
  final ValueChanged<bool> onChanged;
  final String text;
  final String? error;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        CheckboxListTile(
          value: value,
          onChanged: (checked) => onChanged(checked ?? false),
          controlAffinity: ListTileControlAffinity.leading,
          contentPadding: EdgeInsets.zero,
          visualDensity: VisualDensity.compact,
          isError: error != null,
          title: Text(text, style: Theme.of(context).textTheme.bodyMedium),
        ),
        if (error != null)
          Padding(
            padding: const EdgeInsets.only(left: 48, bottom: 4),
            child: Text(error!, style: const TextStyle(color: AppColors.danger, fontSize: 12.5)),
          ),
      ],
    );
  }
}

/// KVKK aydınlatma metni: varsayılan kapalı, isteyen açıp okur.
class _KvkkNotice extends StatelessWidget {
  const _KvkkNotice();

  @override
  Widget build(BuildContext context) {
    final style = Theme.of(context).textTheme.bodySmall?.copyWith(color: AppColors.inkSoft, height: 1.45);
    return Card(
      child: Theme(
        // ExpansionTile'ın açılınca çizdiği ayırıcı çizgiler kart kenarıyla çakışmasın
        data: Theme.of(context).copyWith(dividerColor: Colors.transparent),
        child: ExpansionTile(
          title: const Text(
            'KVKK aydınlatma metni',
            style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14),
          ),
          childrenPadding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
          expandedCrossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              "Kayıt bilgilerin (ad, e-posta, unvan) hesabını yönetmek için; yüklediğin CV'ler başvurduğun ilanla "
              'eşleştirme yapmak için işlenir.',
              style: style,
            ),
            const SizedBox(height: 8),
            Text(
              'CV metni yapay zekâ servisine (Google Gemini) gönderilmeden önce e-posta, telefon, adres ve T.C. '
              'kimlik numarası gibi kişisel bilgiler maskelenir. Mülakat cevapların, değerlendirme için aynı '
              'servise gönderilir.',
              style: style,
            ),
            const SizedBox(height: 8),
            Text(
              'Verilerini dilediğin zaman Ayarlar > Verilerim bölümünden indirebilir, hesabını ve tüm verilerini '
              'silebilirsin.',
              style: style,
            ),
          ],
        ),
      ),
    );
  }
}
