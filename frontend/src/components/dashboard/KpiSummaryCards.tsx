import React, { useState, useRef, useEffect } from 'react';
import { createPortal } from 'react-dom';
import { ArrowUpRight, ArrowDownLeft, Target, TrendingUp, Wallet, Info } from 'lucide-react';
import { FinancialSummary } from '../../types/financial';

interface KpiSummaryCardsProps {
  summary: FinancialSummary;
  incomeCount: number;
  effectiveGlobalLimit: number;
  formatValue: (amount: number) => string;
  loading?: boolean;
}

interface KpiTooltipProps {
  text: string;
  align?: 'left' | 'center' | 'right';
}

const KpiTooltip: React.FC<KpiTooltipProps> = ({ text }) => {
  const [isOpen, setIsOpen] = useState(false);
  const [coords, setCoords] = useState<{ top: number; left: number }>({ top: 0, left: 12 });
  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const tooltipRef = useRef<HTMLDivElement | null>(null);

  const updatePosition = () => {
    if (!triggerRef.current) return;
    const rect = triggerRef.current.getBoundingClientRect();
    const tooltipWidth = Math.min(224, window.innerWidth - 24);
    const idealLeft = rect.left + rect.width / 2 - tooltipWidth / 2;
    const clampedLeft = Math.max(12, Math.min(idealLeft, window.innerWidth - tooltipWidth - 12));
    setCoords({
      top: rect.bottom + 8,
      left: clampedLeft,
    });
  };

  useEffect(() => {
    if (!isOpen) return;
    updatePosition();

    const handleCloseOutside = (e: MouseEvent | TouchEvent) => {
      const target = e.target as Node;
      if (
        tooltipRef.current &&
        !tooltipRef.current.contains(target) &&
        triggerRef.current &&
        !triggerRef.current.contains(target)
      ) {
        setIsOpen(false);
      }
    };
    const handleScrollOrResize = () => setIsOpen(false);
    const handleEscape = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setIsOpen(false);
    };

    document.addEventListener('mousedown', handleCloseOutside);
    document.addEventListener('touchstart', handleCloseOutside, { passive: true });
    document.addEventListener('keydown', handleEscape);
    window.addEventListener('scroll', handleScrollOrResize, true);
    window.addEventListener('resize', handleScrollOrResize);
    return () => {
      document.removeEventListener('mousedown', handleCloseOutside);
      document.removeEventListener('touchstart', handleCloseOutside);
      document.removeEventListener('keydown', handleEscape);
      window.removeEventListener('scroll', handleScrollOrResize, true);
      window.removeEventListener('resize', handleScrollOrResize);
    };
  }, [isOpen]);

  return (
    <div
      className="relative inline-flex items-center shrink-0"
      onMouseEnter={() => {
        updatePosition();
        setIsOpen(true);
      }}
      onMouseLeave={() => setIsOpen(false)}
    >
      <button
        ref={triggerRef}
        type="button"
        aria-label="Ver explicação desta métrica"
        onClick={(e) => {
          e.stopPropagation();
          if (!isOpen) updatePosition();
          setIsOpen((prev) => !prev);
        }}
        className="text-[#526B61] dark:text-[#9AB3A8] opacity-65 hover:opacity-100 focus:opacity-100 p-0.5 rounded-full hover:bg-[#1C4939]/10 dark:hover:bg-white/10 transition-all cursor-help focus:outline-hidden"
      >
        <Info className="h-3 w-3 sm:h-3.5 sm:w-3.5 stroke-[2.2]" />
      </button>

      {isOpen && typeof document !== 'undefined' && createPortal(
        <div
          ref={tooltipRef}
          role="tooltip"
          style={{ top: coords.top, left: coords.left }}
          className="fixed z-[70] w-[min(14rem,calc(100vw-1.5rem))] p-2.5 rounded-xl bg-[#0D241E] text-[#E8E4D9] text-[11px] leading-relaxed font-medium shadow-2xl border border-[#D4A94F]/35 backdrop-blur-md pointer-events-none"
        >
          {text}
        </div>,
        document.body
      )}
    </div>
  );
};

