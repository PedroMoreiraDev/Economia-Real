import React from 'react';
import { Calendar, ChevronLeft, ChevronRight, RefreshCw, CreditCard, CalendarCheck2 } from 'lucide-react';
import { AccountingBasis } from '../../types/financial';

export interface MonthSelectorProps {
  selectedMonth: string;
  isCurrentMonth: boolean;
  accountingBasis: AccountingBasis;
  onChangeAccountingBasis: (basis: AccountingBasis) => void;
  formatMonthLabel: (month: string) => string;
  getCurrentMonthStr: () => string;
  onPrevMonth: () => void;
  onNextMonth: () => void;
  onCurrentMonth: () => void;
  onSelectMonthInput: (e: React.ChangeEvent<HTMLInputElement>) => void;
}

export const MonthSelector: React.FC<MonthSelectorProps> = ({
  selectedMonth,
  isCurrentMonth,
  accountingBasis,
  onChangeAccountingBasis,
  formatMonthLabel,
  getCurrentMonthStr,
  onPrevMonth,
  onNextMonth,
  onCurrentMonth,
  onSelectMonthInput,
}) => {
  return (
    <div className="card-duo p-4 sm:p-5 space-y-4">
      <div className="flex flex-col md:flex-row items-center justify-between gap-4">
        {/* Lado Esquerdo: Identificação do Mês Ativo */}
        <div className="flex items-center gap-3.5 w-full md:w-auto">
          <div className="h-12 w-12 rounded-xl bg-[#102D25] border border-[#D4A94F]/40 text-[#D4A94F] flex items-center justify-center shadow-xs shrink-0">
            <Calendar className="h-6 w-6 stroke-[2.2]" />
          </div>
          <div>
            <div className="flex items-center gap-2 flex-wrap">
              <span className="text-[11px] font-bold uppercase text-[#526B61] dark:text-[#9AB3A8] tracking-wider">
                Período de Referência
              </span>
              {isCurrentMonth ? (
                <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#78C6A3] border border-[#1C4939]/25 dark:border-[#2B6B54] flex items-center gap-1">
                  <span className="w-1.5 h-1.5 rounded-full bg-[#1C4939] dark:bg-[#D4A94F] animate-pulse" />
                  Mês Atual
                </span>
              ) : selectedMonth < getCurrentMonthStr() ? (
                <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#EFECE3] dark:bg-[#16382E] text-[#355248] dark:text-[#B8C7C0] border border-[#D5CFC0] dark:border-[#214E3E]">
                  Histórico
                </span>
              ) : (
                <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#F7EFE0] dark:bg-[#16382E] text-[#102D25] dark:text-[#D4A94F] border border-[#D4A94F]/40">
                  Projeção Futura
                </span>
              )}
            </div>
            <h2 className="text-xl sm:text-2xl font-extrabold text-[#102D25] dark:text-[#E8E4D9] tracking-tight capitalize">
              {formatMonthLabel(selectedMonth)}
            </h2>
          </div>
        </div>

        {/* Lado Direito: Controles de Navegação */}
        <div className="flex items-center justify-between sm:justify-end gap-1.5 sm:gap-2 w-full md:w-auto">
          <button
            type="button"
            onClick={onPrevMonth}
            className="btn-duo btn-duo-white text-xs px-2.5 sm:px-3 py-2 flex items-center gap-1 sm:gap-1.5 shrink-0"
            title="Voltar para o mês anterior"
          >
            <ChevronLeft className="h-4 w-4 stroke-[2.5] text-[#102D25] dark:text-[#E8E4D9]" />
            <span className="hidden sm:inline">Mês Anterior</span>
          </button>

          <div className="relative flex-1 sm:flex-initial">
            <input
              type="month"
              value={selectedMonth}
              onChange={onSelectMonthInput}
              aria-label="Escolher mês e ano de referência"
              className="btn-duo btn-duo-white text-xs font-extrabold px-2.5 sm:px-3 py-1.5 cursor-pointer text-[#102D25] dark:text-[#E8E4D9] hover:border-[#1C4939] dark:hover:border-[#D4A94F] rounded-xl focus:outline-none focus:border-[#1C4939] w-full text-center font-numeric"
              title="Clique para escolher qualquer mês e ano diretamente"
            />
          </div>

          <button
            type="button"
            onClick={onNextMonth}
            className="btn-duo btn-duo-white text-xs px-2.5 sm:px-3 py-2 flex items-center gap-1 sm:gap-1.5 shrink-0"
            title="Avançar para o próximo mês"
          >
            <span className="hidden sm:inline">Próximo Mês</span>
            <ChevronRight className="h-4 w-4 stroke-[2.5] text-[#102D25] dark:text-[#E8E4D9]" />
          </button>

          {!isCurrentMonth && (
            <button
              type="button"
              onClick={onCurrentMonth}
              className="btn-duo btn-duo-blue text-xs px-2.5 sm:px-3.5 py-2 flex items-center gap-1 sm:gap-1.5 animate-fadeIn shrink-0"
              title="Voltar para o mês atual"
            >
              <RefreshCw className="h-3.5 w-3.5 stroke-[2.5]" />
              <span className="hidden xs:inline sm:inline">Mês Atual</span>
            </button>
          )}
        </div>
      </div>

      {/* Barra de Visão Contábil: Por Fatura (Caixa) vs. Por Compra (Competência) */}
      <div className="pt-3 border-t border-[#E2DDD0] dark:border-[#214E3E] flex flex-col sm:flex-row sm:items-center justify-between gap-2.5">
        <div
          role="group"
          aria-label="Escolher regime de visualização financeira"
          className="inline-flex p-1 rounded-xl bg-[#EFECE3] dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] self-start"
        >
          <button
            type="button"
            onClick={() => onChangeAccountingBasis('CASH')}
            aria-pressed={accountingBasis === 'CASH'}
            className={`px-3 py-1.5 rounded-lg text-xs font-extrabold transition-all flex items-center gap-1.5 ${
              accountingBasis === 'CASH'
                ? 'bg-[#102D25] text-[#D4A94F] shadow-xs border border-[#D4A94F]/35'
                : 'text-[#355248] dark:text-[#9AB3A8] hover:text-[#102D25] dark:hover:text-[#E8E4D9]'
            }`}
          >
            <CreditCard className="h-3.5 w-3.5 shrink-0" />
            <span>Por Fatura (Caixa)</span>
          </button>
          <button
            type="button"
            onClick={() => onChangeAccountingBasis('ACCRUAL')}
            aria-pressed={accountingBasis === 'ACCRUAL'}
            className={`px-3 py-1.5 rounded-lg text-xs font-extrabold transition-all flex items-center gap-1.5 ${
              accountingBasis === 'ACCRUAL'
                ? 'bg-[#102D25] text-[#D4A94F] shadow-xs border border-[#D4A94F]/35'
                : 'text-[#355248] dark:text-[#9AB3A8] hover:text-[#102D25] dark:hover:text-[#E8E4D9]'
            }`}
          >
            <CalendarCheck2 className="h-3.5 w-3.5 shrink-0" />
            <span>Por Compra (Competência)</span>
          </button>
        </div>

        <p className="text-[11px] sm:text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] leading-snug">
          {accountingBasis === 'CASH'
            ? 'Exibindo o que vence no mês: compras no cartão entram na fatura do vencimento e PIX/débito na data real.'
            : 'Exibindo pela data exata da compra: ideal para comparar seu consumo real entre meses.'}
        </p>
      </div>
    </div>
  );
};
