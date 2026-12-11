import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/models/user.dart';
import '../../core/session/session_controller.dart';
import '../../core/sse/live_updates.dart';
import '../../core/sse/sse_client.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';

/// Oturum açıkken üstte gösterilen marka çubuğu: logo, canlı bağlantı durumu ve hesap menüsü.
class AppTopBar extends StatelessWidget {
  const AppTopBar({super.key});

  @override
  Widget build(BuildContext context) {
    final user = context.select<SessionController, User?>((session) => session.user);
    final status = context.select<LiveUpdates, SseStatus>((live) => live.status);
    return Row(
      children: [
        const Logo(size: 22),
        const Spacer(),
        LiveIndicator(status: status),
        const SizedBox(width: 8),
        if (user != null)
          PopupMenuButton<String>(
            tooltip: 'Hesap',
            position: PopupMenuPosition.under,
            onSelected: (value) {
              if (value == 'logout') context.read<SessionController>().signOut();
            },
            itemBuilder: (context) => [
              PopupMenuItem<String>(
                enabled: false,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      user.fullName,
                      style: const TextStyle(fontWeight: FontWeight.w700, color: AppColors.ink),
                    ),
                    Text(user.email, style: const TextStyle(color: AppColors.inkSoft, fontSize: 12.5)),
                  ],
                ),
              ),
              const PopupMenuDivider(),
              const PopupMenuItem<String>(value: 'logout', child: Text('Çıkış yap')),
            ],
            child: InitialsAvatar(initials: user.initials),
          ),
      ],
    );
  }
}
