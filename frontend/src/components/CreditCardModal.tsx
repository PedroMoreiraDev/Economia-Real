import React, { useEffect, useState } from 'react';
import { CreditCard as CardIcon, X, AlertCircle, CalendarClock, Info } from 'lucide-react';
import { CreditCard, CreateCardPayload, UpdateCardPayload } from '../types/card';
import { createCreditCardApi, updateCreditCardApi } from '../services/cardApi';
import { useAuth } from '../context/AuthContext';
import { CurrencyInput } from './CurrencyInput';

interface CreditCardModalProps {
  isOpen: boolean;
  onClose: () => void;
  onCardCreated: () => void;
  cardToEdit?: CreditCard | null;
}

export const CreditCardModal: React.FC<CreditCardModalProps> = ({
  isOpen,
  onClose,
  onCardCreated,
  cardToEdit = null,
}) => {
  const { token } = useAuth();
  const isEditing = Boolean(cardToEdit);

  const [name, setName] = useState('');
  const [creditLimit, setCreditLimit] = useState('');
  const [closingDay, setClosingDay] = useState('10');
  const [dueDay, setDueDay] = useState('17');
  const [initialOpenInvoiceAmount, setInitialOpenInvoiceAmount] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (isOpen) {
      setError(null);
      if (cardToEdit) {
        setName(cardToEdit.name);
        setCreditLimit(cardToEdit.creditLimit > 0 ? cardToEdit.creditLimit.toFixed(2) : '');
        setClosingDay(String(cardToEdit.closingDay));
        setDueDay(String(cardToEdit.dueDay));
        setInitialOpenInvoiceAmount('');
      } else {
        setName('');
        setCreditLimit('');
        setClosingDay('10');
        setDueDay('17');
        setInitialOpenInvoiceAmount('');
      }
    }
  }, [isOpen, cardToEdit]);

  if (!isOpen) return null;

  const closingNum = Math.min(31, Math.max(1, parseInt(closingDay, 10) || 10));
  const dueNum = Math.min(31, Math.max(1, parseInt(dueDay, 10) || 17));
  const nextCycleStartDay = closingNum >= 31 ? 1 : closingNum + 1;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;
    setError(null);
    setLoading(true);

    try {
      const parsedLimit = parseFloat(creditLimit);
      if (isNaN(parsedLimit) || parsedLimit < 0 || (!isEditing && parsedLimit <= 0)) {
        throw new Error('Informe um limite de crédito válido.');
      }

      if (isEditing && cardToEdit) {
        const payload: UpdateCardPayload = {
          name: name.trim(),
          creditLimit: parsedLimit,
          closingDay: closingNum,
          dueDay: dueNum,
        };
        await updateCreditCardApi(token, cardToEdit.id, payload);
      } else {
        const parsedInitialInvoice = initialOpenInvoiceAmount ? parseFloat(initialOpenInvoiceAmount) : 0;
        const payload: CreateCardPayload = {
          name: name.trim(),
          creditLimit: parsedLimit,
          closingDay: closingNum,
          dueDay: dueNum,
          ...(parsedInitialInvoice > 0 ? { initialOpenInvoiceAmount: parsedInitialInvoice } : {}),
        };
        await createCreditCardApi(token, payload);
      }

      onCardCreated();
      onClose();
    } catch (err: unknown) {
      if (err instanceof Error) {
        setError(err.message);
      } else {
        setError(isEditing ? 'Falha ao atualizar cartão.' : 'Falha ao cadastrar cartão.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#0A1D17]/70 backdrop-blur-sm animate-fade-in overflow-y-auto"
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
          <div className="h-12 w-12 rounded-2xl bg-[#102D25] dark:bg-[#16382E] border-2 border-[#D4A94F]/60 text-[#D4A94F] flex items-center justify-center shadow-sm">
            <CardIcon className="h-6 w-6 stroke-[2.3]" />
          </div>
          <div>
            <h2 className="text-xl font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
              {isEditing ? 'Editar Cartão' : 'Novo Cartão de Crédito'}
            </h2>
            <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
              {isEditing
                ? 'Atualize nome, limite ou datas de fechamento e vencimento'
                : 'Configure fechamento, vencimento e fatura em andamento'}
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
          <div className="space-y-1.5">
            <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
              Nome do cartão
            </label>
            <input
              type="text"
              required
              placeholder="Ex: Nubank Ultravioleta, Itaú Black, XP Visa"
              value={name}
              onChange={(e) => setName(e.target.value)}
              className="w-full px-4 py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] placeholder-[#526B61]/50 focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F] transition-all"
            />
          </div>

          <div className="space-y-1.5">
            <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
              Limite total (R$)
            </label>
            <CurrencyInput
              value={creditLimit}
              onChangeValue={(val) => setCreditLimit(val > 0 ? val.toString() : '')}
              placeholder="0,00"
              className="py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4] focus:border-[#1C4939] dark:focus:border-[#D4A94F]"
            />
          </div>

          <div className="grid grid-cols-2 gap-3.5">
            <div className="space-y-1.5">
              <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                Dia de fechamento
              </label>
              <input
                type="number"
                min="1"
                max="31"
                required
                value={closingDay}
                onChange={(e) => setClosingDay(e.target.value)}
                className="w-full px-4 py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4] font-numeric focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F] transition-all"
              />
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                Dia de vencimento
              </label>
              <input
                type="number"
                min="1"
                max="31"
                required
                value={dueDay}
                onChange={(e) => setDueDay(e.target.value)}
                className="w-full px-4 py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4] font-numeric focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F] transition-all"
              />
            </div>
          </div>

          {/* Preview dinâmico do ciclo de fatura */}
          <div className="p-3 rounded-2xl bg-[#E6EFEA] dark:bg-[#16382E] border border-[#1C4939]/25 dark:border-[#2B6B54] flex items-start gap-2.5">
            <CalendarClock className="h-4 w-4 text-[#1C4939] dark:text-[#D4A94F] shrink-0 mt-0.5" />
            <p className="text-[11px] font-semibold text-[#102D25] dark:text-[#E8E4D9] leading-relaxed">
              Compras feitas até o <strong>dia {closingNum}</strong> entram na fatura do mês atual (venc.{' '}
              <strong>dia {dueNum}</strong>{dueNum < closingNum ? ' do mês seguinte' : ''}). Compras a partir do{' '}
              <strong>dia {nextCycleStartDay}</strong> entram automaticamente na próxima fatura.
            </p>
          </div>

          {isEditing ? (
            <div className="p-3 rounded-2xl bg-white dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] flex items-start gap-2">
              <Info className="h-4 w-4 text-[#526B61] dark:text-[#9AB3A8] shrink-0 mt-0.5" />
              <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8] leading-snug">
                Se você alterar o dia de fechamento ou vencimento, as faturas ainda em aberto são atualizadas automaticamente — faturas já pagas permanecem preservadas.
              </p>
            </div>
          ) : (
            <div className="space-y-1.5 pt-1">
              <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                Valor já acumulado na fatura aberta <span className="font-semibold opacity-70">(opcional)</span>
              </label>
              <CurrencyInput
                value={initialOpenInvoiceAmount}
                onChangeValue={(val) => setInitialOpenInvoiceAmount(val > 0 ? val.toString() : '')}
                placeholder="0,00"
                className="py-2.5 bg-white dark:bg-[#0A1D17] border-2 border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4] focus:border-[#1C4939] dark:focus:border-[#D4A94F]"
              />
              <p className="text-[11px] font-medium text-[#526B61] dark:text-[#9AB3A8] leading-snug">
                Começando no meio do mês? Se já tiver compras anteriores na fatura aberta (e não for importar o PDF dela), informe o valor aqui para o Saldo Livre bater com o banco.
              </p>
            </div>
          )}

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
              disabled={loading}
              className="btn-duo btn-duo-green px-5 py-2.5 text-xs sm:text-sm font-extrabold disabled:opacity-50"
            >
              {loading ? 'Salvando...' : isEditing ? 'Salvar Alterações' : 'Salvar Cartão'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
