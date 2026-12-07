import React, { useState, useEffect } from 'react';
import { Landmark, X, AlertCircle, Info } from 'lucide-react';
import { Account, AccountType, CreateAccountPayload, UpdateAccountPayload } from '../types/financial';
import { createAccountApi, updateAccountApi } from '../services/financialApi';
import { useAuth } from '../context/AuthContext';
import { CurrencyInput } from './CurrencyInput';

interface AccountModalProps {
  isOpen: boolean;
  onClose: () => void;
  onAccountSaved: () => void;
  accountToEdit?: Account | null;
}

export const AccountModal: React.FC<AccountModalProps> = ({
  isOpen,
  onClose,
  onAccountSaved,
  accountToEdit = null,
}) => {
  const { token } = useAuth();
  const isEditing = Boolean(accountToEdit);

  const [name, setName] = useState('');
  const [type, setType] = useState<AccountType>('CHECKING');
  const [balanceAbs, setBalanceAbs] = useState<number>(0);
  const [isNegative, setIsNegative] = useState<boolean>(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!isOpen) return;
    setError(null);
    if (accountToEdit) {
      const current = accountToEdit.currentBalance ?? accountToEdit.initialBalance ?? 0;
      setName(accountToEdit.name);
      setType(accountToEdit.type);
      setIsNegative(current < 0);
      setBalanceAbs(Math.abs(current));
    } else {
      setName('');
      setType('CHECKING');
      setIsNegative(false);
      setBalanceAbs(0);
    }
  }, [isOpen, accountToEdit]);

  if (!isOpen) return null;

  const signedBalance = balanceAbs === 0 ? 0 : isNegative ? -balanceAbs : balanceAbs;

  const formatBrl = (val: number) =>
    val.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;
    setError(null);
    setLoading(true);

    try {
      if (isEditing && accountToEdit) {
        const payload: UpdateAccountPayload = {
          name: name.trim(),
          type,
          targetCurrentBalance: signedBalance,
        };
        await updateAccountApi(token, accountToEdit.id, payload);
      } else {
        const payload: CreateAccountPayload = {
          name: name.trim(),
          type,
          initialBalance: signedBalance,
        };
        await createAccountApi(token, payload);
      }
      onAccountSaved();
      onClose();
    } catch (err: unknown) {
      if (err instanceof Error) {
        setError(err.message);
      } else {
        setError(isEditing ? 'Falha ao atualizar conta.' : 'Falha ao cadastrar conta.');
      }
    } finally {
      setLoading(false);
    }
  };

  const currentCalculated = accountToEdit
    ? accountToEdit.currentBalance ?? accountToEdit.initialBalance ?? 0
    : 0;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#0A1D17]/70 backdrop-blur-sm animate-fade-in"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md rounded-3xl bg-[#FAF8F4] dark:bg-[#102D25] border border-[#D5CFC0] dark:border-[#214E3E] shadow-2xl p-6 sm:p-7 relative overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <button
          type="button"
          onClick={onClose}
          className="absolute top-5 right-5 p-2 rounded-xl text-[#526B61] dark:text-[#9AB3A8] hover:bg-[#EFECE3] dark:hover:bg-[#16382E] transition-colors"
          title="Fechar"
          aria-label="Fechar modal"
        >
          <X className="h-5 w-5 stroke-[2.3]" />
        </button>

        <div className="flex items-center gap-3.5 mb-5">
          <div className="h-11 w-11 rounded-2xl bg-[#102D25] dark:bg-[#0A1D17] border border-[#D4A94F]/45 text-[#D4A94F] flex items-center justify-center shrink-0">
            <Landmark className="h-5 w-5 stroke-[2.3]" />
          </div>
          <div className="pr-8">
            <h2 className="text-lg sm:text-xl font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
              {isEditing ? 'Ajustar Saldo & Conta' : 'Nova Conta Bancária'}
            </h2>
            <p className="text-xs font-semibold text-[#526B61] dark:text-[#9AB3A8]">
              {isEditing
                ? 'Sincronize com o valor real que aparece no app do seu banco hoje'
                : 'Cadastre conta corrente, poupança, investimentos ou carteira'}
            </p>
          </div>
        </div>

        {error && (
          <div className="mb-4 p-3 rounded-2xl bg-rose-50 dark:bg-rose-950/60 border border-[#B93838]/40 flex items-center gap-2 text-xs font-bold text-[#B93838] dark:text-rose-300">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[#355248] dark:text-[#9AB3A8]">
              Nome da Conta
            </label>
            <input
              type="text"
              required
              maxLength={100}
              placeholder="Ex: Nubank, Itaú Corrente, Carteira"
              value={name}
              onChange={(e) => setName(e.target.value)}
              className="w-full px-4 py-2.5 bg-white dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] placeholder-[#8A9D95] focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F] transition-all"
            />
          </div>

          <div className="space-y-1.5">
            <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[#355248] dark:text-[#9AB3A8]">
              Tipo de Conta
            </label>
            <select
              value={type}
              onChange={(e) => setType(e.target.value as AccountType)}
              className="w-full px-4 py-2.5 bg-white dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F] transition-all"
            >
              <option value="CHECKING">Conta Corrente</option>
              <option value="SAVINGS">Conta Poupança</option>
              <option value="INVESTMENT">Investimentos</option>
              <option value="CASH">Dinheiro em Espécie / Carteira</option>
            </select>
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between gap-2">
              <label className="block text-[11px] font-extrabold uppercase tracking-wider text-[#355248] dark:text-[#9AB3A8]">
                {isEditing ? 'Saldo real no banco hoje (R$)' : 'Saldo atual na conta (R$)'}
              </label>
              <div className="inline-flex rounded-lg border border-[#D5CFC0] dark:border-[#214E3E] bg-[#EFECE3] dark:bg-[#0A1D17] p-0.5 text-[10px] font-extrabold">
                <button
                  type="button"
                  onClick={() => setIsNegative(false)}
                  className={`px-2 py-0.5 rounded-md transition-colors ${
                    !isNegative
                      ? 'bg-[#1C4939] text-[#FAF8F4]'
                      : 'text-[#526B61] dark:text-[#9AB3A8] hover:text-[#102D25]'
                  }`}
                >
                  + Positivo
                </button>
                <button
                  type="button"
                  onClick={() => setIsNegative(true)}
                  className={`px-2 py-0.5 rounded-md transition-colors ${
                    isNegative
                      ? 'bg-[#B93838] text-white'
                      : 'text-[#526B61] dark:text-[#9AB3A8] hover:text-[#102D25]'
                  }`}
                >
                  − Negativo
                </button>
              </div>
            </div>

            <CurrencyInput
              value={balanceAbs}
              onChangeValue={(val) => setBalanceAbs(val)}
              prefix={isNegative && balanceAbs > 0 ? '- R$' : 'R$'}
              placeholder="0,00"
              className={`py-2.5 bg-white dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] rounded-2xl text-sm font-extrabold focus:border-[#1C4939] dark:focus:border-[#D4A94F] ${
                isNegative && balanceAbs > 0
                  ? '!text-[#B93838] dark:!text-rose-400 !pl-12'
                  : '!text-[#102D25] dark:!text-[#FAF8F4]'
              }`}
            />

            {isEditing ? (
              <div className="rounded-xl bg-[#E6EFEA]/70 dark:bg-[#16382E]/80 border border-[#1C4939]/20 dark:border-[#2B6B54] p-3 text-[11px] font-semibold text-[#355248] dark:text-[#B8C7C0] space-y-1">
                <div className="flex items-center justify-between">
                  <span>Saldo calculado hoje no app:</span>
                  <strong className="font-numeric text-[#102D25] dark:text-[#FAF8F4]">
                    {formatBrl(currentCalculated)}
                  </strong>
                </div>
                <p className="flex items-start gap-1.5 text-[10px] text-[#526B61] dark:text-[#9AB3A8] pt-0.5 leading-relaxed">
                  <Info className="h-3.5 w-3.5 shrink-0 mt-0.5 text-[#1C4939] dark:text-[#D4A94F]" />
                  <span>
                    Ao salvar, o sistema ajusta automaticamente o saldo inicial desta conta para que ela feche em{' '}
                    <strong className="font-numeric text-[#102D25] dark:text-[#FAF8F4]">
                      {formatBrl(signedBalance)}
                    </strong>{' '}
                    sem alterar nenhum lançamento do seu extrato.
                  </span>
                </p>
              </div>
            ) : (
              <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8]">
                Informe quanto já existe nesta conta hoje. Você poderá ajustar esse saldo quando quiser.
              </p>
            )}
          </div>

          <div className="flex items-center justify-end gap-2.5 pt-3 border-t border-[#E2DDD0] dark:border-[#214E3E]">
            <button
              type="button"
              onClick={onClose}
              className="btn-duo btn-duo-white px-4 py-2 text-xs font-extrabold"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={loading || !name.trim()}
              className="btn-duo btn-duo-green px-5 py-2 text-xs font-extrabold disabled:opacity-50"
            >
              {loading ? 'Salvando...' : isEditing ? 'Salvar Ajuste' : 'Cadastrar Conta'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
