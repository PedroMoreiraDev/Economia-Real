import React from 'react';
import { Landmark, Plus, SlidersHorizontal, Wallet, PiggyBank, TrendingUp } from 'lucide-react';
import { Account, AccountType } from '../types/financial';

interface AccountsWidgetProps {
  accounts: Account[];
  formatValue: (amount: number) => string;
  onOpenNewAccount: () => void;
  onEditAccount: (account: Account) => void;
}

const ACCOUNT_TYPE_META: Record<AccountType, { label: string; icon: React.ComponentType<{ className?: string }> }> = {
  CHECKING: { label: 'Conta Corrente', icon: Landmark },
  SAVINGS: { label: 'Poupança', icon: PiggyBank },
  INVESTMENT: { label: 'Investimentos', icon: TrendingUp },
  CASH: { label: 'Carteira', icon: Wallet },
};

export const AccountsWidget: React.FC<AccountsWidgetProps> = ({
  accounts,
  formatValue,
  onOpenNewAccount,
  onEditAccount,
}) => {
  const activeAccounts = accounts.filter((a) => a.active);
  const totalBalance = activeAccounts.reduce(
    (sum, acc) => sum + (acc.currentBalance ?? acc.initialBalance ?? 0),
    0
  );

  return (
    <div id="bank-accounts-widget" className="card-duo p-5 sm:p-6 space-y-4">
      {/* Cabeçalho */}
      <div className="flex items-center justify-between border-b border-[#E2DDD0] dark:border-[#214E3E] pb-3">
        <div className="flex items-center gap-2 min-w-0">
          <Landmark className="h-5 w-5 text-[#1C4939] dark:text-[#D4A94F] stroke-[2.4] shrink-0" />
          <div className="min-w-0">
            <h2 className="text-base font-extrabold text-[#102D25] dark:text-[#FAF8F4] truncate">
              Contas Bancárias
            </h2>
            <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8] truncate">
              {activeAccounts.length > 0
                ? `Saldo consolidado: ${formatValue(totalBalance)}`
                : 'Informe o saldo real do seu banco'}
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={onOpenNewAccount}
          className="btn-duo btn-duo-white text-xs px-2.5 py-1.5 flex items-center gap-1 shrink-0"
          title="Cadastrar nova conta bancária"
        >
          <Plus className="h-3.5 w-3.5 text-[#1C4939] dark:text-[#D4A94F] stroke-[2.8]" />
          <span>Nova</span>
        </button>
      </div>

      {activeAccounts.length === 0 ? (
        <div className="p-5 rounded-2xl border-2 border-dashed border-[#D5CFC0] dark:border-[#214E3E] bg-[#FAF8F4]/70 dark:bg-[#0A1D17] text-center space-y-2.5">
          <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
            Cadastre sua conta bancária e informe quanto tem hoje para acompanhar seu Saldo Livre Real com precisão.
          </p>
          <button
            type="button"
            onClick={onOpenNewAccount}
            className="btn-duo btn-duo-green text-xs px-3.5 py-2 inline-flex items-center gap-1.5"
          >
            <Plus className="h-3.5 w-3.5" />
            <span>Cadastrar Conta</span>
          </button>
        </div>
      ) : (
        <div className="space-y-2.5">
          {activeAccounts.map((acc) => {
            const meta = ACCOUNT_TYPE_META[acc.type] ?? ACCOUNT_TYPE_META.CHECKING;
            const Icon = meta.icon;
            const balance = acc.currentBalance ?? acc.initialBalance ?? 0;

            return (
              <div
                key={acc.id}
                className="p-3.5 rounded-2xl bg-[#FAF8F4] dark:bg-[#0A1D17] border border-[#E2DDD0] dark:border-[#214E3E] flex items-center justify-between gap-3 transition-colors hover:border-[#1C4939]/50 dark:hover:border-[#D4A94F]/50"
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <div className="h-9 w-9 rounded-xl bg-[#E6EFEA] dark:bg-[#16382E] border border-[#1C4939]/20 dark:border-[#2B6B54] text-[#1C4939] dark:text-[#78C6A3] flex items-center justify-center shrink-0">
                    <Icon className="h-4 w-4 stroke-[2.2]" />
                  </div>
                  <div className="min-w-0">
                    <p className="text-xs sm:text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4] truncate">
                      {acc.name}
                    </p>
                    <p className="text-[10px] font-semibold text-[#526B61] dark:text-[#9AB3A8]">
                      {meta.label}
                    </p>
                  </div>
                </div>

                <div className="flex items-center gap-2 shrink-0">
                  <div className="text-right">
                    <p
                      className={`text-xs sm:text-sm font-extrabold font-numeric ${
                        balance >= 0
                          ? 'text-[#1C4939] dark:text-[#78C6A3]'
                          : 'text-[#B93838] dark:text-rose-400'
                      }`}
                    >
                      {formatValue(balance)}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => onEditAccount(acc)}
                    title={`Ajustar saldo real da conta ${acc.name}`}
                    className="px-2.5 py-1.5 rounded-xl bg-white dark:bg-[#102D25] hover:bg-[#E6EFEA] dark:hover:bg-[#16382E] text-[#102D25] dark:text-[#D4A94F] border border-[#D5CFC0] dark:border-[#214E3E] text-[11px] font-extrabold inline-flex items-center gap-1 transition-colors"
                  >
                    <SlidersHorizontal className="h-3 w-3 stroke-[2.4]" />
                    <span className="hidden sm:inline">Ajustar</span>
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
