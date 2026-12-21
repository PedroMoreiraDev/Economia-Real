import { describe, it, expect } from 'vitest';
import { Category, Transaction } from '../types/financial';
import { getDefaultSortDirection, sortStatementTransactions } from './statementSort';

const CATEGORIES: Category[] = [
  { id: 'cat-moradia', name: 'Moradia', systemDefault: true, createdAt: '2026-01-01T00:00:00Z' },
  { id: 'cat-alim', name: 'Alimentação', systemDefault: true, createdAt: '2026-01-01T00:00:00Z' },
  { id: 'cat-transp', name: 'Transporte', systemDefault: true, createdAt: '2026-01-01T00:00:00Z' },
];

const SAMPLE_TXS: Transaction[] = [
  {
    id: 'tx-1',
    type: 'EXPENSE',
    amount: 1400.0,
    accrualDate: '2027-01-10',
    description: 'Aluguel',
    categoryId: 'cat-moradia',
    status: 'COMPLETED',
    origin: 'MANUAL',
    createdAt: '2027-01-10T10:00:00Z',
  },
  {
    id: 'tx-2',
    type: 'EXPENSE',
    amount: 49.9,
    accrualDate: '2027-01-02',
    description: 'Água mineral',
    categoryId: 'cat-alim',
    status: 'COMPLETED',
    origin: 'MANUAL',
    createdAt: '2027-01-02T09:00:00Z',
  },
  {
    id: 'tx-3',
    type: 'INCOME',
    amount: 3500.5,
    accrualDate: '2027-01-15',
    description: 'Salário',
    categoryId: undefined,
    status: 'COMPLETED',
    origin: 'MANUAL',
    createdAt: '2027-01-15T08:00:00Z',
  },
  {
    id: 'tx-4',
    type: 'EXPENSE',
    amount: 49.95,
    accrualDate: '2027-01-10',
    description: 'uber parcela 10',
    categoryId: 'cat-transp',
    status: 'COMPLETED',
    origin: 'OFX_IMPORT',
    createdAt: '2027-01-10T12:00:00Z',
  },
  {
    id: 'tx-5',
    type: 'EXPENSE',
    amount: 120.0,
    accrualDate: '2027-01-05',
    description: 'Uber parcela 2',
    categoryId: 'cat-transp',
    status: 'COMPLETED',
    origin: 'OFX_IMPORT',
    createdAt: '2027-01-05T12:00:00Z',
  },
];

describe('statementSort', () => {
  it('define direção padrão intuitiva por coluna', () => {
    expect(getDefaultSortDirection('date')).toBe('desc');
    expect(getDefaultSortDirection('amount')).toBe('desc');
    expect(getDefaultSortDirection('description')).toBe('asc');
    expect(getDefaultSortDirection('category')).toBe('asc');
  });

  it('ordena por data ascendente e descendente sem mutar o array original', () => {
    const originalIds = SAMPLE_TXS.map((t) => t.id);

    const desc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'date', 'desc');
    expect(desc.map((t) => t.id)).toEqual(['tx-3', 'tx-4', 'tx-1', 'tx-5', 'tx-2']);

    const asc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'date', 'asc');
    expect(asc.map((t) => t.id)).toEqual(['tx-2', 'tx-5', 'tx-1', 'tx-4', 'tx-3']);

    expect(SAMPLE_TXS.map((t) => t.id)).toEqual(originalIds);
  });

  it('ordena por descrição respeitando acentos pt-BR, case-insensitive e números naturais', () => {
    const asc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'description', 'asc');
    expect(asc.map((t) => t.description)).toEqual([
      'Água mineral',
      'Aluguel',
      'Salário',
      'Uber parcela 2',
      'uber parcela 10',
    ]);

    const desc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'description', 'desc');
    expect(desc.map((t) => t.description)).toEqual([
      'uber parcela 10',
      'Uber parcela 2',
      'Salário',
      'Aluguel',
      'Água mineral',
    ]);
  });

  it('ordena por categoria A-Z mantendo sem categoria ao final em asc e no início em desc', () => {
    const asc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'category', 'asc');
    expect(asc.map((t) => t.id)).toEqual(['tx-2', 'tx-1', 'tx-4', 'tx-5', 'tx-3']);

    const desc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'category', 'desc');
    expect(desc.map((t) => t.id)).toEqual(['tx-3', 'tx-4', 'tx-5', 'tx-1', 'tx-2']);
  });

  it('ordena por valor respeitando centavos em ordem crescente e decrescente', () => {
    const desc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'amount', 'desc');
    expect(desc.map((t) => t.amount)).toEqual([3500.5, 1400, 120, 49.95, 49.9]);

    const asc = sortStatementTransactions(SAMPLE_TXS, CATEGORIES, 'amount', 'asc');
    expect(asc.map((t) => t.amount)).toEqual([49.9, 49.95, 120, 1400, 3500.5]);
  });
});
