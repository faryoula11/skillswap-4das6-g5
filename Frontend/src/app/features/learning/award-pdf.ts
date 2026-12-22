import type { jsPDF } from 'jspdf';

/** Certificat ou badge à imprimer ; les textes sont déjà prêts à afficher. */
export interface Award {
  readonly kind: 'certificate' | 'badge';
  readonly holder: string;
  readonly skill: string;
  /** Nom du badge ; absent pour un certificat. */
  readonly badge?: string;
  readonly details: readonly { readonly label: string; readonly value: string }[];
  /** Page publique de vérification ; absente pour un badge. */
  readonly verifyUrl?: string;
}

// Palette de src/styles.scss.
const INK = '#251e29';
const MUTED = '#68616e';
const PRIMARY = '#5148de';
const LIME = '#d6f56b';
const LAVENDER = '#e0d3fb';

const WIDTH = 297;
const HEIGHT = 210;
const CENTER = WIDTH / 2;
const TEXT_WIDTH = 230;

/** Les polices intégrées au PDF ne couvrent que l'alphabet latin. */
export const isPrintable = (text: string) => /^[\u0020-\u00ffŒœ’]+$/.test(text);

/** Dessine l'attestation (A4 paysage). jsPDF est chargé seulement au premier téléchargement. */
export async function createAwardPdf(award: Award): Promise<jsPDF> {
  const { jsPDF } = await import('jspdf');
  const doc = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' });
  const certificate = award.kind === 'certificate';
  doc.setProperties({ title: `${certificate ? 'Certificat' : 'Badge'} SkillSwap - ${award.skill}`, author: 'SkillSwap' });

  /** Texte centré, réduit si nécessaire pour tenir sur une ligne. */
  const line = (text: string, y: number, size: number, color: string, style: 'normal' | 'bold' = 'normal') => {
    doc.setFont('helvetica', style).setFontSize(size).setTextColor(color);
    const width = doc.getTextWidth(text);
    if (width > TEXT_WIDTH) doc.setFontSize((size * TEXT_WIDTH) / width);
    doc.text(text, CENTER, y, { align: 'center' });
  };

  doc.setFillColor(certificate ? LIME : LAVENDER).rect(0, 0, WIDTH, HEIGHT, 'F');
  doc.setFillColor('#ffffff').roundedRect(10, 10, WIDTH - 20, HEIGHT - 20, 8, 8, 'F');
  doc.setFillColor(PRIMARY).rect(CENTER - 22, 50, 44, 1.2, 'F');

  // Logo : les deux boucles de la navbar.
  doc.setLineWidth(1.6);
  doc.setDrawColor(PRIMARY).ellipse(CENTER - 25, 31, 5, 3.6, 'S');
  doc.setDrawColor('#b4d63d').ellipse(CENTER - 18, 31, 5, 3.6, 'S');
  doc.setFont('helvetica', 'bold').setFontSize(24).setTextColor(INK).text('SkillSwap', CENTER - 9, 34);

  line(certificate ? 'CERTIFICAT DE COMPÉTENCE' : 'BADGE DE COMPÉTENCE', 45, 11, MUTED, 'bold');
  line(certificate ? 'Ce certificat est décerné à' : 'Ce badge est attribué à', 68, 13, MUTED);
  line(award.holder, 85, 32, INK, 'bold');
  line(certificate ? 'pour avoir validé la compétence' : `qui obtient le « ${award.badge} » pour la compétence`, 102, 13, MUTED);
  line(award.skill, 119, 28, PRIMARY, 'bold');

  const column = TEXT_WIDTH / award.details.length;
  award.details.forEach(({ label, value }, index) => {
    const x = CENTER - TEXT_WIDTH / 2 + column * (index + 0.5);
    doc.setFont('helvetica', 'normal').setFontSize(10).setTextColor(MUTED).text(label, x, 145, { align: 'center' });
    doc.setFont('helvetica', 'bold').setFontSize(14).setTextColor(INK).text(value, x, 153, { align: 'center' });
  });

  if (award.verifyUrl) {
    line('Authenticité à vérifier sur', 175, 10, MUTED);
    line(award.verifyUrl, 181, 10, PRIMARY, 'bold');
    const width = doc.getTextWidth(award.verifyUrl);
    doc.link(CENTER - width / 2, 176.5, width, 6, { url: award.verifyUrl });
  }
  return doc;
}
