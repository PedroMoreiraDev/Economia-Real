import { AnalyticsOverview } from '../types/analytics';
import { TransactionDateMode } from '../types/financial';

import { API_BASE_URL, notifyAuthExpired } from './apiConfig';

export async function fetchAnalyticsOverviewApi(
  token: string,
  month?: string,
  dateMode?: TransactionDateMode
): Promise<AnalyticsOverview> {
  const params = new URLSearchParams();
  if (month) params.append('month', month);
  if (dateMode && dateMode !== 'ACCRUAL') params.append('dateMode', dateMode);
  const query = params.toString();
  const url = query
    ? `${API_BASE_URL}/analytics/overview?${query}`
    : `${API_BASE_URL}/analytics/overview`;

  const res = await fetch(url, {
    headers: {
      'Accept': 'application/json',
      'Authorization': `Bearer ${token}`,
    },
  });

  if (!res.ok) {
    notifyAuthExpired(res.status);
    throw new Error('Falha ao carregar métricas analíticas.');
  }

  return res.json() as Promise<AnalyticsOverview>;
}
