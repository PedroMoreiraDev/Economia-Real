import React, { useState, useRef, useEffect } from 'react';
import { Calendar, ChevronLeft, ChevronRight, RefreshCw, Receipt, CalendarClock, X } from 'lucide-react';
import { TransactionDateMode } from '../../types/financial';

export interface MonthSelectorProps {
  selectedMonth: string;
  isCurrentMonth: boolean;
  dateMode: TransactionDateMode;
  onChangeDateMode: (mode: TransactionDateMode) => void;
  invoiceClosingDay: number | null;
  onChangeInvoiceClosingDay: (day: number | null) => void;
  openInvoiceMonth: string;
  isCurrentMonthInvoiceClosed: boolean;
  formatMonthLabel: (month: string) => string;
  getCurrentMonthStr: () => string;
  onPrevMonth: () => void;
  onNextMonth: () => void;
  onCurrentMonth: () => void;
  onGoToOpenInvoice: () => void;
  onSelectMonthInput: (e: React.ChangeEvent<HTMLInputElement>) => void;
}

const DAYS_OF_MONTH = Array.from({ length: 31 }, (_, i) => i + 1);

export const MonthSelector: React.FC<MonthSelectorProps> = ({
  selectedMonth,
  isCurrentMonth,
  dateMode,
  onChangeDateMode,
  invoiceClosingDay,
  onChangeInvoiceClosingDay,
  openInvoiceMonth,
  isCurrentMonthInvoiceClosed,
  formatMonthLabel,
  getCurrentMonthStr,
  onPrevMonth,
  onNextMonth,
  onCurrentMonth,
  onGoToOpenInvoice,
  onSelectMonthInput,
}) => {
  const [isClosingPopoverOpen, setIsClosingPopoverOpen] = useState(false);
  const popoverRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!isClosingPopoverOpen) return;

    const handleClickOutside = (event: MouseEvent) => {
      if (popoverRef.current && !popoverRef.current.contains(event.target as Node)) {
        setIsClosingPopoverOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setIsClosingPopoverOpen(false);
      }
    };

    document.addEventListener('mousedown', handleClickOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [isClosingPopoverOpen]);

  const currentMonth = getCurrentMonthStr();
  const isSettlementWithOpenNextMonth = dateMode === 'SETTLEMENT' && isCurrentMonthInvoiceClosed && openInvoiceMonth !== currentMonth;
  const isViewingOpenInvoice = isSettlementWithOpenNextMonth && selectedMonth === openInvoiceMonth;

  return (
    <div id="tour-month-selector" className="card-duo p-4 sm:p-5 flex flex-col md:flex-row items-center justify-between gap-4">
      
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
            {isViewingOpenInvoice ? (
              <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#D4A94F] border border-[#1C4939]/25 dark:border-[#D4A94F]/40 flex items-center gap-1">
                <span className="w-1.5 h-1.5 rounded-full bg-[#1C4939] dark:bg-[#D4A94F] animate-pulse" />
                Fatura Aberta
              </span>
            ) : isCurrentMonth ? (
              isSettlementWithOpenNextMonth ? (
                <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#EFECE3] dark:bg-[#16382E] text-[#355248] dark:text-[#B8C7C0] border border-[#D5CFC0] dark:border-[#214E3E]">
                  Mês Atual • Fatura Fechada
                </span>
              ) : (
                <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#78C6A3] border border-[#1C4939]/25 dark:border-[#2B6B54] flex items-center gap-1">
                  <span className="w-1.5 h-1.5 rounded-full bg-[#1C4939] dark:bg-[#D4A94F] animate-pulse" />
                  Mês Atual
                </span>
              )
            ) : selectedMonth < currentMonth ? (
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

      {/* Lado Direito: Alternância de Critério de Data + Fechamento + Navegação */}
      <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-end gap-2.5 w-full md:w-auto flex-wrap">
        <div className="flex items-center gap-1.5 flex-wrap self-start sm:self-auto">
          {/* Seletor discreto: Vencimento da Fatura (padrão) vs. Data do Gasto */}
          <div
            className="inline-flex items-center p-1 rounded-xl bg-[#EFECE3] dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E]"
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

          {/* Ajuste discreto do Dia de Fechamento da Fatura (visível no modo Venc. da Fatura) */}
          {dateMode === 'SETTLEMENT' && (
            <div className="relative" ref={popoverRef}>
              <button
                type="button"
                onClick={() => setIsClosingPopoverOpen((prev) => !prev)}
                aria-expanded={isClosingPopoverOpen}
                title={
                  invoiceClosingDay
                    ? `Sua fatura fecha dia ${invoiceClosingDay}. Clique para alterar.`
                    : 'Informe o dia de fechamento da fatura para o app abrir automaticamente na fatura em aberto'
                }
                className={`px-2.5 py-2 rounded-xl text-[11px] font-extrabold inline-flex items-center gap-1.5 border transition-all whitespace-nowrap ${
                  invoiceClosingDay
                    ? 'bg-[#F7EFE0] dark:bg-[#16382E] text-[#102D25] dark:text-[#D4A94F] border-[#D4A94F]/50 hover:border-[#D4A94F]'
                    : 'bg-[#FAF8F4] dark:bg-[#0A1D17] text-[#355248] dark:text-[#9AB3A8] border-[#D5CFC0] dark:border-[#214E3E] hover:border-[#1C4939] dark:hover:border-[#D4A94F]'
                }`}
              >
                <CalendarClock className="h-3.5 w-3.5 shrink-0 text-[#9A7220] dark:text-[#D4A94F]" />
                <span>{invoiceClosingDay ? `Fecha dia ${invoiceClosingDay}` : 'Dia de fechamento'}</span>
              </button>

              {isClosingPopoverOpen && (
                <div className="fixed sm:absolute left-1/2 -translate-x-1/2 sm:left-auto sm:right-0 sm:translate-x-0 top-24 sm:top-auto sm:mt-2 w-[min(18rem,calc(100vw-2rem))] p-3.5 rounded-2xl bg-[#FAF8F4] dark:bg-[#102D25] border-2 border-[#D5CFC0] dark:border-[#285E4B] shadow-2xl z-50 space-y-3 animate-fadeIn">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-xs font-extrabold text-[#102D25] dark:text-[#E8E4D9]">
                        Fechamento da fatura
                      </p>
                      <p className="text-[11px] font-medium text-[#526B61] dark:text-[#9AB3A8] leading-snug mt-0.5">
                        Após esse dia, o app abre direto na fatura em aberto do próximo mês.
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => setIsClosingPopoverOpen(false)}
                      className="p-1 rounded-lg text-[#526B61] dark:text-[#9AB3A8] hover:text-[#102D25] dark:hover:text-[#E8E4D9] hover:bg-[#EFECE3] dark:hover:bg-[#16382E]"
                      aria-label="Fechar seletor de dia de fechamento"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>

                  <div className="grid grid-cols-7 gap-1">
                    {DAYS_OF_MONTH.map((day) => {
                      const isSelected = invoiceClosingDay === day;
                      return (
                        <button
                          key={day}
                          type="button"
                          onClick={() => {
                            onChangeInvoiceClosingDay(day);
                            setIsClosingPopoverOpen(false);
                          }}
                          className={`h-8 rounded-lg text-xs font-extrabold transition-all font-numeric ${
                            isSelected
                              ? 'bg-[#102D25] dark:bg-[#D4A94F] text-[#FAF8F4] dark:text-[#102D25] shadow-xs ring-2 ring-[#D4A94F]/50'
                              : 'bg-[#EFECE3] dark:bg-[#16382E] text-[#102D25] dark:text-[#E8E4D9] hover:bg-[#1C4939] hover:text-[#FAF8F4] dark:hover:bg-[#214E3E]'
                          }`}
                        >
                          {day}
                        </button>
                      );
                    })}
                  </div>

                  {invoiceClosingDay !== null && (
                    <button
                      type="button"
                      onClick={() => {
                        onChangeInvoiceClosingDay(null);
                        setIsClosingPopoverOpen(false);
                      }}
                      className="w-full py-1.5 rounded-xl text-[11px] font-bold text-[#B93838] dark:text-rose-400 bg-rose-50/80 dark:bg-rose-950/30 border border-rose-200 dark:border-rose-800/60 hover:bg-rose-100 dark:hover:bg-rose-950/50 transition-colors"
                    >
                      Remover (usar mês calendário)
                    </button>
                  )}
                </div>
              )}
            </div>
          )}
        </div>

        <div className="flex items-center justify-between sm:justify-end gap-1.5 sm:gap-2 flex-wrap sm:flex-nowrap">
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
        <div className="relative flex-1 min-w-0 sm:flex-initial">
          <input
            type="month"
            value={selectedMonth}
            onChange={onSelectMonthInput}
            aria-label="Escolher mês e ano de referência"
            className="btn-duo btn-duo-white text-xs font-extrabold px-2 sm:px-3 py-1.5 cursor-pointer text-[#102D25] dark:text-[#E8E4D9] hover:border-[#1C4939] dark:hover:border-[#D4A94F] rounded-xl focus:outline-none focus:border-[#1C4939] w-full min-w-0 text-center font-numeric"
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

        {isSettlementWithOpenNextMonth ? (
          !isViewingOpenInvoice && (
            <button
              type="button"
              onClick={onGoToOpenInvoice}
              className="btn-duo btn-duo-blue text-xs px-3 sm:px-3.5 py-2 flex items-center justify-center gap-1.5 animate-fadeIn shrink-0 w-full sm:w-auto"
              title={`Ir para a fatura em aberto (${formatMonthLabel(openInvoiceMonth)})`}
            >
              <RefreshCw className="h-3.5 w-3.5 stroke-[2.5]" />
              <span>Fatura Aberta</span>
            </button>
          )
        ) : (
          !isCurrentMonth && (
            <button
              type="button"
              onClick={onCurrentMonth}
              className="btn-duo btn-duo-blue text-xs px-3 sm:px-3.5 py-2 flex items-center justify-center gap-1.5 animate-fadeIn shrink-0 w-full sm:w-auto"
              title="Voltar para o mês atual"
            >
              <RefreshCw className="h-3.5 w-3.5 stroke-[2.5]" />
              <span>Mês Atual</span>
            </button>
          )
        )}
        </div>
      </div>
    </div>
  );
};
