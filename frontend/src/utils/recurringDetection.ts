import { Transaction } from '../types/financial';

export interface RecurringProgressInfo {
  current: number;
  total: number;
  remaining: number;
  badgeLabel: string;
  tooltip: string;
}

export interface FilteredTransactionsTotals {
  count: number;
  incomeTotal: number;
  expenseTotal: number;
  netTotal: number;
}

const RECURRING_NOTE_MARKERS = [
  'RECURRING_INCOME:',
  'RECURRING_EXPENSE:',
  'RECURRING_BILL:',
  'projetada automaticamente',
];

export function getRecurringProgressInfo(tx: Transaction): RecurringProgressInfo | null {
  let current = tx.recurringCurrent;
  let total = tx.recurringTotal;
  let remaining = tx.recurringRemaining;

  // Fallback 1: se não veio preenchido do backend, tenta extrair da descrição
  if ((!total || total <= 1) && tx.description) {
    const descMatch = tx.description.match(/(?:\b(?:parcela|parc\.?)\s*)?\(?(\d{1,2})\s*(?:\/|\s+de\s+)\s*(\d{1,2})\)?/i);
    if (descMatch) {
      const c = parseInt(descMatch[1], 10);
      const t = parseInt(descMatch[2], 10);
      if (!isNaN(c) && !isNaN(t) && t > 1 && c >= 1 && c <= t && t <= 99) {
        current = c;
        total = t;
        remaining = Math.max(0, t - c);
      }
    }
  }

  // Fallback 2: se não vier preenchido do backend, tenta extrair das notas se contiver "(X/Y)"
  if ((!total || total <= 1) && tx.notes) {
    const match = tx.notes.match(/\((\d+)\/(\d+)\)/);
    if (match) {
      const c = parseInt(match[1], 10);
      const t = parseInt(match[2], 10);
      if (!isNaN(c) && !isNaN(t) && t > 1 && c >= 1 && c <= t) {
        current = c;
        total = t;
        remaining = Math.max(0, t - c);
      }
    }
  }

  if (!total || total <= 1) {
    return null;
  }

  const c = current || 1;
  const rem = remaining !== undefined ? remaining : Math.max(0, total - c);

  let badgeLabel = '';
  if (rem === 0) {
    badgeLabel = 'Última';
  } else if (rem === 1) {
    badgeLabel = tx.type === 'INCOME' ? 'Resta 1' : 'Falta 1';
  } else {
    badgeLabel = tx.type === 'INCOME' ? `Restam ${rem}` : `Faltam ${rem}`;
  }

  const tooltip = tx.type === 'INCOME'
    ? `Entrada ${c} de ${total} • Restam ${rem} para concluir`
    : `Parcela ${c} de ${total} • Faltam ${rem} para pagar por completo`;

  return { current: c, total, remaining: rem, badgeLabel, tooltip };
}

export function isRecurringTransaction(tx: Transaction): boolean {
  if (getRecurringProgressInfo(tx) !== null) {
    return true;
  }
  if (tx.recurringTotal && tx.recurringTotal > 1) {
    return true;
  }
  if (tx.notes) {
    return RECURRING_NOTE_MARKERS.some((marker) => tx.notes!.includes(marker));
  }
  return false;
}

export function calculateFilteredTotals(transactions: Transaction[]): FilteredTransactionsTotals {
  let incomeCents = 0;
  let expenseCents = 0;

  for (const tx of transactions) {
    const cents = Math.round((Number(tx.amount) || 0) * 100);
    if (tx.type === 'INCOME') {
      incomeCents += cents;
    } else if (tx.type === 'EXPENSE') {
      expenseCents += cents;
    }
  }

  return {
    count: transactions.length,
    incomeTotal: incomeCents / 100,
    expenseTotal: expenseCents / 100,
    netTotal: (incomeCents - expenseCents) / 100,
  };
}
