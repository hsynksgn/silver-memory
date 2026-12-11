import 'package:flutter/material.dart';

import '../../core/models/candidate_models.dart';
import '../../ui/theme.dart';
import 'job_detail_screen.dart';

/// Liste içindeki ilan kartı; dokununca ilan detayı açılır. [badge] sağ üstte (ör. öneri yakınlığı).
class JobCard extends StatelessWidget {
  const JobCard({super.key, required this.job, this.badge});

  final Job job;
  final Widget? badge;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    final skills = job.requiredSkills.take(4).toList();
    final more = job.requiredSkills.length - skills.length;
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => Navigator.of(context).push(
          MaterialPageRoute<void>(
            builder: (_) => JobDetailScreen(jobId: job.id, initialJob: job),
          ),
        ),
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(job.title, style: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700)),
                        const SizedBox(height: 2),
                        Text(
                          job.companyName,
                          style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft),
                        ),
                      ],
                    ),
                  ),
                  if (badge != null) ...[const SizedBox(width: 10), badge!],
                ],
              ),
              const SizedBox(height: 10),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [for (final skill in skills) _Tag(skill), if (more > 0) _Tag('+$more')],
              ),
              const SizedBox(height: 10),
              Text(
                job.minExperienceYears == 0
                    ? 'Deneyim şartı yok'
                    : 'En az ${job.minExperienceYears} yıl deneyim',
                style: textTheme.bodySmall?.copyWith(color: AppColors.inkFaint),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Tag extends StatelessWidget {
  const _Tag(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(color: AppColors.ice, borderRadius: BorderRadius.circular(6)),
      child: Text(
        text,
        style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: AppColors.brandDeep),
      ),
    );
  }
}

/// Öneri yakınlığı rozeti ("%72 yakın").
class SimilarityBadge extends StatelessWidget {
  const SimilarityBadge(this.percent, {super.key});

  final int percent;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: 'CV’ne yakınlık yüzde $percent',
      excludeSemantics: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
        decoration: BoxDecoration(
          gradient: const LinearGradient(colors: [AppColors.brandDeep, AppColors.brand]),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Column(
          children: [
            Text(
              '%$percent',
              style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w800, fontSize: 16),
            ),
            const Text('yakın', style: TextStyle(color: Color(0xEBFFFFFF), fontSize: 11)),
          ],
        ),
      ),
    );
  }
}
