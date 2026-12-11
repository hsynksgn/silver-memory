import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/session/session_controller.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import 'auth_scaffold.dart';
import 'register_screen.dart';
import 'validation.dart';

/// Giriş ekranı. Oturum süresi dolduğu için buraya düşüldüyse bunu açıkça söyler.
class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  static const _formFields = ['email', 'password'];

  final _email = TextEditingController();
  final _password = TextEditingController();
  Map<String, String> _errors = {};
  String? _formError;
  bool _busy = false;
  bool _obscure = true;

  @override
  void dispose() {
    _email.dispose();
    _password.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    FocusScope.of(context).unfocus();
    final errors = validateLogin(email: _email.text, password: _password.text);
    setState(() {
      _errors = errors;
      _formError = null;
    });
    if (errors.isNotEmpty) return;

    setState(() => _busy = true);
    final api = context.read<ApiClient>();
    final session = context.read<SessionController>();
    try {
      final response = await api.login(_email.text, _password.text);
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
    final expired = context.select<SessionController, bool>(
      (session) => session.lastSignOutReason == SignOutReason.expired,
    );
    return AuthScaffold(
      title: 'Giriş yap',
      subtitle: const Text('Kaldığın yerden devam et.'),
      form: AutofillGroup(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (_formError != null) ...[
              MessageBanner(_formError!),
              const SizedBox(height: 16),
            ] else if (expired) ...[
              const MessageBanner(
                'Oturumunun süresi doldu. Devam etmek için tekrar giriş yap.',
                isError: false,
              ),
              const SizedBox(height: 16),
            ],
            TextField(
              controller: _email,
              keyboardType: TextInputType.emailAddress,
              textInputAction: TextInputAction.next,
              autofillHints: const [AutofillHints.email],
              autocorrect: false,
              decoration: InputDecoration(labelText: 'E-posta', errorText: _errors['email']),
            ),
            const SizedBox(height: 14),
            TextField(
              controller: _password,
              obscureText: _obscure,
              textInputAction: TextInputAction.done,
              autofillHints: const [AutofillHints.password],
              onSubmitted: (_) => _submit(),
              decoration: InputDecoration(
                labelText: 'Şifre',
                errorText: _errors['password'],
                suffixIcon: IconButton(
                  onPressed: () => setState(() => _obscure = !_obscure),
                  icon: Icon(_obscure ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                  tooltip: _obscure ? 'Şifreyi göster' : 'Şifreyi gizle',
                ),
              ),
            ),
            const SizedBox(height: 24),
            FilledButton(
              onPressed: _busy ? null : _submit,
              child: _busy
                  ? const SizedBox.square(
                      dimension: 22,
                      child: CircularProgressIndicator(strokeWidth: 2.5, color: Colors.white),
                    )
                  : const Text('Giriş yap'),
            ),
            const SizedBox(height: 16),
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const Text('Hesabın yok mu?', style: TextStyle(color: AppColors.inkSoft)),
                TextButton(
                  onPressed: () => Navigator.of(
                    context,
                  ).push(MaterialPageRoute<void>(builder: (_) => const RegisterScreen())),
                  child: const Text('Kayıt ol'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