export const KpiSummaryCards: React.FC<KpiSummaryCardsProps> = ({
  summary,
  incomeCount,
  effectiveGlobalLimit,
  formatValue,
  loading = false,
}) => {
  const netBalance = summary.totalIncome - summary.totalExpense;

  if (loading) {
    const skeletonLabels = ['Entradas', 'Despesas', 'Economia do Mês', 'Resultado do Mês'];
    return (
      <div
        className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-4 lg:gap-5"
        aria-busy="true"
        aria-label="Carregando resumo financeiro"
      >
        {skeletonLabels.map((label) => (
          <div key={label} className="card-duo p-3.5 sm:p-5 space-y-2.5 sm:space-y-3">
            <div className="flex items-center justify-between gap-2">
              <span className="text-[10px] sm:text-[11px] font-extrabold uppercase text-[#526B61]/70 dark:text-[#9AB3A8]/70 tracking-wider truncate">
                {label}
              </span>
              <div className="h-7 w-7 sm:h-10 sm:w-10 rounded-xl skeleton-shimmer shrink-0" />
            </div>
            <div className="h-6 sm:h-8 w-3/4 rounded-lg skeleton-shimmer" />
            <div className="flex items-center justify-between gap-2 pt-0.5">
              <div className="hidden sm:block h-3 w-20 rounded-md skeleton-shimmer" />
              <div className="h-4 w-20 rounded-md skeleton-shimmer" />
            </div>
          </div>
        ))}
      </div>
    );
  }

  return (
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
              text="Total de saídas, contas e compras no débito ou crédito registradas no período."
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
        <div className="flex items-center justify-between text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
          <span className="hidden sm:inline">Total gasto</span>
          {summary.totalIncome > 0 ? (
            <span className="text-[9px] sm:text-[10px] font-bold px-2 py-0.5 rounded-md bg-rose-50 dark:bg-rose-900/40 text-[#B93838] dark:text-rose-300 border border-rose-200 dark:border-rose-700/60">
              {Math.round((summary.totalExpense / summary.totalIncome) * 100)}% da receita
            </span>
          ) : (
            <span className="text-[9px] sm:text-[10px] font-semibold text-[#526B61] dark:text-[#9AB3A8]">No período</span>
          )}
        </div>
      </div>

      {/* 3. Orçamento Restante / Economia */}
      <div className="card-duo card-duo-interactive p-3.5 sm:p-5 space-y-1.5 sm:space-y-2.5 group">
        <div className="flex items-center justify-between gap-1">
          <div className="flex items-center gap-1 min-w-0">
            <span className="text-[10px] sm:text-[11px] font-extrabold uppercase text-[#526B61] dark:text-[#9AB3A8] tracking-wider leading-tight line-clamp-2 sm:truncate">
              {effectiveGlobalLimit > 0 ? 'Orçamento Restante' : 'Economia do Mês'}
            </span>
            <KpiTooltip
              text={
                effectiveGlobalLimit > 0
                  ? "Quanto você ainda pode gastar antes de atingir o limite estipulado no mês (Cálculo: Meta de Gastos − Despesas)."
                  : "Saldo financeiro economizado no período quando não há meta cadastrada (Cálculo: Entradas − Despesas)."
              }
              align="left"
            />
          </div>
          <div className={`h-7 w-7 sm:h-10 sm:w-10 rounded-xl border flex items-center justify-center shadow-2xs group-hover:scale-105 transition-transform shrink-0 ${
            effectiveGlobalLimit > 0
              ? effectiveGlobalLimit - summary.totalExpense >= 0
                ? 'bg-[#F7EFE0] dark:bg-[#16382E] border-[#D4A94F]/50 text-[#102D25] dark:text-[#D4A94F]'
                : 'bg-rose-50 dark:bg-rose-950/60 border-rose-200 dark:border-rose-800 text-[#B93838] dark:text-rose-400'
              : 'bg-[#F7EFE0] dark:bg-[#16382E] border-[#D4A94F]/50 text-[#102D25] dark:text-[#D4A94F]'
          }`}>
            {effectiveGlobalLimit > 0 ? (
              <Target className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.5]" />
            ) : (
              <TrendingUp className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.5]" />
            )}
          </div>
        </div>
        {effectiveGlobalLimit > 0 ? (
          <>
            <p className={`text-base sm:text-2xl lg:text-3xl font-extrabold tracking-tight font-numeric truncate ${
              effectiveGlobalLimit - summary.totalExpense >= 0
                ? 'text-[#102D25] dark:text-[#D4A94F]'
                : 'text-[#B93838] dark:text-rose-400'
            }`}>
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
            <p className={`text-base sm:text-2xl lg:text-3xl font-extrabold tracking-tight font-numeric truncate ${
              netBalance >= 0 ? 'text-[#102D25] dark:text-[#D4A94F]' : 'text-[#B93838] dark:text-rose-400'
            }`}>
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
        <div className="flex items-center justify-between gap-1">
          <div className="flex items-center gap-1 min-w-0">
            <span className="text-[10px] sm:text-[11px] font-extrabold uppercase text-[#526B61] dark:text-[#9AB3A8] tracking-wider leading-tight line-clamp-2 sm:truncate">
              Resultado do Mês
            </span>
            <KpiTooltip
              text="Fluxo financeiro líquido do mês (Cálculo: Entradas − Despesas). Não representa o saldo bancário acumulado."
              align="right"
            />
          </div>
          <div className="h-7 w-7 sm:h-10 sm:w-10 rounded-xl bg-[#102D25] text-[#D4A94F] border border-[#D4A94F]/40 flex items-center justify-center shadow-2xs group-hover:scale-105 transition-transform shrink-0">
            <Wallet className="h-4 w-4 sm:h-5 sm:w-5 stroke-[2.4]" />
          </div>
        </div>
        <p className={`text-base sm:text-2xl lg:text-3xl font-extrabold tracking-tight font-numeric truncate ${
          netBalance >= 0 ? 'text-[#102D25] dark:text-[#E8E4D9]' : 'text-[#B93838] dark:text-rose-400'
        }`}>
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
  );
};
