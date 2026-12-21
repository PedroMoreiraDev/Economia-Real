import { Category, Transaction } from '../types/financial';

export type StatementSortField = 'date' | 'description' | 'category' | 'amount';
export type SortDirection = 'asc' | 'desc';

const PT_BR_COLLATOR = new Intl.Collator('pt-BR', {
  sensitivity: 'base',
  numeric: true,
});

export function getDefaultSortDirection(field: StatementSortField): SortDirection {
  return field === 'date' || field === 'amount' ? 'desc' : 'asc';
}

function compareDateDesc(a: Transaction, b: Transaction): number {
  const dateA = a.accrualDate || '';
  const dateB = b.accrualDate || '';
  if (dateA !== dateB) {
    return dateB.localeCompare(dateA);
  }
  const createdA = a.createdAt || '';
  const createdB = b.createdAt || '';
  if (createdA !== createdB) {
    return createdB.localeCompare(createdA);
  }
  return a.id.localeCompare(b.id);
}

export function sortStatementTransactions(
  transactions: Transaction[],
  categories: Category[],
  field: StatementSortField,
  direction: SortDirection
): Transaction[] {
  if (transactions.length <= 1) {
    return [...transactions];
  }

  const categoryNameById = new Map<string, string>();
  for (const cat of categories) {
    categoryNameById.set(cat.id, cat.name);
  }

  const dirMultiplier = direction === 'asc' ? 1 : -1;

  return [...transactions].sort((a, b) => {
    let comparison = 0;

    switch (field) {
      case 'date': {
        const dateA = a.accrualDate || '';
        const dateB = b.accrualDate || '';
        comparison = dateA.localeCompare(dateB);
        if (comparison === 0) {
          const createdA = a.createdAt || '';
          const createdB = b.createdAt || '';
          comparison = createdA.localeCompare(createdB);
        }
        break;
      }

      case 'description': {
        comparison = PT_BR_COLLATOR.compare(
          (a.description || '').trim(),
          (b.description || '').trim()
        );
        break;
      }

      case 'category': {
        const nameA = a.categoryId ? categoryNameById.get(a.categoryId) || '' : '';
        const nameB = b.categoryId ? categoryNameById.get(b.categoryId) || '' : '';
        const aMissing = nameA.length === 0;
        const bMissing = nameB.length === 0;

        if (aMissing !== bMissing) {
          // Mantém itens sem categoria agrupados no final em ordem ascendente (e no início em descendente)
          comparison = aMissing ? 1 : -1;
        } else if (!aMissing) {
          comparison = PT_BR_COLLATOR.compare(nameA, nameB);
        }
        break;
      }

      case 'amount': {
        const amountA = Math.abs(Number(a.amount) || 0);
        const amountB = Math.abs(Number(b.amount) || 0);
        comparison = amountA - amountB;
        break;
      }
    }

    if (comparison !== 0) {
      return comparison * dirMultiplier;
    }

    return compareDateDesc(a, b);
  });
}
