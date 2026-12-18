import { describe, it, expect } from 'vitest';
import {
  addMonthsToYearMonth,
  getEffectiveClosingDayInMonth,
  getOpenInvoiceMonth,
  hasCurrentMonthInvoiceClosed,
} from './invoiceCycle';

describe('invoiceCycle', () => {
  it('retorna o próximo mês (incluindo virada de ano) quando hoje já passou do dia de fechamento', () => {
    const dec18 = new Date(2026, 11, 18); // 18/12/2026
    expect(getOpenInvoiceMonth(5, dec18)).toBe('2027-01');
    expect(hasCurrentMonthInvoiceClosed(5, dec18)).toBe(true);
  });

  it('mantém o mês atual no próprio dia de fechamento e antes dele', () => {
    const dec05 = new Date(2026, 11, 5); // 05/12/2026
    const dec04 = new Date(2026, 11, 4); // 04/12/2026
    expect(getOpenInvoiceMonth(5, dec05)).toBe('2026-12');
    expect(getOpenInvoiceMonth(5, dec04)).toBe('2026-12');
    expect(hasCurrentMonthInvoiceClosed(5, dec05)).toBe(false);
  });

  it('ajusta o dia de fechamento para meses mais curtos (ex: dia 31 em fevereiro)', () => {
    expect(getEffectiveClosingDayInMonth(31, 2026, 1)).toBe(28); // Fev/2026
    expect(getEffectiveClosingDayInMonth(31, 2028, 1)).toBe(29); // Fev/2028 (bissexto)
    const feb28 = new Date(2026, 1, 28);
    expect(getOpenInvoiceMonth(31, feb28)).toBe('2026-02');
  });

  it('retorna o mês atual quando closingDay não está configurado ou é inválido', () => {
    const dec18 = new Date(2026, 11, 18);
    expect(getOpenInvoiceMonth(null, dec18)).toBe('2026-12');
    expect(getOpenInvoiceMonth(undefined, dec18)).toBe('2026-12');
    expect(getOpenInvoiceMonth(0, dec18)).toBe('2026-12');
    expect(getOpenInvoiceMonth(32, dec18)).toBe('2026-12');
  });

  it('soma e subtrai meses corretamente na virada de ano', () => {
    expect(addMonthsToYearMonth('2026-12', 1)).toBe('2027-01');
    expect(addMonthsToYearMonth('2027-01', -1)).toBe('2026-12');
  });
});
