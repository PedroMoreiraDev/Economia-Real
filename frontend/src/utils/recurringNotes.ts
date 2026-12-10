/**
 * Utilitário para higienização e exibição amigável de notas de transações.
 * Remove prefixos técnicos de auditoria (ex: RECURRING_BILL:uuid, RECURRING_EXPENSE:uuid, RECURRING_INCOME:uuid)
 * e descrições automáticas redundantes para o usuário final no extrato e em modais.
 */
export function cleanTransactionNotes(rawNotes?: string | null, description?: string): string {
  if (!rawNotes || !rawNotes.trim()) return '';

  let text = rawNotes.trim();

  // 1. Se contiver pipe '|', o conteúdo após o pipe geralmente é a anotação humana
  if (text.includes('|')) {
    const afterPipe = text.split('|').slice(1).join('|').trim();
    if (afterPipe) {
      text = afterPipe;
    }
  }

  // 2. Remove prefixos técnicos de UUID e identificadores de backend
  text = text
    .replace(/^RECURRING_BILL:[a-f0-9\-]+/i, '')
    .replace(/^RECURRING_EXPENSE:[a-f0-9\-]+/i, '')
    .replace(/^RECURRING_INCOME:[a-f0-9\-]+/i, '')
    .trim();

  // 3. Remove fração técnica no início (ex: "(1/12)", "(35/36)")
  text = text.replace(/^\(\d+\/\d+\)\s*/, '').trim();

  // 4. Remove traços, hífens ou pontuações que sobraram no início
  text = text.replace(/^[\s\-\|:]+/, '').trim();

  // 5. Trata geradores automáticos padrão como "Lançamento da despesa fixa: aluguel"
  const billMatch = text.match(/^lançamento d[aeo] (?:despesa fixa|custo fixo):?\s*(.*)$/i);
  if (billMatch) {
    const billDesc = billMatch[1]?.trim();
    if (!billDesc || (description && billDesc.toLowerCase() === description.toLowerCase().trim())) {
      return 'Custo fixo programado';
    }
    return `Custo fixo: ${billDesc}`;
  }

  // 6. Trata notas genéricas de despesas ou receitas recorrentes
  if (text.toLowerCase() === 'despesa recorrente programada' || text.toLowerCase() === 'despesa recorrente projetada') {
    return 'Despesa recorrente';
  }
  if (text.toLowerCase() === 'entrada recorrente projetada' || text.toLowerCase() === 'receita recorrente programada') {
    return 'Renda recorrente';
  }

  // 7. Se for estritamente igual à descrição da movimentação, omite para evitar redundância
  if (description && text.toLowerCase() === description.toLowerCase().trim()) {
    return '';
  }

  return text;
}

/**
 * Extrai EXCLUSIVAMENTE a observação manual digitada pelo usuário para preenchimento
 * de formulários de edição, ignorando rótulos sintéticos de recorrência/custo fixo
 * para evitar duplicação progressiva de texto ao salvar.
 */
export function extractEditableUserNotes(rawNotes?: string | null, description?: string): string {
  if (!rawNotes || !rawNotes.trim()) return '';
  const trimmed = rawNotes.trim();

  const isRecurring =
    trimmed.includes('RECURRING_BILL:') ||
    trimmed.includes('RECURRING_EXPENSE:') ||
    trimmed.includes('RECURRING_INCOME:');

  if (!isRecurring) {
    return trimmed;
  }

  // Formato backend: "RECURRING_X:uuid (1/3) | Tipo: Desc | Nota manual" ou "RECURRING_X:uuid - Tipo: Desc (1/3) | Nota manual"
  const parts = trimmed.split('|').map((p) => p.trim()).filter(Boolean);
  if (parts.length <= 1) {
    return '';
  }

  const candidate = parts[parts.length - 1];
  const lower = candidate.toLowerCase();
  if (
    lower === 'custo fixo programado' ||
    lower === 'despesa recorrente' ||
    lower === 'renda recorrente' ||
    lower.startsWith('lançamento do custo fixo:') ||
    lower.startsWith('lançamento da despesa fixa:') ||
    lower.startsWith('despesa recorrente:') ||
    lower.startsWith('entrada recorrente:') ||
    lower.startsWith('importado via ')
  ) {
    return '';
  }
  if (description && lower === description.toLowerCase().trim()) {
    return '';
  }
  return candidate;
}
