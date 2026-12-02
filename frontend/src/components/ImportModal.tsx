import React, { useState, useEffect } from 'react';
import { UploadCloud, FileText, CheckCircle2, AlertCircle, X, CreditCard as CardIcon, Calendar, Landmark, ShieldCheck, Plus } from 'lucide-react';
import { Account } from '../types/financial';
import { CreditCard } from '../types/card';
import { ImportStatementResult } from '../types/import';
import { uploadStatementApi } from '../services/importApi';
import { useAuth } from '../context/AuthContext';

interface ImportModalProps {
  isOpen: boolean;
  onClose: () => void;
  accounts: Account[];
  creditCards?: CreditCard[];
  preselectedCardId?: string | null;
  onOpenNewCardModal?: () => void;
  onImportCompleted: (importedMonth?: string) => void;
}

export const ImportModal: React.FC<ImportModalProps> = ({
  isOpen,
  onClose,
  accounts,
  creditCards = [],
  preselectedCardId = null,
  onOpenNewCardModal,
  onImportCompleted,
}) => {
  const { token } = useAuth();
  const [file, setFile] = useState<File | null>(null);
  const [destinationMode, setDestinationMode] = useState<'account' | 'card'>('account');
  const [selectedAccountId, setSelectedAccountId] = useState<string>('');
  const [selectedCardId, setSelectedCardId] = useState<string>('');
  const [invoiceMonth, setInvoiceMonth] = useState<string>('');
  const [isCreditCardFormat, setIsCreditCardFormat] = useState<boolean>(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<ImportStatementResult | null>(null);

  useEffect(() => {
    if (isOpen) {
      if (preselectedCardId) {
        setDestinationMode('card');
        setSelectedCardId(preselectedCardId);
        setIsCreditCardFormat(true);
      } else if (accounts.length > 0 && !selectedAccountId) {
        setSelectedAccountId(accounts[0].id);
      }
      if (creditCards.length > 0 && !selectedCardId && !preselectedCardId) {
        setSelectedCardId(creditCards[0].id);
      }
    }
  }, [isOpen, preselectedCardId, accounts, creditCards]);

  if (!isOpen) return null;

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files && e.target.files[0]) {
      const selected = e.target.files[0];
      const lower = selected.name.toLowerCase();
      if (!lower.endsWith('.ofx') && !lower.endsWith('.csv') && !lower.endsWith('.xlsx') && !lower.endsWith('.xls') && !lower.endsWith('.pdf')) {
        setError('Selecione apenas arquivos .ofx, .csv, .xlsx, .xls ou faturas em .pdf.');
        setFile(null);
        return;
      }
      setError(null);
      setFile(selected);
      setResult(null);

      const isCardFile =
        lower.endsWith('.pdf') ||
        lower.includes('fatura') ||
        lower.includes('cartao') ||
        lower.includes('cartão') ||
        lower.includes('card') ||
        lower.includes('nubank') ||
        lower.includes('credito') ||
        lower.includes('crédito') ||
        lower.includes('invoice');

      setIsCreditCardFormat(isCardFile);
      if (isCardFile && creditCards.length > 0 && !preselectedCardId) {
        setDestinationMode('card');
      }
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token || !file) return;

    setError(null);
    setLoading(true);

    try {
      const useCardDestination = destinationMode === 'card' && selectedCardId;
      const targetAccId = useCardDestination ? null : (selectedAccountId || (accounts.length > 0 ? accounts[0].id : undefined));
      const targetCardId = useCardDestination ? selectedCardId : null;
      const targetInvoiceDate = useCardDestination && invoiceMonth ? `${invoiceMonth}-01` : null;

      const res = await uploadStatementApi(
        token,
        targetAccId,
        file,
        useCardDestination ? true : isCreditCardFormat,
        targetCardId,
        targetInvoiceDate
      );
      setResult(res);
      setFile(null);
      onImportCompleted(res.referenceMonth);
    } catch (err: unknown) {
      if (err instanceof Error) {
        setError(err.message);
      } else {
        setError('Falha no upload do arquivo.');
      }
    } finally {
      setLoading(false);
    }
  };

  const handleReset = () => {
    setResult(null);
    setFile(null);
    setError(null);
    setInvoiceMonth('');
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-[#0A1D17]/70 backdrop-blur-sm animate-fade-in overflow-y-auto"
      onClick={onClose}
    >
      <div
        className="w-full max-w-lg rounded-3xl bg-[#FAF8F4] dark:bg-[#102D25] border-2 border-[#D5CFC0] dark:border-[#214E3E] shadow-2xl p-5 sm:p-7 relative max-h-[92vh] overflow-y-auto"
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
          <div className="h-12 w-12 rounded-2xl bg-[#102D25] dark:bg-[#16382E] border-2 border-[#D4A94F]/50 text-[#D4A94F] flex items-center justify-center shadow-sm">
            <UploadCloud className="h-6 w-6 stroke-[2.4]" />
          </div>
          <div>
            <h2 className="text-xl sm:text-2xl font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
              Importar Extrato ou Fatura
            </h2>
            <p className="text-xs sm:text-sm font-semibold text-[#526B61] dark:text-[#9AB3A8]">
              OFX, CSV, Excel e faturas PDF com anti-duplicação automática
            </p>
          </div>
        </div>

        {error && (
          <div className="mb-4 p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-[#B93838]/50 flex items-center gap-2 text-xs sm:text-sm font-bold text-[#B93838] dark:text-rose-300">
            <AlertCircle className="h-5 w-5 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {result ? (
          <div className="space-y-4 py-2 animate-fade-in">
            <div className="p-4 rounded-2xl bg-[#E6EFEA] dark:bg-[#16382E] border border-[#1C4939]/30 dark:border-[#2B6B54] text-[#102D25] dark:text-[#FAF8F4] space-y-2.5">
              <div className="flex items-center gap-2 text-sm font-extrabold text-[#1C4939] dark:text-[#D4A94F]">
                <CheckCircle2 className="h-5 w-5 stroke-[2.5]" />
                <span>Importação concluída com sucesso</span>
              </div>
              <p className="text-xs font-semibold text-[#355248] dark:text-[#B8C7C0]">{result.message}</p>

              {result.referenceMonthDisplay && (
                <div className="flex items-center gap-2 pt-1">
                  <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-xl bg-white dark:bg-[#102D25] border border-[#D5CFC0] dark:border-[#214E3E] text-xs font-extrabold text-[#1C4939] dark:text-[#D4A94F] shadow-2xs">
                    <Calendar className="h-4 w-4 shrink-0" />
                    <span>
                      Período de referência:{' '}
                      <strong className="text-[#102D25] dark:text-[#FAF8F4] underline decoration-[#D4A94F] decoration-2">
                        {result.referenceMonthDisplay}
                      </strong>
                    </span>
                  </div>
                </div>
              )}
            </div>

            <div className="grid grid-cols-2 gap-3 text-center">
              <div className="p-4 rounded-2xl bg-white dark:bg-[#16382E] border border-[#D5CFC0] dark:border-[#214E3E]">
                <span className="text-[10px] font-extrabold uppercase tracking-wider text-[#526B61] dark:text-[#9AB3A8]">
                  Novos Lançamentos
                </span>
                <p className="text-2xl font-extrabold text-[#1C4939] dark:text-[#78C6A3] font-numeric mt-1">
                  {result.importedCount}
                </p>
              </div>
              <div className="p-4 rounded-2xl bg-white dark:bg-[#16382E] border border-[#D5CFC0] dark:border-[#214E3E]">
                <span className="text-[10px] font-extrabold uppercase tracking-wider text-[#526B61] dark:text-[#9AB3A8]">
                  Duplicados Ignorados
                </span>
                <p className="text-2xl font-extrabold text-[#D4A94F] font-numeric mt-1">{result.skippedCount}</p>
              </div>
            </div>

            <div className="flex justify-end gap-3 pt-3 border-t border-[#E2DDD0] dark:border-[#214E3E]">
              <button
                type="button"
                onClick={handleReset}
                className="btn-duo btn-duo-white px-5 py-2.5 text-xs sm:text-sm font-extrabold"
              >
                Importar Outro Arquivo
              </button>
              <button
                type="button"
                onClick={() => {
                  if (result?.referenceMonth) {
                    onImportCompleted(result.referenceMonth);
                  }
                  onClose();
                }}
                className="btn-duo btn-duo-green px-5 py-2.5 text-xs sm:text-sm font-extrabold"
              >
                Concluir
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4">
            {/* 1. Escolha do Destino: Conta Bancária vs. Cartão de Crédito */}
            <div className="space-y-2">
              <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                O que você está importando?
              </label>
              <div className="grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  onClick={() => {
                    setDestinationMode('account');
                    setIsCreditCardFormat(false);
                  }}
                  className={`p-3 rounded-2xl border-2 text-left transition-all flex items-start gap-2.5 ${
                    destinationMode === 'account'
                      ? 'bg-[#E6EFEA] dark:bg-[#16382E] border-[#1C4939] dark:border-[#D4A94F] shadow-xs'
                      : 'bg-white dark:bg-[#0A1D17] border-[#D5CFC0] dark:border-[#214E3E] hover:border-[#1C4939]/50'
                  }`}
                >
                  <Landmark className={`h-5 w-5 shrink-0 mt-0.5 ${destinationMode === 'account' ? 'text-[#1C4939] dark:text-[#D4A94F]' : 'text-[#526B61]'}`} />
                  <div>
                    <p className="text-xs font-extrabold text-[#102D25] dark:text-[#FAF8F4]">Extrato Bancário</p>
                    <p className="text-[10px] font-semibold text-[#526B61] dark:text-[#9AB3A8] leading-snug mt-0.5">
                      Conta corrente, PIX e débito
                    </p>
                  </div>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    setDestinationMode('card');
                    setIsCreditCardFormat(true);
                  }}
                  className={`p-3 rounded-2xl border-2 text-left transition-all flex items-start gap-2.5 ${
                    destinationMode === 'card'
                      ? 'bg-[#E6EFEA] dark:bg-[#16382E] border-[#1C4939] dark:border-[#D4A94F] shadow-xs'
                      : 'bg-white dark:bg-[#0A1D17] border-[#D5CFC0] dark:border-[#214E3E] hover:border-[#1C4939]/50'
                  }`}
                >
                  <CardIcon className={`h-5 w-5 shrink-0 mt-0.5 ${destinationMode === 'card' ? 'text-[#1C4939] dark:text-[#D4A94F]' : 'text-[#526B61]'}`} />
                  <div>
                    <p className="text-xs font-extrabold text-[#102D25] dark:text-[#FAF8F4]">Fatura de Cartão</p>
                    <p className="text-[10px] font-semibold text-[#526B61] dark:text-[#9AB3A8] leading-snug mt-0.5">
                      Aloca no ciclo de fechamento
                    </p>
                  </div>
                </button>
              </div>
            </div>

            {/* 2. Seletor específico do destino escolhido */}
            {destinationMode === 'card' ? (
              <div className="p-3.5 rounded-2xl bg-white dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] space-y-3">
                {creditCards.length > 0 ? (
                  <>
                    <div className="space-y-1.5">
                      <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                        Cartão de crédito de destino
                      </label>
                      <select
                        value={selectedCardId}
                        onChange={(e) => setSelectedCardId(e.target.value)}
                        className="w-full px-3.5 py-2 bg-[#FAF8F4] dark:bg-[#102D25] border border-[#D5CFC0] dark:border-[#214E3E] rounded-xl text-xs sm:text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F]"
                      >
                        {creditCards.map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.name} (fecha dia {c.closingDay} • vence dia {c.dueDay})
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="space-y-1.5">
                      <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                        Mês de referência da fatura <span className="font-semibold opacity-70">(opcional)</span>
                      </label>
                      <input
                        type="month"
                        value={invoiceMonth}
                        onChange={(e) => setInvoiceMonth(e.target.value)}
                        className="w-full px-3.5 py-2 bg-[#FAF8F4] dark:bg-[#102D25] border border-[#D5CFC0] dark:border-[#214E3E] rounded-xl text-xs sm:text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] font-numeric focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F]"
                      />
                      <p className="text-[11px] font-medium text-[#526B61] dark:text-[#9AB3A8]">
                        Deixe vazio para alocar cada compra automaticamente pelo dia de fechamento do cartão, ou escolha o mês para jogar todo o arquivo nesta fatura.
                      </p>
                    </div>
                  </>
                ) : (
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2.5 text-xs">
                    <p className="font-semibold text-[#526B61] dark:text-[#9AB3A8]">
                      Cadastre um cartão de crédito para vincular automaticamente suas faturas ao ciclo de fechamento.
                    </p>
                    {onOpenNewCardModal && (
                      <button
                        type="button"
                        onClick={() => {
                          onClose();
                          onOpenNewCardModal();
                        }}
                        className="btn-duo btn-duo-green text-xs px-3 py-1.5 flex items-center gap-1 shrink-0"
                      >
                        <Plus className="h-3.5 w-3.5" />
                        <span>Cadastrar Cartão</span>
                      </button>
                    )}
                  </div>
                )}
              </div>
            ) : (
              <div className="p-3.5 rounded-2xl bg-white dark:bg-[#0A1D17] border border-[#D5CFC0] dark:border-[#214E3E] space-y-2.5">
                {accounts.length > 0 && (
                  <div className="space-y-1.5">
                    <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                      Conta bancária de destino
                    </label>
                    <select
                      value={selectedAccountId}
                      onChange={(e) => setSelectedAccountId(e.target.value)}
                      className="w-full px-3.5 py-2 bg-[#FAF8F4] dark:bg-[#102D25] border border-[#D5CFC0] dark:border-[#214E3E] rounded-xl text-xs sm:text-sm font-bold text-[#102D25] dark:text-[#FAF8F4] focus:outline-none focus:border-[#1C4939] dark:focus:border-[#D4A94F]"
                    >
                      {accounts.map((acc) => (
                        <option key={acc.id} value={acc.id}>
                          {acc.name}
                        </option>
                      ))}
                    </select>
                  </div>
                )}
                <div className="flex items-start gap-2 text-[11px] font-semibold text-[#1C4939] dark:text-[#78C6A3]">
                  <ShieldCheck className="h-4 w-4 shrink-0 mt-0.5" />
                  <span>
                    Proteção ativa: linhas como &ldquo;Pagamento de Fatura&rdquo; no extrato são classificadas automaticamente como liquidação, evitando dupla contagem.
                  </span>
                </div>
              </div>
            )}

            {/* 3. Upload do Arquivo */}
            <div className="space-y-1.5">
              <label className="block text-xs font-extrabold text-[#355248] dark:text-[#B8C7C0]">
                Arquivo (.OFX, .CSV, .XLSX, .XLS ou .PDF)
              </label>
              <div className="border-2 border-dashed border-[#1C4939]/40 dark:border-[#D4A94F]/40 hover:border-[#1C4939] dark:hover:border-[#D4A94F] rounded-2xl p-5 text-center cursor-pointer transition-colors relative bg-white/70 dark:bg-[#0A1D17]/70">
                <input
                  type="file"
                  required
                  accept=".ofx,.csv,.xlsx,.xls,.pdf"
                  onChange={handleFileChange}
                  className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
                />
                <div className="space-y-2 pointer-events-none">
                  <div className="inline-flex items-center justify-center h-11 w-11 rounded-2xl bg-[#E6EFEA] dark:bg-[#16382E] text-[#1C4939] dark:text-[#D4A94F] border border-[#1C4939]/25 dark:border-[#D4A94F]/35">
                    <FileText className="h-5 w-5 stroke-[2.3]" />
                  </div>
                  {file ? (
                    <div>
                      <p className="text-xs sm:text-sm font-extrabold text-[#102D25] dark:text-[#78C6A3]">{file.name}</p>
                      <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8]">
                        {(file.size / 1024).toFixed(1)} KB • Pronto para importar
                      </p>
                    </div>
                  ) : (
                    <div>
                      <p className="text-xs sm:text-sm font-extrabold text-[#102D25] dark:text-[#FAF8F4]">
                        Arraste ou clique para selecionar o arquivo
                      </p>
                      <p className="text-[11px] font-semibold text-[#526B61] dark:text-[#9AB3A8]">
                        Extratos bancários ou faturas digitais de cartão
                      </p>
                    </div>
                  )}
                </div>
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
                disabled={loading || !file}
                className="btn-duo btn-duo-green px-5 py-2.5 text-xs sm:text-sm font-extrabold disabled:opacity-50"
              >
                {loading ? 'Processando...' : destinationMode === 'card' && selectedCardId ? 'Importar Fatura' : 'Importar Extrato'}
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
};
