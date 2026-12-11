import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
import '../../core/files/pdf_picker.dart';
import '../../core/session/session_controller.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';

/// Profil: hesap bilgileri, profil CV'si (öneriler bunun üstünden hesaplanır) ve yetenek havuzu rızası.
class ProfileTab extends StatefulWidget {
  const ProfileTab({super.key});

  @override
  State<ProfileTab> createState() => _ProfileTabState();
}

class _ProfileTabState extends State<ProfileTab> {
  bool _uploading = false;
  bool _savingConsent = false;
  String? _message;
  bool _messageIsError = false;

  void _show(String message, {bool error = false}) => setState(() {
    _message = message;
    _messageIsError = error;
  });

  Future<void> _uploadCv() async {
    final file = await context.read<PdfPicker>()();
    if (file == null || !mounted) return;
    final problem = file.problem;
    if (problem != null) return _show(problem, error: true);

    setState(() => _uploading = true);
    final api = context.read<ApiClient>();
    final session = context.read<SessionController>();
    try {
      final user = await api.uploadProfileCv(file);
      await session.updateUser(user);
      _show('Profil CV’n güncellendi. Öneriler bu CV’ye göre hesaplanıyor.');
    } catch (error) {
      _show(ApiException.from(error).message, error: true);
    } finally {
      if (mounted) setState(() => _uploading = false);
    }
  }

  Future<void> _setConsent(bool value) async {
    setState(() => _savingConsent = true);
    final api = context.read<ApiClient>();
    final session = context.read<SessionController>();
    try {
      await session.updateUser(await api.updateTalentPoolConsent(value));
      _show(value ? 'Yetenek havuzuna katıldın.' : 'Yetenek havuzundan çıktın.');
    } catch (error) {
      _show(ApiException.from(error).message, error: true);
    } finally {
      if (mounted) setState(() => _savingConsent = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final user = context.watch<SessionController>().user;
    if (user == null) return const SizedBox.shrink();
    final textTheme = Theme.of(context).textTheme;

    return PageFrame(
      title: user.fullName,
      subtitle: user.title ?? user.email,
      heroExtra: InitialsAvatar(initials: user.initials, size: 52),
      children: [
        if (_message != null) MessageBanner(_message!, isError: _messageIsError),
        Panel(
          title: 'Profil CV’n',
          description:
              'Sana özel ilan önerileri bu CV’ye göre hesaplanır. Başvururken her ilana ayrıca CV seçersin.',
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Icon(
                    user.hasProfileCv ? Icons.check_circle : Icons.radio_button_unchecked,
                    color: user.hasProfileCv ? AppColors.success : AppColors.inkFaint,
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      user.hasProfileCv ? 'Profil CV’n yüklü' : 'Henüz profil CV’si yüklemedin',
                      style: textTheme.bodyLarge?.copyWith(fontWeight: FontWeight.w600),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 14),
              FilledButton.icon(
                onPressed: _uploading ? null : _uploadCv,
                icon: _uploading
                    ? const SizedBox.square(
                        dimension: 18,
                        child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                      )
                    : const Icon(Icons.upload_file),
                label: Text(
                  _uploading ? 'CV okunuyor' : (user.hasProfileCv ? 'Yeni CV yükle (PDF)' : 'CV yükle (PDF)'),
                ),
              ),
            ],
          ),
        ),
        Panel(
          title: 'Yetenek havuzu',
          child: SwitchListTile(
            contentPadding: EdgeInsets.zero,
            value: user.talentPoolConsent,
            onChanged: _savingConsent ? null : _setConsent,
            title: const Text('İşe alım uzmanları profilimi bulabilsin'),
            subtitle: const Text('Başvurmadığın ilanlar için de seninle iletişime geçebilirler.'),
          ),
        ),
        Panel(
          child: OutlinedButton.icon(
            onPressed: () => context.read<SessionController>().signOut(),
            icon: const Icon(Icons.logout),
            label: const Text('Çıkış yap'),
          ),
        ),
      ],
    );
  }
}
