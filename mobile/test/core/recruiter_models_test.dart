import 'package:ai_hire_mobile/core/models/candidate_models.dart';
import 'package:ai_hire_mobile/core/models/recruiter_models.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/candidate_fixtures.dart';

/// İK modellerinin backend ile aynı olması gereken kuralları.
void main() {
  test('karar düğmeleri backend durum makinesinin İK satırlarıyla aynı', () {
    expect(Decision.availableFor(ApplicationStatus.analyzed), [Decision.shortlist, Decision.reject]);
    expect(Decision.availableFor(ApplicationStatus.shortlisted), [Decision.reject]);
    expect(Decision.availableFor(ApplicationStatus.rejected), [Decision.shortlist]);
    for (final status in [
      ApplicationStatus.processing,
      ApplicationStatus.failed,
      ApplicationStatus.withdrawn,
    ]) {
      expect(Decision.availableFor(status), isEmpty, reason: status.json);
    }
  });

  test('istatistikler okunur; ortalama yuvarlanır, eksik aralık 0 sayılır', () {
    final stats = JobStats.fromJson({
      ...statsJson(),
      'scoreDistribution': {'75-100': 2},
    });
    expect(stats.total, 5);
    expect(stats.averageScore, 72);
    expect(stats.count(ApplicationStatus.analyzed), 2);
    expect(stats.scoreDistribution, {'0-24': 0, '25-49': 0, '50-74': 0, '75-100': 2});
    expect(JobStats.fromJson(statsJson(average: null)).averageScore, isNull);
  });
}
