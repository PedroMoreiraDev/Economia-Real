import React, { useEffect, useState, useCallback } from 'react';
import {
  CreditCard as CardIcon,
  Plus,
  ShoppingBag,
  UploadCloud,
  Calendar,
  CheckCircle2,
  Clock,
  AlertTriangle,
  ChevronDown,
  ChevronUp,
  DollarSign,
  Receipt,
  ShieldCheck,
  Loader2,
  Pencil,
  Trash2,
} from 'lucide-react';
import { CreditCard, CreditCardInvoice, InvoiceTransaction } from '../types/card';
import { Account, Category } from '../types/financial';
import { fetchInvoicesApi, fetchInvoiceTransactionsApi, deleteCreditCardApi } from '../services/cardApi';
import { PayInvoiceModal } from './PayInvoiceModal';
import { ConfirmModal } from './ConfirmModal';

interface CreditCardsSectionProps {
  token: string | null;
  creditCards: CreditCard[];
  accounts: Account[];
  categories: Category[];
  refreshKey?: number;
  formatValue: (amount: number) => string;
  onOpenNewCardModal: () => void;
  onEditCard: (card: CreditCard) => void;
  onOpenNewPurchaseModal: () => void;
  onOpenImportForCard: (cardId: string) => void;
  onRefreshDashboard: () => void;
}

function formatMonthRefPtBr(refMonth: string): string {
  if (!refMonth) return '';
  const parts = refMonth.split('-');
  if (parts.length < 2) return refMonth;
  const date = new Date(parseInt(parts[0], 10), parseInt(parts[1], 10) - 1, 1);
  const label = date.toLocaleDateString('pt-BR', { month: 'long', year: 'numeric' });
  return label.charAt(0).toUpperCase() + label.slice(1);
}

function formatDateBr(isoDate?: string): string {
  if (!isoDate) return '—';
  const [y, m, d] = isoDate.split('-');
  if (!y || !m || !d) return isoDate;
  return `${d}/${m}/${y}`;
}

