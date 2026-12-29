import { TrainingSession, wallClock } from './exchange.models';

/** Fuseau des heures LocalDateTime du backend. La Tunisie n'a plus d'heure d'été depuis 2009 : décalage fixe. */
const VTIMEZONE = ['BEGIN:VTIMEZONE', 'TZID:Africa/Tunis', 'BEGIN:STANDARD', 'DTSTART:19700101T000000',
  'TZOFFSETFROM:+0100', 'TZOFFSETTO:+0100', 'TZNAME:CET', 'END:STANDARD', 'END:VTIMEZONE'];

const two = (value: number) => String(value).padStart(2, '0');
/** Date au format iCalendar, à partir des champs UTC d'une date « murale ». */
const stamp = (date: Date) => `${date.getUTCFullYear()}${two(date.getUTCMonth() + 1)}${two(date.getUTCDate())}` +
  `T${two(date.getUTCHours())}${two(date.getUTCMinutes())}${two(date.getUTCSeconds())}`;

/** Texte iCalendar (RFC 5545, 3.3.11). */
const text = (value: string) => value.replace(/[\\;,]/g, match => `\\${match}`).replace(/\r?\n|\r/g, '\\n');

/** Lignes de 75 octets au plus, suites précédées d'une espace (RFC 5545, 3.1). */
function fold(line: string): string {
  const encoder = new TextEncoder();
  let result = '';
  let size = 0;
  for (const char of line) {
    const bytes = encoder.encode(char).length;
    if (size + bytes > 75) {
      result += '\r\n ';
      size = 1;
    }
    result += char;
    size += bytes;
  }
  return result;
}

/** Événement d'agenda de la séance, avec l'heure du backend telle quelle et le lien de visioconférence s'il existe. */
export function sessionIcs(session: TrainingSession, skillName: string, now = new Date()): string {
  const start = wallClock(session.scheduledAt);
  const end = new Date(start.getTime() + session.durationMinutes * 60_000);
  const link = session.meetingLink && /^https?:\/\/\S+$/.test(session.meetingLink) ? session.meetingLink : null;
  const lines = [
    'BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//SkillSwap//Mes echanges//FR', 'CALSCALE:GREGORIAN', 'METHOD:PUBLISH',
    ...VTIMEZONE,
    'BEGIN:VEVENT',
    // Identifiant stable : réimporter la séance reprogrammée met à jour l'événement au lieu de le dupliquer.
    `UID:skillswap-session-${session.id}@skillswap`,
    `DTSTAMP:${stamp(now)}Z`,
    `DTSTART;TZID=Africa/Tunis:${stamp(start)}`,
    `DTEND;TZID=Africa/Tunis:${stamp(end)}`,
    `SUMMARY:${text(skillName)}`,
    ...(link ? [`LOCATION:${text(link)}`, `URL:${link}`, `DESCRIPTION:${text(`Visioconférence : ${link}`)}`] : []),
    'END:VEVENT', 'END:VCALENDAR',
  ];
  return lines.map(fold).join('\r\n') + '\r\n';
}

/** Téléchargement local du fichier : rien n'est envoyé à un serveur. */
export function downloadSessionIcs(session: TrainingSession, skillName: string): void {
  const url = URL.createObjectURL(new Blob([sessionIcs(session, skillName)], { type: 'text/calendar;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = `seance-skillswap-${session.scheduledAt.slice(0, 10)}.ics`;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url));
}
