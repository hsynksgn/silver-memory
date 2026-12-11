import 'package:flutter/material.dart';

import '../../core/models/candidate_models.dart';
import '../../ui/data_widgets.dart';
import '../../ui/theme.dart';

/// Mülakat raporu parçaları: adayın kendi rapor ekranı ve İK'nın paylaşılan rapor görünümü birlikte kullanır.

/// Cevaplanmış bir tur: puan, soru; açılınca cevap ve geri bildirim.
class AnsweredTurnTile extends StatelessWidget {
  const AnsweredTurnTile({super.key, required this.turn, this.answerLabel = 'Cevabın'});

  final InterviewTurn turn;

  /// Cevabın önündeki etiket (İK görünümünde "Adayın cevabı").
  final String answerLabel;

  @override
  Widget build(BuildContext context) {
    return Card(
      clipBehavior: Clip.antiAlias,
      child: ExpansionTile(
        leading: ScoreRing(score: turn.aiScore, size: 40, label: '${turn.turnNumber}. soru puanı'),
        title: Text('${turn.turnNumber}. soru', style: const TextStyle(fontWeight: FontWeight.w700)),
        subtitle: Text(turn.questionText, maxLines: 2, overflow: TextOverflow.ellipsis),
        childrenPadding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
        expandedCrossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(turn.questionText, style: const TextStyle(fontWeight: FontWeight.w600)),
          const SizedBox(height: 8),
          Text('$answerLabel: ${turn.candidateAnswer}', style: const TextStyle(color: AppColors.inkSoft)),
          if (turn.feedback != null) ...[const SizedBox(height: 12), FeedbackBody(turn.feedback!)],
        ],
      ),
    );
  }
}

/// Bir cevabın geri bildirimi: doğru noktalar, eksikler, ideal yaklaşım.
class FeedbackBody extends StatelessWidget {
  const FeedbackBody(this.feedback, {super.key});

  final TurnFeedback feedback;

  @override
  Widget build(BuildContext context) {
    final heading = Theme.of(context).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (feedback.correctPoints.isNotEmpty) ...[
          Text('Doğru söylediklerin', style: heading),
          const SizedBox(height: 6),
          BulletList(feedback.correctPoints),
        ],
        if (feedback.missedConcepts.isNotEmpty) ...[
          Text('Eksik kalanlar', style: heading),
          const SizedBox(height: 6),
          BulletList(feedback.missedConcepts, icon: Icons.remove_circle_outline, color: AppColors.inkSoft),
        ],
        if (feedback.idealApproach != null) ...[
          Text('İdeal yaklaşım', style: heading),
          const SizedBox(height: 6),
          Text(feedback.idealApproach!),
        ],
      ],
    );
  }
}