export const CreditCardsSection: React.FC<CreditCardsSectionProps> = ({
  token,
  creditCards,
  accounts,
  categories,
  refreshKey = 0,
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
  const [expandedInvoiceId, setExpandedInvoiceId] = useState<string | null>(null);
  const [invoiceItemsMap, setInvoiceItemsMap] = useState<Record<string, InvoiceTransaction[]>>({});
  const [loadingItemsId, setLoadingItemsId] = useState<string | null>(null);
  const [payModalInvoice, setPayModalInvoice] = useState<CreditCardInvoice | null>(null);
  const [cardToDelete, setCardToDelete] = useState<CreditCard | null>(null);
  const [deletingCard, setDeletingCard] = useState<boolean>(false);

  const handleConfirmDeleteCard = async () => {
    if (!token || !cardToDelete) return;
    setDeletingCard(true);
    try {
      await deleteCreditCardApi(token, cardToDelete.id);
      setCardToDelete(null);
      onRefreshDashboard();
    } catch (err) {
      console.warn('Erro ao excluir cartão:', err);
    } finally {
      setDeletingCard(false);
    }
  };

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
  const selectedCardSignature = selectedCard
    ? `${selectedCard.id}:${selectedCard.closingDay}:${selectedCard.dueDay}:${selectedCard.creditLimit}:${refreshKey}`
    : '';

  const loadInvoices = useCallback(async () => {
    if (!token || !selectedCardId) return;
    setLoadingInvoices(true);
    try {
      const data = await fetchInvoicesApi(token, selectedCardId);
      setInvoices(data);
      setInvoiceItemsMap({});
      // Expande automaticamente a primeira fatura em aberto (ou a mais recente)
      const firstOpen = data.find((i) => i.status !== 'PAID') || data[0] || null;
      setExpandedInvoiceId(firstOpen ? firstOpen.id : null);
    } catch (err) {
      console.warn('Erro ao carregar faturas do cartão:', err);
    } finally {
      setLoadingInvoices(false);
    }
  }, [token, selectedCardId, selectedCardSignature]);

  useEffect(() => {
    loadInvoices();
  }, [loadInvoices]);

  useEffect(() => {
    if (!token || !selectedCardId || !expandedInvoiceId) return;
    if (invoiceItemsMap[expandedInvoiceId]) return;

    let cancelled = false;
    setLoadingItemsId(expandedInvoiceId);
    fetchInvoiceTransactionsApi(token, selectedCardId, expandedInvoiceId)
      .then((items) => {
        if (!cancelled) {
          setInvoiceItemsMap((prev) => ({ ...prev, [expandedInvoiceId]: items }));
        }
      })
      .catch((err) => console.warn('Erro ao carregar itens da fatura:', err))
      .finally(() => {
        if (!cancelled) setLoadingItemsId(null);
      });

    return () => {
      cancelled = true;
    };
  }, [token, selectedCardId, expandedInvoiceId, invoiceItemsMap]);

  const totalOpenAmount = invoices
    .filter((i) => i.status !== 'PAID')
    .reduce((acc, inv) => acc + (inv.remainingAmount ?? Math.max(0, (inv.totalAmount ?? 0) - inv.paidAmount)), 0);

  const usedPercent = selectedCard && selectedCard.creditLimit > 0
    ? Math.min(100, Math.round((totalOpenAmount / selectedCard.creditLimit) * 100))
    : 0;

  const statusConfig = (status: CreditCardInvoice['status']) => {
    switch (status) {
      case 'PAID':
        return {
          label: 'Paga',
          icon: CheckCircle2,
          cls: 'bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#78C6A3] border-[#1C4939]/30 dark:border-[#2B6B54]',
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

  if (creditCards.length === 0) {
    return (
      <div className="card-duo p-8 sm:p-12 text-center space-y-5">
        <div className="mx-auto h-16 w-16 rounded-2xl bg-[#102D25] border-2 border-[#D4A94F]/50 text-[#D4A94F] flex items-center justify-center shadow-md">
          <CardIcon className="h-8 w-8 stroke-[2.2]" />
        </div>
        <div className="max-w-lg mx-auto space-y-2">
          <h2 className="text-xl sm:text-2xl font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
            Controle profissional de Cartões e Faturas
          </h2>
          <p className="text-xs sm:text-sm font-semibold text-[#526B61] dark:text-[#9AB3A8] leading-relaxed">
            Cadastre seus cartões com o dia de fechamento e vencimento. Cada compra entra automaticamente na fatura certa, sem misturar com o saldo bancário e sem risco de dupla contagem ao pagar a fatura.
          </p>
        </div>
        <div className="flex flex-wrap items-center justify-center gap-3 pt-1">
          <button
            type="button"
            onClick={onOpenNewCardModal}
            className="btn-duo btn-duo-green px-5 py-2.5 text-sm font-extrabold flex items-center gap-2"
          >
            <Plus className="h-4 w-4 stroke-[2.6]" />
            <span>Cadastrar Primeiro Cartão</span>
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Cabeçalho e Ações Rápidas */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h2 className="text-xl sm:text-2xl font-extrabold text-[#102D25] dark:text-[#FAF8F4] flex items-center gap-2.5">
            <CardIcon className="h-6 w-6 text-[#1C4939] dark:text-[#D4A94F]" />
            <span>Meus Cartões & Faturas</span>
          </h2>
          <p className="text-xs sm:text-sm font-semibold text-[#526B61] dark:text-[#9AB3A8]">
            Acompanhe o ciclo de fechamento, os lançamentos de cada fatura e liquide sem dupla contagem.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onOpenNewCardModal}
            className="btn-duo btn-duo-white text-xs sm:text-sm px-3.5 py-2 flex items-center gap-1.5"
          >
            <Plus className="h-4 w-4 text-[#1C4939] dark:text-[#D4A94F]" />
            <span>Novo Cartão</span>
          </button>
          <button
            type="button"
            onClick={onOpenNewPurchaseModal}
            className="btn-duo btn-duo-green text-xs sm:text-sm px-3.5 py-2 flex items-center gap-1.5"
          >
            <ShoppingBag className="h-4 w-4" />
            <span>Lançar Compra</span>
          </button>
          {selectedCard && (
            <button
              type="button"
              onClick={() => onOpenImportForCard(selectedCard.id)}
              className="btn-duo btn-duo-white text-xs sm:text-sm px-3.5 py-2 flex items-center gap-1.5"
            >
              <UploadCloud className="h-4 w-4 text-[#1C4939] dark:text-[#D4A94F]" />
              <span>Importar Fatura</span>
            </button>
          )}
        </div>
      </div>

      {/* Seletor Visual de Cartões */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
        {creditCards.map((card) => {
          const isSelected = card.id === selectedCardId;
          return (
            <div
              key={card.id}
              role="button"
              tabIndex={0}
              onClick={() => setSelectedCardId(card.id)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') {
                  e.preventDefault();
                  setSelectedCardId(card.id);
                }
              }}
              className={`text-left rounded-2xl p-5 transition-all relative overflow-hidden border-2 cursor-pointer ${
                isSelected
                  ? 'bg-gradient-to-br from-[#102D25] via-[#153A30] to-[#1C4939] text-[#FAF8F4] border-[#D4A94F] shadow-lg'
                  : 'bg-[#FAF8F4] dark:bg-[#102D25] text-[#102D25] dark:text-[#FAF8F4] border-[#D5CFC0] dark:border-[#214E3E] hover:border-[#1C4939] dark:hover:border-[#D4A94F]/70'
              }`}
            >
              <div className="flex items-start justify-between gap-2 mb-4">
                <div className="min-w-0">
                  <p className={`text-[10px] font-bold uppercase tracking-wider ${isSelected ? 'text-[#D4A94F]' : 'text-[#526B61] dark:text-[#9AB3A8]'}`}>
                    Cartão de Crédito
                  </p>
                  <h3 className="text-base sm:text-lg font-extrabold truncate mt-0.5">{card.name}</h3>
                </div>
                <div className="flex items-center gap-1 shrink-0">
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      onEditCard(card);
                    }}
                    title="Editar informações do cartão"
                    aria-label={`Editar cartão ${card.name}`}
                    className={`p-2 rounded-xl border transition-colors ${
                      isSelected
                        ? 'bg-[#0A1D17]/60 hover:bg-[#0A1D17] border-[#D4A94F]/35 text-[#D4A94F]'
                        : 'bg-[#EFECE3] dark:bg-[#16382E] hover:bg-[#E2DDD0] dark:hover:bg-[#1C4939] border-[#D5CFC0] dark:border-[#214E3E] text-[#1C4939] dark:text-[#D4A94F]'
                    }`}
                  >
                    <Pencil className="h-3.5 w-3.5 stroke-[2.3]" />
                  </button>
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      setCardToDelete(card);
                    }}
                    title="Excluir cartão"
                    aria-label={`Excluir cartão ${card.name}`}
                    className={`p-2 rounded-xl border transition-colors ${
                      isSelected
                        ? 'bg-[#0A1D17]/60 hover:bg-rose-950/80 border-white/15 hover:border-rose-400/50 text-[#9AB3A8] hover:text-rose-300'
                        : 'bg-[#EFECE3] dark:bg-[#16382E] hover:bg-rose-50 dark:hover:bg-rose-950/50 border-[#D5CFC0] dark:border-[#214E3E] text-[#526B61] hover:text-[#B93838]'
                    }`}
                  >
                    <Trash2 className="h-3.5 w-3.5 stroke-[2.3]" />
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-2 text-xs mb-3">
                <div>
                  <span className={`text-[10px] font-semibold block ${isSelected ? 'text-[#9AB3A8]' : 'text-[#526B61] dark:text-[#9AB3A8]'}`}>
                    Fecha dia
                  </span>
                  <strong className="font-numeric font-extrabold">Dia {card.closingDay}</strong>
                </div>
                <div>
                  <span className={`text-[10px] font-semibold block ${isSelected ? 'text-[#9AB3A8]' : 'text-[#526B61] dark:text-[#9AB3A8]'}`}>
                    Vence dia
                  </span>
                  <strong className="font-numeric font-extrabold">Dia {card.dueDay}</strong>
                </div>
              </div>

              <div className={`pt-3 border-t flex items-center justify-between text-xs ${
                isSelected ? 'border-white/15' : 'border-[#E2DDD0] dark:border-[#214E3E]'
              }`}>
                <span className={isSelected ? 'text-[#9AB3A8] font-semibold' : 'text-[#526B61] dark:text-[#9AB3A8] font-semibold'}>
                  Limite total
                </span>
                <span className="font-extrabold font-numeric">{formatValue(card.creditLimit)}</span>
              </div>
            </div>
          );
        })}
      </div>

      {/* Resumo de Limite do Cartão Selecionado */}
      {selectedCard && (
        <div className="card-duo p-5 space-y-3">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
            <div>
              <h3 className="text-sm sm:text-base font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
                Utilização do limite — {selectedCard.name}
              </h3>
              <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
                Compras feitas até o dia {selectedCard.closingDay} entram na fatura do mês corrente (vencimento dia {selectedCard.dueDay}).
              </p>
            </div>
            <div className="flex items-center gap-4 text-xs">
              <div>
                <span className="text-[10px] font-bold uppercase text-[#526B61] dark:text-[#9AB3A8] block">Comprometido</span>
                <strong className="text-sm font-extrabold text-[#B93838] dark:text-rose-400 font-numeric">
                  {formatValue(totalOpenAmount)}
                </strong>
              </div>
              <div>
                <span className="text-[10px] font-bold uppercase text-[#526B61] dark:text-[#9AB3A8] block">Disponível</span>
                <strong className="text-sm font-extrabold text-[#1C4939] dark:text-[#78C6A3] font-numeric">
                  {formatValue(Math.max(0, selectedCard.creditLimit - totalOpenAmount))}
                </strong>
              </div>
            </div>
          </div>

          <div className="space-y-1">
            <div className="h-2.5 w-full bg-[#E2DDD0] dark:bg-[#0A1D17] rounded-full overflow-hidden border border-[#D5CFC0] dark:border-[#214E3E]">
              <div
                className={`h-full rounded-full transition-all ${
                  usedPercent >= 90 ? 'bg-[#B93838]' : usedPercent >= 70 ? 'bg-[#D4A94F]' : 'bg-[#1C4939] dark:bg-[#78C6A3]'
                }`}
                style={{ width: `${usedPercent}%` }}
              />
            </div>
            <div className="flex justify-between text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8]">
              <span>{usedPercent}% utilizado em faturas abertas</span>
              <span className="font-numeric">Limite: {formatValue(selectedCard.creditLimit)}</span>
            </div>
          </div>
        </div>
      )}

      {/* Lista de Faturas do Cartão Selecionado */}
      <div className="space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="text-base font-extrabold text-[#102D25] dark:text-[#FAF8F4] flex items-center gap-2">
            <Receipt className="h-4 w-4 text-[#1C4939] dark:text-[#D4A94F]" />
            <span>Faturas por ciclo</span>
          </h3>
          <span className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] flex items-center gap-1">
            <ShieldCheck className="h-3.5 w-3.5 text-[#1C4939] dark:text-[#78C6A3]" />
            Pagamento sem dupla contagem
          </span>
        </div>

        {loadingInvoices ? (
          <div className="card-duo p-8 flex items-center justify-center gap-2 text-sm font-bold text-[#526B61] dark:text-[#9AB3A8]">
            <Loader2 className="h-4 w-4 animate-spin" />
            <span>Carregando faturas...</span>
          </div>
        ) : invoices.length === 0 ? (
          <div className="card-duo p-8 text-center space-y-3">
            <p className="text-sm font-bold text-[#355248] dark:text-[#B8C7C0]">
              Nenhuma fatura gerada para este cartão ainda.
            </p>
            <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] max-w-md mx-auto">
              Lance uma compra ou importe o PDF/CSV da sua fatura e o sistema organizará automaticamente cada ciclo de fechamento.
            </p>
            <div className="flex items-center justify-center gap-2.5 pt-1">
              <button
                type="button"
                onClick={onOpenNewPurchaseModal}
                className="btn-duo btn-duo-green text-xs px-4 py-2"
              >
                Lançar Compra no Cartão
              </button>
              {selectedCard && (
                <button
                  type="button"
                  onClick={() => onOpenImportForCard(selectedCard.id)}
                  className="btn-duo btn-duo-white text-xs px-4 py-2"
                >
                  Importar Fatura PDF/CSV
                </button>
              )}
            </div>
          </div>
        ) : (
          <div className="space-y-3">
            {invoices.map((inv) => {
              const cfg = statusConfig(inv.status);
              const StatusIcon = cfg.icon;
              const isExpanded = expandedInvoiceId === inv.id;
              const items = invoiceItemsMap[inv.id] || [];
              const total = inv.totalAmount ?? 0;
              const remaining = inv.remainingAmount ?? Math.max(0, total - inv.paidAmount);

              return (
                <div key={inv.id} className="card-duo overflow-hidden">
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setExpandedInvoiceId(isExpanded ? null : inv.id)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        setExpandedInvoiceId(isExpanded ? null : inv.id);
                      }
                    }}
                    className="p-4 sm:p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3 cursor-pointer hover:bg-[#EFECE3]/40 dark:hover:bg-[#16382E]/40 transition-colors"
                  >
                    <div className="flex items-start sm:items-center gap-3.5 min-w-0">
                      <div className="h-11 w-11 rounded-xl bg-[#102D25] border border-[#D4A94F]/40 text-[#D4A94F] flex items-center justify-center shrink-0">
                        <Calendar className="h-5 w-5" />
                      </div>
                      <div className="min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <h4 className="text-sm sm:text-base font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
                            Fatura {formatMonthRefPtBr(inv.referenceMonth)}
                          </h4>
                          <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-[10px] font-extrabold border ${cfg.cls}`}>
                            <StatusIcon className="h-3 w-3" />
                            {cfg.label}
                          </span>
                        </div>
                        <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] mt-0.5">
                          Fecha em <strong className="font-numeric">{formatDateBr(inv.closingDate)}</strong> • Vence em{' '}
                          <strong className="font-numeric">{formatDateBr(inv.dueDate)}</strong>
                          {typeof inv.transactionCount === 'number' ? ` • ${inv.transactionCount} item(ns)` : ''}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center justify-between sm:justify-end gap-3 shrink-0">
                      <div className="text-left sm:text-right">
                        <span className="text-[10px] font-bold uppercase text-[#526B61] dark:text-[#9AB3A8] block">
                          {inv.status === 'PAID' ? 'Total pago' : 'Total da fatura'}
                        </span>
                        <p className="text-base sm:text-lg font-extrabold font-numeric text-[#102D25] dark:text-[#FAF8F4]">
                          {formatValue(inv.status === 'PAID' ? inv.paidAmount || total : total)}
                        </p>
                        {inv.status !== 'PAID' && inv.paidAmount > 0 && (
                          <span className="text-[10px] font-bold text-[#1C4939] dark:text-[#78C6A3]">
                            Restam {formatValue(remaining)}
                          </span>
                        )}
                      </div>

                      {inv.status !== 'PAID' && (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setPayModalInvoice(inv);
                          }}
                          className="btn-duo btn-duo-green text-xs px-3 py-2 flex items-center gap-1.5"
                        >
                          <DollarSign className="h-3.5 w-3.5" />
                          <span>Pagar</span>
                        </button>
                      )}

                      <div className="p-1.5 rounded-lg text-[#526B61] dark:text-[#9AB3A8]">
                        {isExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
                      </div>
                    </div>
                  </div>

                  {/* Itens da Fatura Expandida */}
                  {isExpanded && (
                    <div className="border-t border-[#E2DDD0] dark:border-[#214E3E] bg-[#FAF8F4]/70 dark:bg-[#0A1D17]/50 px-4 py-3 sm:px-5">
                      {loadingItemsId === inv.id ? (
                        <div className="py-4 flex items-center justify-center gap-2 text-xs font-bold text-[#526B61] dark:text-[#9AB3A8]">
                          <Loader2 className="h-3.5 w-3.5 animate-spin" />
                          <span>Carregando compras desta fatura...</span>
                        </div>
                      ) : items.length === 0 ? (
                        <p className="py-3 text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8] text-center">
                          Nenhum lançamento detalhado vinculado a esta fatura.
                        </p>
                      ) : (
                        <div className="divide-y divide-[#E2DDD0]/70 dark:divide-[#214E3E]/70">
                          {items.map((item) => {
                            const cat = categories.find((c) => c.id === item.categoryId);
                            return (
                              <div key={item.id} className="py-2.5 flex items-center justify-between gap-3">
                                <div className="min-w-0">
                                  <div className="flex items-center gap-2 flex-wrap">
                                    <p className="text-xs sm:text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4] truncate">
                                      {item.description}
                                    </p>
                                    {item.installmentNumber && item.totalInstallments && (
                                      <span className="text-[10px] font-bold px-1.5 py-0.5 rounded bg-[#F7EFE0] dark:bg-[#16382E] text-[#102D25] dark:text-[#D4A94F] border border-[#D4A94F]/40 font-numeric">
                                        {item.installmentNumber}/{item.totalInstallments}
                                      </span>
                                    )}
                                    {cat && (
                                      <span className="text-[10px] font-bold px-1.5 py-0.5 rounded bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#78C6A3]">
                                        {cat.name}
                                      </span>
                                    )}
                                  </div>
                                  <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8] font-numeric">
                                    Compra em {formatDateBr(item.accrualDate)}
                                  </p>
                                </div>
                                <span className="text-xs sm:text-sm font-extrabold font-numeric text-[#B93838] dark:text-rose-400 shrink-0">
                                  {formatValue(item.amount)}
                                </span>
                              </div>
                            );
                          })}
                        </div>
                      )}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>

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
              O cartão e suas faturas serão removidos da aba <strong>Cartões & Faturas</strong>.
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
