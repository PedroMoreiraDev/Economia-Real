export type AccountType = 'CHECKING' | 'SAVINGS' | 'INVESTMENT' | 'CASH';

export interface Account {
  id: string;
  name: string;
  type: AccountType;
  initialBalance: number;
  currentBalance?: number;
  currency: string;
  active: boolean;
  createdAt: string;
}

export interface CreateAccountPayload {
  name: string;
  type: AccountType;
  initialBalance?: number;
}

export interface UpdateAccountPayload {
  name: string;
  type: AccountType;
  initialBalance?: number;
  targetCurrentBalance?: number;
}

export interface Category {
  id: string;
  name: string;
  icon?: string;
  colorHex?: string;
  systemDefault: boolean;
  createdAt: string;
}

export interface CreateCategoryPayload {
  name: string;
  icon?: string;
  colorHex?: string;
}

export type TransactionType = 'INCOME' | 'EXPENSE' | 'TRANSFER' | 'INVOICE_PAYMENT';
export type TransactionStatus = 'PENDING' | 'COMPLETED' | 'REFUNDED';
export type TransactionOrigin = 'MANUAL' | 'CSV_IMPORT' | 'OFX_IMPORT' | 'EXCEL_IMPORT' | 'AI_TEXT' | 'AI_AUDIO';
export type AccountingBasis = 'CASH' | 'ACCRUAL';

export interface Transaction {
  id: string;
  type: TransactionType;
  amount: number;
  accrualDate: string;
  settlementDate?: string;
  description: string;
  accountId?: string;
  destinationAccountId?: string;
  invoiceId?: string;
  categoryId?: string;
  status: TransactionStatus;
  origin: TransactionOrigin;
  notes?: string;
  createdAt: string;
  recurringCurrent?: number;
  recurringTotal?: number;
  recurringRemaining?: number;
}

export interface CreateTransactionPayload {
  type: TransactionType;
  amount: number;
  accrualDate: string;
  settlementDate?: string;
  description: string;
  accountId?: string;
  destinationAccountId?: string;
  categoryId?: string;
  notes?: string;
  replicateMonths?: number;
}

export interface UpdateTransactionPayload {
  type: TransactionType;
  amount: number;
  accrualDate: string;
  settlementDate?: string;
  description: string;
  accountId?: string;
  destinationAccountId?: string;
  categoryId?: string;
  notes?: string;
  updateFutureRecurring?: boolean;
  replicateMonths?: number;
}

export interface FinancialSummary {
  totalIncome: number;
  totalExpense: number;
  netSavings: number;
  totalAccountBalance: number;
  openInvoicesTotal?: number;
  availableBalance?: number;
  transactionCount: number;
  accountingBasis?: AccountingBasis;
}
