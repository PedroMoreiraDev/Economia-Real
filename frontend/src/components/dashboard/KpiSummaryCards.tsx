import React, { useState } from 'react';
import { ArrowUpRight, ArrowDownLeft, Target, TrendingUp, Wallet, Info, CreditCard, Landmark, ShieldCheck } from 'lucide-react';
import { AccountingBasis, FinancialSummary } from '../../types/financial';

interface KpiSummaryCardsProps {
  summary: FinancialSummary;
  incomeCount: number;
  effectiveGlobalLimit: number;
  accountingBasis?: AccountingBasis;
  hasAccounts?: boolean;
  onAdjustAccountBalance?: () => void;
  onOpenCardsTab?: () => void;
  formatValue: (amount: number) => string;
}

interface KpiTooltipProps {
  text: string;
  align?: 'left' | 'center' | 'right';
}

const KpiTooltip: React.FC<KpiTooltipProps> = ({ text, align = 'center' }) => {
  const [isOpen, setIsOpen] = useState(false);

  const alignClasses = {
    left: 'left-0 sm:left-1/2 sm:-translate-x-1/2',
    center: 'left-1/2 -translate-x-1/2',
    right: 'right-0 sm:left-1/2 sm:-translate-x-1/2',
  }[align];

  const arrowAlignClasses = {
    left: 'left-3 sm:left-1/2 sm:-translate-x-1/2',
    center: 'left-1/2 -translate-x-1/2',
    right: 'right-3 sm:left-1/2 sm:-translate-x-1/2',
  }[align];

  return (
    <div
      className="relative inline-flex items-center"
      onMouseEnter={() => setIsOpen(true)}
      onMouseLeave={() => setIsOpen(false)}
    >
      <button
        type="button"
        aria-label="Ver explicação desta métrica"
        onClick={(e) => {
          e.stopPropagation();
          setIsOpen((prev) => !prev);
        }}
        className="text-[#526B61] dark:text-[#9AB3A8] opacity-60 hover:opacity-100 focus:opacity-100 p-0.5 rounded-full hover:bg-[#1C4939]/10 dark:hover:bg-white/10 transition-all cursor-help focus:outline-hidden"
      >
        <Info className="h-3 w-3 sm:h-3.5 sm:w-3.5 stroke-[2.2]" />
      </button>

      {isOpen && (
        <div
          role="tooltip"
          className={`absolute top-full mt-2 z-50 ${alignClasses} w-48 sm:w-60 p-2.5 rounded-xl bg-[#0D241E] text-[#E8E4D9] text-[11px] leading-relaxed font-medium shadow-2xl border border-[#D4A94F]/35 backdrop-blur-md transition-all animate-in fade-in zoom-in-95 duration-150`}
        >
          <div className="relative z-10">{text}</div>
          <div
            className={`absolute -top-1 ${arrowAlignClasses} w-2.5 h-2.5 bg-[#0D241E] border-t border-l border-[#D4A94F]/35 rotate-45 z-0`}
          />
        </div>
      )}
    </div>
  );
};

