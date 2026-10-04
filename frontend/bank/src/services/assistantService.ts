import { api } from './api';
import type { ChatRequest, ChatResponse } from '../types/api';

/**
 * Service for the Fraud Investigation Assistant chatbot.
 * Calls POST /api/fraud-assistant/chat — JWT token is attached automatically by the api interceptor.
 * bankId is NEVER sent from the frontend — the backend derives it from the JWT.
 */
export const assistantService = {
  async chat(request: ChatRequest): Promise<ChatResponse> {
    const response = await api.post<ChatResponse>('/fraud-assistant/chat', request);
    return response.data;
  },
};
