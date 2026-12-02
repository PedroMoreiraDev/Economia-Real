import React, { useEffect, useState, useCallback } from 'react';
import {
  CreditCard as CardIcon,
  Plus,
  ShoppingBag,
  UploadCloud,
  CheckCircle2,
  Clock,
  AlertTriangle,
  Calendar,
  DollarSign,
  Pencil,
  Trash2,
  Filter,
  Loader2,
} from 'lucide-react';
import { CreditCard, CreditCardInvoice } from '../types/card';
import { Account } from '../types/financial';
import { fetchInvoicesApi, deleteCreditCardApi } from '../services/cardApi';
import { PayInvoiceModal } from './PayInvoiceModal';
import { ConfirmModal } from './ConfirmModal';

export interface ActiveInvoiceFilter {
  invoiceId: string;
  label: string;
}

interface CreditCardsWidgetProps {
  token: string | null;
  creditCards: CreditCard[];
  accounts: Account[];
  selectedMonth: string; // YYYY-MM
  refreshKey?: number;
  activeInvoiceFilter: ActiveInvoiceFilter | null;
  onSelectInvoiceFilter: (filter: ActiveInvoiceFilter | null, targetMonth?: string) => void;
  formatValue: (amount: number) => string;
  onOpenNewCardModal: () => void;
  onEditCard: (card: CreditCard) => void;
  onOpenNewPurchaseModal: () => void;
  onOpenImportForCard: (cardId: string) => void;
  onRefreshDashboard: () => void;
}

function formatMonthShortPtBr(refMonth: string): string {
  if (!refMonth) return '';
  const parts = refMonth.split('-');
  if (parts.length < 2) return refMonth;
  const date = new Date(parseInt(parts[0], 10), parseInt(parts[1], 10) - 1, 1);
  const m = date.toLocaleDateString('pt-BR', { month: 'short' }).replace('.', '');
  return `${m.charAt(0).toUpperCase() + m.slice(1)}/${parts[0].slice(2)}`;
}

function formatMonthFullPtBr(refMonth: string): string {
  if (!refMonth) return '';
  const parts = refMonth.split('-');
  if (parts.length < 2) return refMonth;
  const date = new Date(parseInt(parts[0], 10), parseInt(parts[1], 10) - 1, 1);
  const label = date.toLocaleDateString('pt-BR', { month: 'long', year: 'numeric' });
  return label.charAt(0).toUpperCase() + label.slice(1);
}

function formatDateDayMonth(isoDate?: string): string {
  if (!isoDate) return '—';
  const parts = isoDate.split('-');
  if (parts.length < 3) return isoDate;
  return `${parts[2]}/${parts[1]}`;
}

