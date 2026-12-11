import type { CandidateComparison } from '../api/types'

/**
 * Karşılaştırma matrisinin hücre hesabı. Yapay zekâ yetkinlik adlarını ilandakinden farklı yazabilir
 * ("spring boot" / "Spring Boot", fazladan boşluk); karşılaştırma bu farkları yok sayar. Bilerek kısmi eşleşme
 * yapılmaz: "Java" ile "JavaScript" aynı sayılmamalı.
 */
export type SkillCell = 'matched' | 'missing' | 'unknown'

export function normalizeSkill(skill: string): string {
  return skill.toLocaleLowerCase('tr').replace(/\s+/g, ' ').trim()
}

export function skillCell(candidate: CandidateComparison, skill: string): SkillCell {
  const key = normalizeSkill(skill)
  if ((candidate.matchedSkills ?? []).some((s) => normalizeSkill(s) === key)) return 'matched'
  if ((candidate.missingSkills ?? []).some((s) => normalizeSkill(s) === key)) return 'missing'
  return 'unknown'
}

/** Adayda eşleşen ama ilanın listesinde olmayan yetkinlikler (ör. AI'ın benzer bulduğu ek beceriler). */
export function extraMatchedSkills(candidate: CandidateComparison, requiredSkills: string[]): string[] {
  const required = new Set(requiredSkills.map(normalizeSkill))
  return (candidate.matchedSkills ?? []).filter((s) => !required.has(normalizeSkill(s)))
}

/** İlandaki yetkinliklerden kaçının adayda eşleştiği. */
export function matchedCount(candidate: CandidateComparison, requiredSkills: string[]): number {
  return requiredSkills.filter((skill) => skillCell(candidate, skill) === 'matched').length
}
