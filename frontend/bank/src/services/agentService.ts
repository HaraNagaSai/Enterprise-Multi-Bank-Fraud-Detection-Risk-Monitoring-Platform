import { api } from './api';
import type {
  AgentRiskAssessmentResponse,
  PrioritizedAlertResponse,
  ContextRiskResponse,
  RulePolicyResponse,
  FeedbackResponse,
} from '../types/api';

export const agentService = {
  /** Trigger a risk assessment for a transaction (POST → 202 Accepted). */
  async triggerRiskAssessment(transactionId: number | string): Promise<{ status: string; message: string }> {
    const response = await api.post(`/agent/risk-assessment/${transactionId}`);
    return response.data;
  },

  /** Fetch the latest risk assessment. Returns null on 404. */
  async getRiskAssessment(transactionId: number | string): Promise<AgentRiskAssessmentResponse | null> {
    try {
      const response = await api.get<AgentRiskAssessmentResponse>(`/agent/risk-assessment/${transactionId}`);
      return response.data;
    } catch (error: unknown) {
      const axiosError = error as { response?: { status?: number } };
      if (axiosError?.response?.status === 404) return null;
      throw error;
    }
  },

  /** Trigger alert prioritization for a given alert (POST → 202 Accepted). */
  async triggerPrioritization(alertId: number | string): Promise<{ status: string; message: string }> {
    const response = await api.post(`/agent/alerts/${alertId}/prioritize`);
    return response.data;
  },

  /** Fetch all prioritized alerts sorted by priorityScore descending. */
  async getPrioritizedAlerts(): Promise<PrioritizedAlertResponse[]> {
    const response = await api.get<PrioritizedAlertResponse[]>('/agent/alerts/prioritized');
    return response.data;
  },

  /** Gap 2: Fetch context risk analysis for a transaction. */
  async getContextRisk(transactionId: number | string): Promise<ContextRiskResponse | null> {
    try {
      const response = await api.get<ContextRiskResponse>(`/context-risk/${transactionId}`);
      return response.data;
    } catch (error: unknown) {
      const axiosError = error as { response?: { status?: number } };
      if (axiosError?.response?.status === 404) return null;
      throw error;
    }
  },

  /** Gap 4: Fetch effective rule policies for a bank. */
  async getRulePolicies(bankId?: number): Promise<RulePolicyResponse[]> {
    const response = await api.get<RulePolicyResponse[]>('/rules/policies', {
      params: bankId ? { bankId } : undefined,
    });
    return response.data;
  },

  /** Gap 5: Submit analyst feedback for the Feedback Loop. */
  async submitFeedback(req: {
    transactionId: number;
    fraudCaseId?: number;
    analystVerdict: string;
    confidence?: number;
    notes?: string;
  }): Promise<FeedbackResponse> {
    const response = await api.post<FeedbackResponse>('/feedback', req);
    return response.data;
  },

  /** Gap 5: Get feedback history for a transaction. */
  async getFeedbackByTransaction(transactionId: number | string): Promise<FeedbackResponse[]> {
    const response = await api.get<FeedbackResponse[]>(`/feedback/transaction/${transactionId}`);
    return response.data;
  },

  /** Gap 5: Fetch feedback summary statistics. */
  async getFeedbackSummary(bankId?: number, days = 30): Promise<{
    totalEntries: number;
    verdictCounts: Record<string, number>;
    truePositiveRate: number;
    falsePositiveRate: number;
  }> {
    const response = await api.get('/feedback/summary', { params: { bankId, days } });
    return response.data;
  },
};
