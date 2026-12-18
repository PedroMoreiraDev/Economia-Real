/**
 * Utilitários determinísticos para cálculo do ciclo de fatura de cartão de crédito.
 * Quando o usuário informa o dia de fechamento da fatura (1..31) e hoje já passou desse dia,
 * a fatura aberta em andamento refere-se ao vencimento do próximo mês.
 */

export function formatYearMonth(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  return `${y}-${m}`;
}

export function addMonthsToYearMonth(yearMonth: string, delta: number): string {
  const [y, m] = yearMonth.split('-').map(Number);
  const next = new Date(y, (m - 1) + delta, 1);
  return formatYearMonth(next);
}

export function isValidClosingDay(day: number | null | undefined): day is number {
  return typeof day === 'number' && Number.isInteger(day) && day >= 1 && day <= 31;
}

export function getEffectiveClosingDayInMonth(closingDay: number, year: number, monthIndex0: number): number {
  const daysInMonth = new Date(year, monthIndex0 + 1, 0).getDate();
  return Math.min(closingDay, daysInMonth);
}

/**
 * Retorna `YYYY-MM` correspondente à fatura atualmente em aberto.
 * - Se `closingDay` não estiver configurado, retorna o mês calendário atual.
 * - Se hoje <= dia de fechamento efetivo do mês, retorna o mês atual (fatura ainda aberta).
 * - Se hoje > dia de fechamento efetivo do mês, retorna o próximo mês (fatura atual já fechou).
 */
export function getOpenInvoiceMonth(closingDay: number | null | undefined, today: Date = new Date()): string {
  const currentMonth = formatYearMonth(today);
  if (!isValidClosingDay(closingDay)) {
    return currentMonth;
  }

  const effectiveClosing = getEffectiveClosingDayInMonth(closingDay, today.getFullYear(), today.getMonth());
  if (today.getDate() > effectiveClosing) {
    return addMonthsToYearMonth(currentMonth, 1);
  }
  return currentMonth;
}

export function hasCurrentMonthInvoiceClosed(closingDay: number | null | undefined, today: Date = new Date()): boolean {
  return getOpenInvoiceMonth(closingDay, today) !== formatYearMonth(today);
}

export function getCachedInvoiceClosingDay(userId: string): number | null {
  try {
    const raw = localStorage.getItem(`economia_real_invoice_closing_day_${userId}`);
    if (!raw) return null;
    const parsed = parseInt(raw, 10);
    return isValidClosingDay(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

export function cacheInvoiceClosingDay(userId: string, day: number | null): void {
  try {
    const key = `economia_real_invoice_closing_day_${userId}`;
    if (isValidClosingDay(day)) {
      localStorage.setItem(key, String(day));
    } else {
      localStorage.removeItem(key);
    }
  } catch {
    // Ignora falhas de storage (modo privado/quota)
  }
}