export const KpiSummaryCards: React.FC<KpiSummaryCardsProps> = ({
  summary,
  incomeCount,
  effectiveGlobalLimit,
  accountingBasis = 'CASH',
  hasAccounts = false,
  onAdjustAccountBalance,
  onOpenCardsTab,
  formatValue,
}) => {
  const netBalance = summary.totalIncome - summary.totalExpense;
  const openInvoices = summary.openInvoicesTotal ?? 0;
  const accountBalance = summary.totalAccountBalance ?? 0;
  const availableBalance = summary.availableBalance ?? (accountBalance - openInvoices);
  const showPatrimonyStrip = openInvoices > 0 || accountBalance !== 0 || hasAccounts;

  return (
    <div className="space-y-3 sm:space-y-4">
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-4 lg:gap-5">
        {/* 1. Receitas Totais */}
        <div className="card-duo card-duo-interactive p-3.5 sm:p-5 space-y-1.5 sm:space-y-2.5 group">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 min-w-0">
              <span className="text-[10px] sm:text-[11px] font-extrabold uppercase text-[#526B61] dark:text-[#9AB3A8] tracking-wider truncate">
                Entradas
              </span>
              <KpiTooltip
                text="Total de receitas e rendas recebidas ou previstas no mês (salários, rendas e extras)."
                align="left"
              />
            </div>
            <div className="h-8 w-8 sm:h-10 sm:w-10 rounded-xl bg-[#E6EFEA] dark:bg-[#16382E] border border-[#1C4939]/25 dark:border-[#2B6B54] text-[#1C4939] dark:text-[#78C6A3] flex items-center justify-center shadow-2xs group-hover:scale-105 transition-transform shrink-0">
              <ArrowUpRight className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.5]" />
            </div>
          </div>
          <p className="text-base sm:text-2xl lg:text-3xl font-extrabold text-[#1C4939] dark:text-[#78C6A3] tracking-tight font-numeric truncate">
            {formatValue(summary.totalIncome)}
          </p>
          <div className="flex items-center justify-between text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
            <span className="hidden sm:inline">Total recebido</span>
            <span className="text-[9px] sm:text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#78C6A3] border border-[#1C4939]/20 dark:border-[#2B6B54]">
              +{incomeCount} entrada(s)
            </span>
          </div>
        </div>

        {/* 2. Despesas de Consumo */}
        <div className="card-duo card-duo-interactive p-3.5 sm:p-5 space-y-1.5 sm:space-y-2.5 group">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 min-w-0">
              <span className="text-[10px] sm:text-[11px] font-extrabold uppercase text-[#526B61] dark:text-[#9AB3A8] tracking-wider truncate">
                Despesas
              </span>
              <KpiTooltip
                text={
                  accountingBasis === 'CASH'
                    ? 'Total a sair do bolso neste mês: contas no débito/PIX + compras nas faturas que vencem neste mês. Pagamentos de fatura não duplicam.'
                    : 'Total de compras e contas contratadas exatamente dentro deste mês (data da compra).'
                }
                align="right"
              />
            </div>
            <div className="h-8 w-8 sm:h-10 sm:w-10 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800/70 text-[#B93838] dark:text-rose-400 flex items-center justify-center shadow-2xs group-hover:scale-105 transition-transform shrink-0">
              <ArrowDownLeft className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.5]" />
            </div>
          </div>
          <p className="text-base sm:text-2xl lg:text-3xl font-extrabold text-[#B93838] dark:text-rose-400 tracking-tight font-numeric truncate">
            {formatValue(summary.totalExpense)}
          </p>
          <div className="flex items-center justify-between text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] gap-1">
            <span className="hidden sm:inline truncate">
              {accountingBasis === 'CASH' ? 'Faturas + contas' : 'Data da compra'}
            </span>
            {summary.totalIncome > 0 ? (
              <span className="text-[9px] sm:text-[10px] font-bold px-2 py-0.5 rounded-md bg-rose-50 dark:bg-rose-900/40 text-[#B93838] dark:text-rose-300 border border-rose-200 dark:border-rose-700/60 shrink-0">
                {Math.round((summary.totalExpense / summary.totalIncome) * 100)}% da receita
              </span>
            ) : (
              <span className="text-[9px] sm:text-[10px] font-semibold text-[#526B61] dark:text-[#9AB3A8]">
                {accountingBasis === 'CASH' ? 'Caixa' : 'Competência'}
              </span>
            )}
          </div>
        </div>

        {/* 3. Orçamento Restante / Economia */}
        <div className="card-duo card-duo-interactive p-3.5 sm:p-5 space-y-1.5 sm:space-y-2.5 group">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 min-w-0 mr-1">
              <span className="text-[10px] sm:text-[11px] font-extrabold uppercase text-[#526B61] dark:text-[#9AB3A8] tracking-wider truncate">
                {effectiveGlobalLimit > 0 ? 'Orçamento Restante' : 'Economia do Mês'}
              </span>
              <KpiTooltip
                text={
                  effectiveGlobalLimit > 0
                    ? 'Quanto você ainda pode gastar antes de atingir o limite estipulado no mês (Cálculo: Meta de Gastos − Despesas).'
                    : 'Saldo financeiro economizado no período quando não há meta cadastrada (Cálculo: Entradas − Despesas).'
                }
                align="left"
              />
            </div>
            <div
              className={`h-8 w-8 sm:h-10 sm:w-10 rounded-xl border flex items-center justify-center shadow-2xs group-hover:scale-105 transition-transform shrink-0 ${
                effectiveGlobalLimit > 0
                  ? effectiveGlobalLimit - summary.totalExpense >= 0
                    ? 'bg-[#F7EFE0] dark:bg-[#16382E] border-[#D4A94F]/50 text-[#102D25] dark:text-[#D4A94F]'
                    : 'bg-rose-50 dark:bg-rose-950/60 border-rose-200 dark:border-rose-800 text-[#B93838] dark:text-rose-400'
                  : 'bg-[#F7EFE0] dark:bg-[#16382E] border-[#D4A94F]/50 text-[#102D25] dark:text-[#D4A94F]'
              }`}
            >
              {effectiveGlobalLimit > 0 ? (
                <Target className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.5]" />
              ) : (
                <TrendingUp className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.5]" />
              )}
            </div>
          </div>
          {effectiveGlobalLimit > 0 ? (
            <>
              <p
                className={`text-base sm:text-2xl lg:text-3xl font-extrabold tracking-tight font-numeric truncate ${
                  effectiveGlobalLimit - summary.totalExpense >= 0
                    ? 'text-[#102D25] dark:text-[#D4A94F]'
                    : 'text-[#B93838] dark:text-rose-400'
                }`}
              >
                {formatValue(effectiveGlobalLimit - summary.totalExpense)}
              </p>
              <div className="space-y-1">
                <div className="h-1.5 w-full bg-[#E2DDD0] dark:bg-[#0A1D17] rounded-full overflow-hidden border border-[#D5CFC0] dark:border-[#214E3E]">
                  <div
                    className={`h-full rounded-full transition-all ${
                      summary.totalExpense >= effectiveGlobalLimit
                        ? 'bg-[#B93838]'
                        : summary.totalExpense >= effectiveGlobalLimit * 0.85
                          ? 'bg-[#D4A94F]'
                          : 'bg-[#1C4939] dark:bg-[#D4A94F]'
                    }`}
                    style={{ width: `${Math.min(100, Math.round((summary.totalExpense / effectiveGlobalLimit) * 100))}%` }}
                  />
                </div>
                <p className="text-[10px] sm:text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8] truncate flex items-center justify-between">
                  <span>
                    {effectiveGlobalLimit - summary.totalExpense >= 0
                      ? `Sobra da meta de ${formatValue(effectiveGlobalLimit)}`
                      : `Ultrapassou em ${formatValue(Math.abs(effectiveGlobalLimit - summary.totalExpense))}`}
                  </span>
                  <span className="opacity-75 text-[9px] font-normal hidden sm:inline">(Meta − Gastos)</span>
                </p>
              </div>
            </>
          ) : (
            <>
              <p
                className={`text-base sm:text-2xl lg:text-3xl font-extrabold tracking-tight font-numeric truncate ${
                  netBalance >= 0 ? 'text-[#102D25] dark:text-[#D4A94F]' : 'text-[#B93838] dark:text-rose-400'
                }`}
              >
                {formatValue(netBalance)}
              </p>
              <p className="text-[10px] sm:text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] truncate">
                Balanço livre no período
              </p>
            </>
          )}
        </div>

        {/* 4. Resultado do Mês (Fluxo Líquido) */}
        <div className="card-duo card-duo-interactive p-3.5 sm:p-5 space-y-1.5 sm:space-y-2.5 group">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 min-w-0">
              <span className="text-[10px] sm:text-[11px] font-extrabold uppercase text-[#526B61] dark:text-[#9AB3A8] tracking-wider truncate">
                Resultado do Mês
              </span>
              <KpiTooltip
                text="Fluxo financeiro líquido do período (Entradas − Despesas). Veja o saldo bancário e faturas em aberto na barra patrimonial abaixo."
                align="right"
              />
            </div>
            <div className="h-8 w-8 sm:h-10 sm:w-10 rounded-xl bg-[#102D25] text-[#D4A94F] border border-[#D4A94F]/40 flex items-center justify-center shadow-2xs group-hover:scale-105 transition-transform shrink-0">
              <Wallet className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.4]" />
            </div>
          </div>
          <p
            className={`text-base sm:text-2xl lg:text-3xl font-extrabold tracking-tight font-numeric truncate ${
              netBalance >= 0 ? 'text-[#102D25] dark:text-[#E8E4D9]' : 'text-[#B93838] dark:text-rose-400'
            }`}
          >
            {formatValue(netBalance)}
          </p>
          <div className="flex items-center justify-between text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
            <span className="hidden sm:inline">Entradas − Despesas</span>
            {netBalance >= 0 ? (
              <span className="text-[9px] sm:text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#F7EFE0] dark:bg-[#16382E] text-[#102D25] dark:text-[#D4A94F] border border-[#D4A94F]/40">
                Superávit
              </span>
            ) : (
              <span className="text-[9px] sm:text-[10px] font-bold px-2 py-0.5 rounded-md bg-rose-50 dark:bg-rose-900/40 text-[#B93838] dark:text-rose-300 border border-rose-200 dark:border-rose-700/60">
                Déficit
              </span>
            )}
          </div>
        </div>
      </div>

      {/* Faixa Executiva de Posição Patrimonial: Saldo em Conta − Faturas em Aberto = Saldo Livre Real */}
      {showPatrimonyStrip && (
        <div className="rounded-2xl bg-[#102D25] text-[#FAF8F4] border border-[#D4A94F]/35 px-4 py-3 sm:px-5 sm:py-3.5 shadow-sm">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 sm:gap-4 items-center divide-y sm:divide-y-0 sm:divide-x divide-[#214E3E]">
            {/* 1. Saldo em Conta (Banco) */}
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2.5 min-w-0">
                <div className="h-9 w-9 rounded-xl bg-[#16382E] border border-[#2B6B54] text-[#78C6A3] flex items-center justify-center shrink-0">
                  <Landmark className="h-4 w-4 stroke-[2.2]" />
                </div>
                <div className="min-w-0">
                  <div className="flex items-center gap-1">
                    <span className="text-[10px] font-bold uppercase tracking-wider text-[#9AB3A8]">
                      Saldo em Conta
                    </span>
                    <KpiTooltip
                      text="Dinheiro efetivamente nas suas contas bancárias hoje (saldo inicial + entradas − saídas em conta − pagamentos de fatura efetivados até hoje)."
                      align="left"
                    />
                  </div>
                  <p className="text-sm sm:text-base font-extrabold text-[#FAF8F4] font-numeric truncate">
                    {formatValue(accountBalance)}
                  </p>
                </div>
              </div>
              {onAdjustAccountBalance && (
                <button
                  type="button"
                  onClick={onAdjustAccountBalance}
                  className="text-[11px] font-bold px-2.5 py-1 rounded-lg bg-[#1C4939] hover:bg-[#245B47] text-[#78C6A3] border border-[#2B6B54] transition-colors shrink-0"
                >
                  Ajustar saldo
                </button>
              )}
            </div>

            {/* 2. Faturas em Aberto */}
            <div className="pt-2.5 sm:pt-0 sm:pl-4 flex items-center justify-between gap-2">
              <div className="flex items-center gap-2.5 min-w-0">
                <div className="h-9 w-9 rounded-xl bg-[#16382E] border border-[#D4A94F]/40 text-[#D4A94F] flex items-center justify-center shrink-0">
                  <CreditCard className="h-4 w-4 stroke-[2.2]" />
                </div>
                <div className="min-w-0">
                  <div className="flex items-center gap-1">
                    <span className="text-[10px] font-bold uppercase tracking-wider text-[#9AB3A8]">
                      Faturas em Aberto
                    </span>
                    <KpiTooltip
                      text="Total em faturas de cartão de crédito ainda não pagas com vencimento até o mês selecionado. Parcelas de meses futuros consomem apenas o limite do cartão."
                      align="center"
                    />
                  </div>
                  <p className={`text-sm sm:text-base font-extrabold font-numeric truncate ${openInvoices > 0 ? 'text-[#D4A94F]' : 'text-[#9AB3A8]'}`}>
                    {openInvoices > 0 ? `− ${formatValue(openInvoices)}` : formatValue(0)}
                  </p>
                </div>
              </div>
              {onOpenCardsTab && (
                <button
                  type="button"
                  onClick={onOpenCardsTab}
                  className="text-[11px] font-bold px-2.5 py-1 rounded-lg bg-[#1C4939] hover:bg-[#245B47] text-[#D4A94F] border border-[#D4A94F]/35 transition-colors shrink-0"
                >
                  Ver faturas
                </button>
              )}
            </div>

            {/* 3. Saldo Livre Real */}
            <div className="pt-2.5 sm:pt-0 sm:pl-4 flex items-center justify-between sm:justify-start gap-3">
              <div className="flex items-center gap-2.5 min-w-0">
                <div className={`h-9 w-9 rounded-xl border flex items-center justify-center shrink-0 ${
                  availableBalance >= 0
                    ? 'bg-[#D4A94F]/15 border-[#D4A94F]/50 text-[#D4A94F]'
                    : 'bg-rose-950/60 border-rose-500/50 text-rose-300'
                }`}>
                  <ShieldCheck className="h-4 w-4 stroke-[2.2]" />
                </div>
                <div className="min-w-0">
                  <div className="flex items-center gap-1">
                    <span className="text-[10px] font-bold uppercase tracking-wider text-[#D4A94F]">
                      Saldo Livre Real
                    </span>
                    <KpiTooltip
                      text="Quanto realmente sobra para gastar ou investir após reservar o dinheiro das faturas abertas (Saldo em Conta − Faturas em Aberto)."
                      align="right"
                    />
                  </div>
                  <p className={`text-base sm:text-lg font-extrabold font-numeric truncate ${
                    availableBalance >= 0 ? 'text-[#78C6A3]' : 'text-rose-300'
                  }`}>
                    {formatValue(availableBalance)}
                  </p>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
