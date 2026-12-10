/**
 * Utilitários de data baseados no fuso horário LOCAL do navegador (ex.: America/Sao_Paulo),
 * evitando o deslocamento de dia/mês causado por Date.prototype.toISOString() (UTC) após 21:00 BRT.
 */

export function getLocalDateIso(date: Date = new Date()): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function getLocalMonthIso(date: Date = new Date()): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  return `${year}-${month}`;
}
