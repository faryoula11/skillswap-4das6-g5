import { describe, expect, it } from 'vitest';
import { displayName, initials, skillLabel, timeAgo } from './forum.models';

describe('forum.models', () => {
  it('affiche le nom enregistré, sinon un identifiant court', () => {
    expect(displayName('Sarra Ben Ali', 'abc')).toBe('Sarra Ben Ali');
    expect(displayName(null, '46a1ffd4-3dde')).toBe('Membre 46a1ff');
    expect(displayName('', 'deleted-user')).toBe('Membre supprimé');
  });

  it('calcule les initiales', () => {
    expect(initials('Sarra Ben Ali')).toBe('SA');
    expect(initials('learner')).toBe('LE');
  });

  it('donne un libellé de compétence même sans nom', () => {
    expect(skillLabel({ skillId: 4, skillName: 'Java' })).toBe('Java');
    expect(skillLabel({ skillId: 4, skillName: null })).toBe('Compétence #4');
  });

  it('écrit les dates de façon relative', () => {
    const now = new Date('2026-12-22T12:00:00');
    expect(timeAgo('2026-12-22T11:59:30', now)).toBe("à l'instant");
    expect(timeAgo('2026-12-22T11:45:00', now)).toBe('il y a 15 min');
    expect(timeAgo('2026-12-22T09:00:00', now)).toBe('il y a 3 h');
    expect(timeAgo('2026-12-21T10:00:00', now)).toBe('hier');
    expect(timeAgo('2026-12-18T10:00:00', now)).toBe('il y a 4 jours');
  });
});
