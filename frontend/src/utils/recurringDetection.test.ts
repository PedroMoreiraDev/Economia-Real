import { describe, it, expect } from 'vitest';
import { Transaction } from '../types/financial';
import {
  calculateFilteredTotals,
  getRecurringProgressInfo,
  isRecurringTransaction,
} from './recurringDetection';

function buildTx(overrides: Partial<Transaction>): Transaction {
  return {
    id: 'tx-1',
    type: 'EXPENSE',
    amount: 100,
    accrualDate: '2027-01-10',
    description: 'Compra avulsa',
    status: 'COMPLETED',
    origin: 'MANUAL',
    createdAt: '2027-01-10T10:00:00Z',
    ...overrides,
  };
}

describe('recurringDetection', () => {
  it('detecta recorrência pelos campos numéricos do backend', () => {
    const tx = buildTx({ recurringCurrent: 2, recurringTotal: 12, recurringRemaining: 10 });
    expect(isRecurringTransaction(tx)).toBe(true);
    expect(getRecurringProgressInfo(tx)).toMatchObject({
      current: 2,
      total: 12,
      remaining: 10,
      badgeLabel: 'Faltam 10',
    });
  });

  it('detecta compras parceladas na descrição (X/Y ou Parcela X de Y)', () => {
    const txSlash = buildTx({ description: 'Inditex Brasil - Parcela 3/3' });
    expect(isRecurringTransaction(txSlash)).toBe(true);
    expect(getRecurringProgressInfo(txSlash)?.badgeLabel).toBe('Última');

    const txWords = buildTx({ description: 'Notebook Parcela 2 de 10' });
    expect(isRecurringTransaction(txWords)).toBe(true);
    expect(getRecurringProgressInfo(txWords)?.badgeLabel).toBe('Faltam 8');
  });

  it('detecta recorrência pelos marcadores de notas', () => {
    expect(isRecurringTransaction(buildTx({ notes: 'RECURRING_EXPENSE:abc' }))).toBe(true);
    expect(isRecurringTransaction(buildTx({ type: 'INCOME', notes: 'RECURRING_INCOME:xyz' }))).toBe(true);
    expect(isRecurringTransaction(buildTx({ notes: 'RECURRING_BILL:123' }))).toBe(true);
    expect(isRecurringTransaction(buildTx({ notes: 'Parcela futura projetada automaticamente' }))).toBe(true);
    expect(isRecurringTransaction(buildTx({ notes: 'Compra parcelada (2/5)' }))).toBe(true);
  });

  it('não marca lançamentos avulsos como recorrentes', () => {
    const tx = buildTx({ description: 'Supermercado Pão de Açúcar', notes: 'Compra do mês' });
    expect(isRecurringTransaction(tx)).toBe(false);
    expect(getRecurringProgressInfo(tx)).toBeNull();
  });

  it('calcula subtotais com precisão de centavos sem misturar entradas e saídas', () => {
    const totals = calculateFilteredTotals([
      buildTx({ id: '1', type: 'EXPENSE', amount: 0.1 }),
      buildTx({ id: '2', type: 'EXPENSE', amount: 0.2 }),
      buildTx({ id: '3', type: 'INCOME', amount: 1500.5 }),
      buildTx({ id: '4', type: 'TRANSFER', amount: 500 }),
    ]);

    expect(totals).toEqual({
      count: 4,
      incomeTotal: 1500.5,
      expenseTotal: 0.3,
      netTotal: 1500.2,
    });
  });
});
