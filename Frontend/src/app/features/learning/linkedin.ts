/** LinkedIn ne peut pas ouvrir une adresse locale : le lien n'est ajouté qu'une fois l'application en ligne. */
export function publicUrl(url: string): string | null {
  const { protocol, hostname } = new URL(url);
  return protocol === 'https:' && hostname !== 'localhost' && hostname !== '127.0.0.1' ? url : null;
}

/** Espaces en %20 : un « + » pourrait apparaître tel quel dans le texte du post. */
const withParams = (url: string, params: Record<string, string>) =>
  `${url}?${new URLSearchParams(params)}`.replaceAll('+', '%20');

/** Formulaire LinkedIn « Ajouter une certification », prérempli. */
export function linkedInProfileUrl(certificate: { code: string; issuedAt: string }, skill: string, verifyUrl: string): string {
  const issued = new Date(certificate.issuedAt);
  const link = publicUrl(verifyUrl);
  return withParams('https://www.linkedin.com/profile/add', {
    startTask: 'CERTIFICATION_NAME',
    name: `${skill} - Certificat SkillSwap`,
    organizationName: 'SkillSwap',
    issueYear: String(issued.getFullYear()),
    issueMonth: String(issued.getMonth() + 1),
    certId: certificate.code,
    ...(link ? { certUrl: link } : {}),
  });
}

/** Nouveau post LinkedIn prérempli ; l'utilisateur le relit et le publie lui-même. */
export function linkedInPostUrl(text: string): string {
  return withParams('https://www.linkedin.com/feed/', { shareActive: 'true', text });
}