export const CreditCardsWidget: React.FC<CreditCardsWidgetProps> = ({
  token,
  creditCards,
  accounts,
  selectedMonth,
  refreshKey = 0,
  activeInvoiceFilter,
  onSelectInvoiceFilter,
  formatValue,
  onOpenNewCardModal,
  onEditCard,
  onOpenNewPurchaseModal,
  onOpenImportForCard,
  onRefreshDashboard,
}) => {
  const [selectedCardId, setSelectedCardId] = useState<string>('');
  const [invoices, setInvoices] = useState<CreditCardInvoice[]>([]);
  const [loadingInvoices, setLoadingInvoices] = useState<boolean>(false);
  const [payModalInvoice, setPayModalInvoice] = useState<CreditCardInvoice | null>(null);
  const [cardToDelete, setCardToDelete] = useState<CreditCard | null>(null);
  const [deletingCard, setDeletingCard] = useState<boolean>(false);

  useEffect(() => {
    if (creditCards.length > 0) {
      if (!selectedCardId || !creditCards.some((c) => c.id === selectedCardId)) {
        setSelectedCardId(creditCards[0].id);
      }
    } else {
      setSelectedCardId('');
      setInvoices([]);
    }
  }, [creditCards, selectedCardId]);

  const selectedCard = creditCards.find((c) => c.id === selectedCardId) || null;
  const syncSignature = selectedCard
    ? `${selectedCard.id}:${selectedCard.closingDay}:${selectedCard.dueDay}:${selectedCard.creditLimit}:${refreshKey}`
    : '';

  const loadInvoices = useCallback(async () => {
    if (!token || !selectedCardId) return;
    setLoadingInvoices(true);
    try {
      const data = await fetchInvoicesApi(token, selectedCardId);
      setInvoices(data);
    } catch (err) {
      console.warn('Erro ao carregar faturas do cartão:', err);
    } finally {
      setLoadingInvoices(false);
    }
  }, [token, selectedCardId, syncSignature]);

  useEffect(() => {
    loadInvoices();
  }, [loadInvoices]);

  const handleConfirmDeleteCard = async () => {
    if (!token || !cardToDelete) return;
    setDeletingCard(true);
    try {
      await deleteCreditCardApi(token, cardToDelete.id);
      if (activeInvoiceFilter && invoices.some((i) => i.id === activeInvoiceFilter.invoiceId)) {
        onSelectInvoiceFilter(null);
      }
      setCardToDelete(null);
      onRefreshDashboard();
    } catch (err) {
      console.warn('Erro ao excluir cartão:', err);
    } finally {
      setDeletingCard(false);
    }
  };

  const totalOpenAmount = invoices
    .filter((i) => i.status !== 'PAID')
    .reduce((acc, inv) => acc + (inv.remainingAmount ?? Math.max(0, (inv.totalAmount ?? 0) - inv.paidAmount)), 0);

  const usedPercent =
    selectedCard && selectedCard.creditLimit > 0
      ? Math.min(100, Math.round((totalOpenAmount / selectedCard.creditLimit) * 100))
      : 0;

  // Fatura principal em foco: a do mês selecionado no Dashboard, ou a próxima fatura em aberto
  const currentMonthInvoice =
    invoices.find((inv) => inv.referenceMonth.startsWith(selectedMonth)) ||
    invoices.find((inv) => inv.status !== 'PAID') ||
    invoices[0] ||
    null;

  const otherInvoices = invoices.filter((inv) => !currentMonthInvoice || inv.id !== currentMonthInvoice.id);

  const statusBadge = (status: CreditCardInvoice['status']) => {
    switch (status) {
      case 'PAID':
        return {
          label: 'Paga',
          icon: CheckCircle2,
          cls: 'bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#78C6A3] border-[#1C4939]/30',
        };
      case 'CLOSED':
        return {
          label: 'Fechada',
          icon: Clock,
          cls: 'bg-[#F7EFE0] dark:bg-[#2A2212] text-[#8A6619] dark:text-[#D4A94F] border-[#D4A94F]/50',
        };
      case 'OVERDUE':
        return {
          label: 'Vencida',
          icon: AlertTriangle,
          cls: 'bg-rose-50 dark:bg-rose-950/50 text-[#B93838] dark:text-rose-300 border-[#B93838]/40',
        };
      default:
        return {
          label: 'Em Aberto',
          icon: Calendar,
          cls: 'bg-[#F7EFE0] dark:bg-[#16382E] text-[#102D25] dark:text-[#D4A94F] border-[#D4A94F]/45',
        };
    }
  };

  return (
    <div id="credit-cards-widget" className="card-duo p-5 sm:p-6 space-y-4">
      {/* Cabeçalho do Widget */}
      <div className="flex items-center justify-between border-b border-[#E2DDD0] dark:border-[#214E3E] pb-3">
        <div className="flex items-center gap-2 min-w-0">
          <CardIcon className="h-5 w-5 text-[#1C4939] dark:text-[#D4A94F] stroke-[2.4] shrink-0" />
          <div className="min-w-0">
            <h2 className="text-base font-extrabold text-[#102D25] dark:text-[#FAF8F4] truncate">
              Cartões & Faturas
            </h2>
            <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8] truncate">
              {creditCards.length > 0
                ? 'Clique na fatura para filtrar direto no extrato'
                : 'Acompanhe fechamento, limite e faturas'}
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={onOpenNewCardModal}
          className="btn-duo btn-duo-white text-xs px-2.5 py-1.5 flex items-center gap-1 shrink-0"
          title="Cadastrar novo cartão de crédito"
        >
          <Plus className="h-3.5 w-3.5 text-[#1C4939] dark:text-[#D4A94F] stroke-[2.8]" />
          <span>Novo</span>
        </button>
      </div>

      {creditCards.length === 0 ? (
        <div className="p-5 rounded-2xl border-2 border-dashed border-[#D5CFC0] dark:border-[#214E3E] bg-[#FAF8F4]/70 dark:bg-[#0A1D17] text-center space-y-2.5">
          <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
            Cadastre seus cartões para organizar ciclos de fechamento e controlar o Saldo Livre Real.
          </p>
          <button
            type="button"
            onClick={onOpenNewCardModal}
            className="btn-duo btn-duo-green text-xs px-3.5 py-2 inline-flex items-center gap-1.5"
          >
            <Plus className="h-3.5 w-3.5" />
            <span>Cadastrar Cartão</span>
          </button>
        </div>
      ) : (
        <div className="space-y-3.5">
          {/* Pílulas de troca rápida quando há mais de 1 cartão */}
          {creditCards.length > 1 && (
            <div className="flex items-center gap-1.5 overflow-x-auto pb-1 scrollbar-none">
              {creditCards.map((c) => {
                const active = c.id === selectedCardId;
                return (
                  <button
                    key={c.id}
                    type="button"
                    onClick={() => setSelectedCardId(c.id)}
                    className={`px-3 py-1 rounded-xl text-xs font-extrabold whitespace-nowrap transition-all border ${
                      active
                        ? 'bg-[#102D25] text-[#D4A94F] border-[#D4A94F]/50'
                        : 'bg-[#EFECE3] dark:bg-[#0A1D17] text-[#355248] dark:text-[#9AB3A8] border-[#D5CFC0] dark:border-[#214E3E] hover:border-[#1C4939]'
                    }`}
                  >
                    {c.name}
                  </button>
                );
              })}
            </div>
          )}

          {/* Mini-card premium do cartão ativo */}
          {selectedCard && (
            <div className="rounded-2xl bg-gradient-to-br from-[#102D25] via-[#153A30] to-[#1C4939] text-[#FAF8F4] p-4 border border-[#D4A94F]/45 shadow-sm space-y-3">
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <p className="text-[10px] font-bold uppercase tracking-wider text-[#D4A94F]">
                    Fecha dia {selectedCard.closingDay} • Vence dia {selectedCard.dueDay}
                  </p>
                  <h3 className="text-base font-extrabold truncate mt-0.5">{selectedCard.name}</h3>
                </div>
                <div className="flex items-center gap-1 shrink-0">
                  <button
                    type="button"
                    onClick={() => onEditCard(selectedCard)}
                    title="Editar informações do cartão"
                    aria-label={`Editar cartão ${selectedCard.name}`}
                    className="p-1.5 rounded-lg bg-[#0A1D17]/60 hover:bg-[#0A1D17] border border-[#D4A94F]/35 text-[#D4A94F] transition-colors"
                  >
                    <Pencil className="h-3.5 w-3.5 stroke-[2.3]" />
                  </button>
                  <button
                    type="button"
                    onClick={() => setCardToDelete(selectedCard)}
                    title="Excluir cartão"
                    aria-label={`Excluir cartão ${selectedCard.name}`}
                    className="p-1.5 rounded-lg bg-[#0A1D17]/60 hover:bg-rose-950/80 border border-white/15 hover:border-rose-400/50 text-[#9AB3A8] hover:text-rose-300 transition-colors"
                  >
                    <Trash2 className="h-3.5 w-3.5 stroke-[2.3]" />
                  </button>
                </div>
              </div>

              {/* Barra compacta de limite */}
              <div className="space-y-1">
                <div className="h-1.5 w-full bg-[#0A1D17]/70 rounded-full overflow-hidden">
                  <div
                    className={`h-full rounded-full transition-all ${
                      usedPercent >= 90 ? 'bg-rose-400' : usedPercent >= 70 ? 'bg-[#D4A94F]' : 'bg-[#78C6A3]'
                    }`}
                    style={{ width: `${usedPercent}%` }}
                  />
                </div>
                <div className="flex items-center justify-between text-[11px] font-semibold text-[#B8C7C0]">
                  <span>
                    Em aberto: <strong className="text-[#FAF8F4] font-numeric">{formatValue(totalOpenAmount)}</strong> ({usedPercent}%)
                  </span>
                  <span className="font-numeric">Lim. {formatValue(selectedCard.creditLimit)}</span>
                </div>
              </div>

              {/* Ações rápidas do cartão */}
              <div className="grid grid-cols-2 gap-2 pt-0.5">
                <button
                  type="button"
                  onClick={onOpenNewPurchaseModal}
                  className="px-2.5 py-1.5 rounded-xl bg-[#D4A94F] hover:bg-[#E0B963] text-[#102D25] text-[11px] font-extrabold flex items-center justify-center gap-1.5 transition-colors"
                >
                  <ShoppingBag className="h-3.5 w-3.5 stroke-[2.5]" />
                  <span>Nova Compra</span>
                </button>
                <button
                  type="button"
                  onClick={() => onOpenImportForCard(selectedCard.id)}
                  className="px-2.5 py-1.5 rounded-xl bg-[#0A1D17]/60 hover:bg-[#0A1D17]/90 text-[#FAF8F4] border border-white/20 text-[11px] font-extrabold flex items-center justify-center gap-1.5 transition-colors"
                >
                  <UploadCloud className="h-3.5 w-3.5 text-[#D4A94F]" />
                  <span>Importar Fatura</span>
                </button>
              </div>
            </div>
          )}

          {/* Resumo da Fatura do Mês + Atalhos de Outras Faturas (SEM duplicar lista de transações!) */}
          {loadingInvoices ? (
            <div className="py-4 flex items-center justify-center gap-2 text-xs font-bold text-[#526B61] dark:text-[#9AB3A8]">
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
              <span>Atualizando faturas...</span>
            </div>
          ) : currentMonthInvoice ? (
            <div className="space-y-2.5">
              {(() => {
                const inv = currentMonthInvoice;
                const badge = statusBadge(inv.status);
                const BadgeIcon = badge.icon;
                const isFiltered = activeInvoiceFilter?.invoiceId === inv.id;
                const invTotal = inv.totalAmount ?? 0;
                const invMonthKey = inv.referenceMonth.slice(0, 7);

                return (
                  <div
                    className={`p-3.5 rounded-2xl border-2 transition-all space-y-2.5 ${
                      isFiltered
                        ? 'bg-[#E6EFEA] dark:bg-[#16382E] border-[#1C4939] dark:border-[#D4A94F]'
                        : 'bg-[#FAF8F4] dark:bg-[#0A1D17] border-[#E2DDD0] dark:border-[#214E3E]'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5 flex-wrap">
                          <span className="text-xs font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
                            Fatura {formatMonthFullPtBr(inv.referenceMonth)}
                          </span>
                          <span className={`inline-flex items-center gap-1 px-1.5 py-0.5 rounded-md text-[9px] font-extrabold border ${badge.cls}`}>
                            <BadgeIcon className="h-2.5 w-2.5" />
                            {badge.label}
                          </span>
                        </div>
                        <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8] font-numeric mt-0.5">
                          Fecha {formatDateDayMonth(inv.closingDate)} • Vence {formatDateDayMonth(inv.dueDate)}
                          {typeof inv.transactionCount === 'number' ? ` • ${inv.transactionCount} itens` : ''}
                        </p>
                      </div>
                      <p className="text-sm sm:text-base font-extrabold font-numeric text-[#102D25] dark:text-[#FAF8F4] shrink-0">
                        {formatValue(invTotal)}
                      </p>
                    </div>

                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          if (isFiltered) {
                            onSelectInvoiceFilter(null);
                          } else {
                            onSelectInvoiceFilter(
                              {
                                invoiceId: inv.id,
                                label: `Fatura ${formatMonthShortPtBr(inv.referenceMonth)} (${selectedCard?.name || 'Cartão'})`,
                              },
                              invMonthKey
                            );
                          }
                        }}
                        className={`flex-1 text-[11px] font-extrabold px-2.5 py-1.5 rounded-xl border transition-all flex items-center justify-center gap-1.5 ${
                          isFiltered
                            ? 'bg-[#102D25] text-[#D4A94F] border-[#D4A94F]/50'
                            : 'bg-white dark:bg-[#102D25] hover:bg-[#EFECE3] dark:hover:bg-[#16382E] text-[#102D25] dark:text-[#FAF8F4] border-[#D5CFC0] dark:border-[#214E3E]'
                        }`}
                      >
                        <Filter className="h-3 w-3" />
                        <span>{isFiltered ? 'Filtro ativo no extrato' : 'Filtrar no extrato'}</span>
                      </button>

                      {inv.status !== 'PAID' && invTotal > 0 && (
                        <button
                          type="button"
                          onClick={() => setPayModalInvoice(inv)}
                          className="text-[11px] font-extrabold px-3 py-1.5 rounded-xl bg-[#1C4939] hover:bg-[#102D25] text-[#FAF8F4] border border-[#D4A94F]/35 flex items-center gap-1 transition-colors shrink-0"
                        >
                          <DollarSign className="h-3 w-3 text-[#D4A94F]" />
                          <span>Pagar</span>
                        </button>
                      )}
                    </div>
                  </div>
                );
              })()}

              {/* Chips compactos de outros ciclos (Nov/26, Jan/27, etc.) */}
              {otherInvoices.length > 0 && (
                <div className="space-y-1.5">
                  <span className="text-[10px] font-bold uppercase tracking-wider text-[#526B61] dark:text-[#9AB3A8] block">
                    Outros ciclos deste cartão
                  </span>
                  <div className="flex flex-wrap gap-1.5">
                    {otherInvoices.slice(0, 4).map((inv) => {
                      const isFiltered = activeInvoiceFilter?.invoiceId === inv.id;
                      const invMonthKey = inv.referenceMonth.slice(0, 7);
                      return (
                        <button
                          key={inv.id}
                          type="button"
                          onClick={() => {
                            if (isFiltered) {
                              onSelectInvoiceFilter(null);
                            } else {
                              onSelectInvoiceFilter(
                                {
                                  invoiceId: inv.id,
                                  label: `Fatura ${formatMonthShortPtBr(inv.referenceMonth)} (${selectedCard?.name || 'Cartão'})`,
                                },
                                invMonthKey
                              );
                            }
                          }}
                          className={`text-[10px] font-extrabold px-2.5 py-1 rounded-lg border transition-all font-numeric ${
                            isFiltered
                              ? 'bg-[#102D25] text-[#D4A94F] border-[#D4A94F]/60'
                              : 'bg-white dark:bg-[#0A1D17] hover:bg-[#EFECE3] dark:hover:bg-[#16382E] text-[#355248] dark:text-[#B8C7C0] border-[#D5CFC0] dark:border-[#214E3E]'
                          }`}
                          title={`Clique para abrir e filtrar a fatura ${formatMonthFullPtBr(inv.referenceMonth)} no extrato`}
                        >
                          {formatMonthShortPtBr(inv.referenceMonth)} • {formatValue(inv.totalAmount ?? 0)}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}
            </div>
          ) : (
            <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] text-center py-2">
              Nenhuma fatura lançada ainda. Importe o CSV/PDF da fatura ou lance uma compra.
            </p>
          )}
        </div>
      )}

      {/* Modal de Pagamento de Fatura */}
      <PayInvoiceModal
        isOpen={Boolean(payModalInvoice)}
        onClose={() => setPayModalInvoice(null)}
        invoice={payModalInvoice}
        cardName={selectedCard?.name || 'Cartão'}
        accounts={accounts}
        onInvoicePaid={() => {
          setPayModalInvoice(null);
          loadInvoices();
          onRefreshDashboard();
        }}
      />

      {/* Confirmação Segura de Exclusão de Cartão */}
      <ConfirmModal
        isOpen={Boolean(cardToDelete)}
        onClose={() => {
          if (!deletingCard) setCardToDelete(null);
        }}
        onConfirm={handleConfirmDeleteCard}
        title={cardToDelete ? `Excluir cartão "${cardToDelete.name}"?` : 'Excluir cartão?'}
        description={
          <div className="space-y-2 text-xs font-semibold text-slate-600 dark:text-slate-300">
            <p>
              O cartão e seus ciclos de fatura serão removidos do painel.
            </p>
            <p className="text-[#1C4939] dark:text-[#78C6A3]">
              Seu histórico de lançamentos já registrados no extrato permanece preservado.
            </p>
          </div>
        }
        confirmText="Sim, Excluir Cartão"
        cancelText="Cancelar"
        isDanger={true}
        loading={deletingCard}
      />
    </div>
  );
};
