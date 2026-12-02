import React, { useEffect, useState } from 'react';
import { DollarSign, X, AlertCircle, ShieldCheck } from 'lucide-react';
import { CreditCardInvoice, PayInvoicePayload } from '../types/card';
import { Account } from '../types/financial';
import { payInvoiceApi } from '../services/cardApi';
import { useAuth } from '../context/AuthContext';
import { CurrencyInput } from './CurrencyInput';

interface PayInvoiceModalProps {
  isOpen: boolean;
  onClose: () => void;
  invoice: CreditCardInvoice | null;
  cardName: string;
  accounts: Account[];
  onInvoicePaid: () => void;
}

function formatBRL(val?: number): string {
  return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(val ?? 0);
}

export const PayInvoiceModal: React.FC<PayInvoiceModalProps> = ({
  isOpen,
  onClose,
  invoice,
  cardName,
  accounts,
  onInvoicePaid,
}) => {
  const { token } = useAuth();
  const [accountId, setAccountId] = useState('');
  const [paymentAmount, setPaymentAmount] = useState('');
  const [paymentDate, setPaymentDate] = useState(() => new Date().toISOString().split('T')[0]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (isOpen && invoice) {
      const suggested = invoice.remainingAmount && invoice.remainingAmount > 0
        ? invoice.remainingAmount
        : (invoice.totalAmount ?? 0);
      setPaymentAmount(suggested > 0 ? suggested.toFixed(2) : '');
      if (accounts.length > 0 && !accountId) {
        setAccountId(accounts[0].id);
      }
      setPaymentDate(new Date().toISOString().split('T')[0]);
      setError(null);
    }
  }, [isOpen, invoice, accounts]);

  if (!isOpen || !invoice) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token || !accountId) return;
    setError(null);
    setLoading(true);

    try {
      const parsedAmount = parseFloat(paymentAmount);
      if (isNaN(parsedAmount) || parsedAmount <= 0) {
        throw new Error('Valor do pagamento deve ser maior que zero.');
      }

      const payload: PayInvoicePayload = {
        accountId,
        paymentAmount: parsedAmount,
        paymentDate,
      };

      await payInvoiceApi(token, invoice.id, payload);
      onInvoicePaid();
      onClose();
    } catch (err: unknown) {
      if (err instanceof Error) {
        setError(err.message);
      } else {
        setError('Falha ao processar pagamento da fatura.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#0A1D17]/70 backdrop-blur-sm animate-fade-in"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md rounded-3xl bg-[#FAF8F4] dark:bg-[#102D25] border-2 border-[#D5CFC0] dark:border-[#214E3E] shadow-2xl p-6 sm:p-7 relative overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <button
          type="button"
          onClick={onClose}
          className="absolute top-5 right-5 p-2 rounded-xl text-[#526B61] dark:text-[#9AB3A8] hover:text-[#102D25] dark:hover:text-[#FAF8F4] hover:bg-[#EFECE3] dark:hover:bg-[#16382E] transition-colors"
          title="Fechar"
        >
          <X className="h-5 w-5 stroke-[2.5]" />
        </button>

        <div className="flex items-center gap-3.5 mb-5">
          <div className="h-12 w-12 rounded-2xl bg-[#1C4939] border-2 border-[#D4A94F]/50 text-[#D4A94F] flex items-center justify-center shadow-sm">
            <DollarSign className="h-6 w-6 stroke-[2.5]" />
          </div>
          <div>
            <h2 className="text-xl font-extrabold text-[#102D25] dark:text-[#FAF8F4]">Pagar Fatura</h2>
            <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
              {cardName} • Ref. {invoice.referenceMonth.slice(0, 7)}
            </p>
          </div>
        </div>

        {error && (
          <div className="mb-4 p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-[#B93838]/50 flex items-center gap-2 text-xs sm:text-sm font-bold text-[#B93838] dark:text-rose-300">
            <AlertCircle className="h-5 w-5 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="p-4 rounded-2xl bg-[#E6EFEA] dark:bg-[#16382E] border border-[#1C4939]/25 dark:border-[#2B6B54] text-xs font-semibold text-[#355248] dark:text-[#B8C7C0] space-y-2">
            <div className="flex justify-between items-center">
              <span>Vencimento da fatura</span>
              <span className="font-extrabold text-[#102D25] dark:text-[#FAF8F4] font-numeric">{invoice.dueDate}</span>
            </div>
            <div className="flex justify-between items-center">
              <span>Total da fatura</span>
              <span className="font-extrabold text-[#102D25] dark:text-[#FAF8F4] font-numeric">{formatBRL(invoice.totalAmount)}</span>
            </div>
            {invoice.paidAmount > 0 && (
              <div className="flex justify-between items-center">
                <span>Já pago</span>
                <span className="font-extrabold text-[#1C4939] dark:text-[#78C6A3] font-numeric">{formatBRL(invoice.paidAmount)}</span>
              </div>
            )}
            <div className="flex items-start gap-2 pt-2 border-t border-[#1C4939]/20 dark:border-[#2B6B54] text-[11px] text-[#1C4939] dark:text-[#D4A94F]">
              <ShieldCheck className="h-4 w-4 shrink-0 mt-0.5" />
              <span>Liquidação de passivo: debita a conta bancária e quita a fatura sem duplicar suas despesas do mês.</span>
            </div>
          </div>

          <div className="space-y-1.5">
            <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
              Conta bancária para débito
            </label>
            <select
              required
              value={accountId}
              onChange={(e) => setAccountId(e.target.value)}
              className="w-full px-4 py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F] transition-all"
            >
              <option value="">Selecione uma conta bancária...</option>
              {accounts.map((acc) => (
                <option key={acc.id} value={acc.id}>
                  {acc.name}
                </option>
              ))}
            </select>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div className="space-y-1.5">
              <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                Valor do pagamento (R$)
              </label>
              <CurrencyInput
                value={paymentAmount}
                onChangeValue={(val) => setPaymentAmount(val > 0 ? val.toString() : '')}
                placeholder="0,00"
                className="py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4] focus:border-[#1C4939] dark:focus:border-[#D4A94F]"
              />
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                Data do pagamento
              </label>
              <input
                type="date"
                required
                value={paymentDate}
                onChange={(e) => setPaymentDate(e.target.value)}
                className="w-full px-3.5 py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] font-numeric focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F]"
              />
            </div>
          </div>

          <div className="flex items-center justify-end gap-3 pt-4 border-t border-[#E2DDD0] dark:border-[#214E3E]">
            <button
              type="button"
              onClick={onClose}
              className="btn-duo btn-duo-white px-5 py-2.5 text-xs sm:text-sm font-extrabold"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={loading || accounts.length === 0}
              className="btn-duo btn-duo-green px-5 py-2.5 text-xs sm:text-sm font-extrabold disabled:opacity-50"
            >
              {loading ? 'Processando...' : 'Confirmar Pagamento'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
