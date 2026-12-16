import React from 'react';
import { Calendar, ChevronLeft, ChevronRight, RefreshCw, Receipt } from 'lucide-react';
import { TransactionDateMode } from '../../types/financial';

export interface MonthSelectorProps {
  selectedMonth: string;
  isCurrentMonth: boolean;
  dateMode: TransactionDateMode;
  onChangeDateMode: (mode: TransactionDateMode) => void;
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
  dateMode,
  onChangeDateMode,
  formatMonthLabel,
  getCurrentMonthStr,
  onPrevMonth,
  onNextMonth,
  onCurrentMonth,
  onSelectMonthInput,
}) => {
  return (
    <div id="tour-month-selector" className="card-duo p-4 sm:p-5 flex flex-col md:flex-row items-center justify-between gap-4">
      
      {/* Lado Esquerdo: Identificação do Mês Ativo */}
      <div className="flex items-center gap-3.5 w-full md:w-auto">
        <div className="h-12 w-12 rounded-xl bg-[#102D25] border border-[#D4A94F]/40 text-[#D4A94F] flex items-center justify-center shadow-xs shrink-0">
          <Calendar className="h-6 w-6 stroke-[2.2]" />
        </div>
        <div>
          <div className="flex items-center gap-2">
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

      {/* Lado Direito: Alternância de Critério de Data + Navegação */}
      <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-end gap-2.5 w-full md:w-auto">
        {/* Seletor discreto: Vencimento da Fatura (padrão) vs. Data do Gasto */}
        <div
          className="inline-flex items-center p-1 rounded-xl bg-[#EFECE3] dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] self-start sm:self-auto"
          role="group"
          aria-label="Critério de visualização por data"
        >
          <button
            type="button"
            onClick={() => onChangeDateMode('SETTLEMENT')}
            title="Agrupa compras de cartão pelo mês de vencimento da fatura (padrão)"
            className={`px-2.5 py-1.5 rounded-lg text-[11px] font-extrabold inline-flex items-center gap-1.5 transition-all whitespace-nowrap ${
              dateMode === 'SETTLEMENT'
                ? 'bg-[#102D25] text-[#FAF8F4] shadow-xs'
                : 'text-[#355248] dark:text-[#9AB3A8] hover:text-[#102D25] dark:hover:text-[#FAF8F4]'
            }`}
          >
            <Receipt className="h-3 w-3 shrink-0" />
            <span>Venc. da Fatura</span>
          </button>
          <button
            type="button"
            onClick={() => onChangeDateMode('ACCRUAL')}
            title="Agrupa lançamentos pelo dia em que a compra ou gasto aconteceu"
            className={`px-2.5 py-1.5 rounded-lg text-[11px] font-extrabold inline-flex items-center gap-1.5 transition-all whitespace-nowrap ${
              dateMode === 'ACCRUAL'
                ? 'bg-[#102D25] text-[#FAF8F4] shadow-xs'
                : 'text-[#355248] dark:text-[#9AB3A8] hover:text-[#102D25] dark:hover:text-[#FAF8F4]'
            }`}
          >
            <Calendar className="h-3 w-3 shrink-0" />
            <span>Data do Gasto</span>
          </button>
        </div>

        <div className="flex items-center justify-between sm:justify-end gap-1.5 sm:gap-2">
        <button
          type="button"
          onClick={onPrevMonth}
          className="btn-duo btn-duo-white text-xs px-2.5 sm:px-3 py-2 flex items-center gap-1 sm:gap-1.5 shrink-0"
          title="Voltar para o mês anterior"
        >
          <ChevronLeft className="h-4 w-4 stroke-[2.5] text-[#102D25] dark:text-[#E8E4D9]" />
          <span className="hidden sm:inline">Mês Anterior</span>
        </button>

        {/* Input de Seleção Direta de Mês / Ano */}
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
    </div>
  );
};
