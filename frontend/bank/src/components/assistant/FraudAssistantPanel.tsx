import { useEffect, useRef, useState } from 'react';
import { Bot, Send, ShieldAlert, X, Loader2 } from 'lucide-react';
import { assistantService } from '../../services/assistantService';
import type { ChatRequest, ChatResponse } from '../../types/api';

export interface AssistantContext {
  transactionId?: number;
  alertId?: number;
  fraudCaseId?: number;
  /** Human-readable label shown in the panel header, e.g. "TX-1024" */
  label?: string;
}

interface Message {
  role: 'user' | 'assistant';
  content: string;
  sources?: string[];
  requiresHumanReview?: boolean;
  isError?: boolean;
}

interface Props {
  context?: AssistantContext;
  onClose: () => void;
}

const MAX_MESSAGE_LENGTH = 500;

function SourceChip({ source }: { source: string }) {
  const label = source
    .replace(/_/g, ' ')
    .replace(/\b\w/g, (c) => c.toUpperCase());
  return (
    <span className="inline-block bg-slate-100 text-slate-600 text-xs font-medium rounded px-2 py-0.5">
      {label}
    </span>
  );
}

export function FraudAssistantPanel({ context, onClose }: Props) {
  const [messages, setMessages] = useState<Message[]>([]);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(false);
  const bottomRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLTextAreaElement>(null);

  // Auto-scroll to bottom when new message arrives
  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, loading]);

  // Focus input on open
  useEffect(() => {
    inputRef.current?.focus();
  }, []);

  // If context is provided, seed a starter message
  useEffect(() => {
    if (context?.label) {
      setMessages([
        {
          role: 'assistant',
          content: `Hello! I'm the Fraud Investigation Assistant. I'm ready to help you investigate ${context.label}. What would you like to know?`,
          sources: [],
          requiresHumanReview: false,
        },
      ]);
    } else {
      setMessages([
        {
          role: 'assistant',
          content:
            "Hello! I'm the Fraud Investigation Assistant. Ask me about any transaction, alert, or fraud case — for example: \"Why is transaction TX-1024 high risk?\" or \"Explain alert 42.\"",
          sources: [],
          requiresHumanReview: false,
        },
      ]);
    }
  }, [context?.label]);

  const sendMessage = async () => {
    const text = input.trim();
    if (!text || loading) return;

    const userMessage: Message = { role: 'user', content: text };
    setMessages((prev) => [...prev, userMessage]);
    setInput('');
    setLoading(true);

    try {
      const request: ChatRequest = {
        message: text,
        transactionId: context?.transactionId,
        alertId: context?.alertId,
        fraudCaseId: context?.fraudCaseId,
        sessionContext: context?.label,
      };
      const response: ChatResponse = await assistantService.chat(request);
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content: response.answer,
          sources: response.sources ?? [],
          requiresHumanReview: response.requiresHumanReview,
        },
      ]);
    } catch {
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content:
            'The AI explanation service is currently unavailable. You can still view the underlying risk and alert data directly on this page.',
          sources: [],
          requiresHumanReview: false,
          isError: true,
        },
      ]);
    } finally {
      setLoading(false);
    }
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      sendMessage();
    }
  };

  const remaining = MAX_MESSAGE_LENGTH - input.length;

  return (
    <div className="flex flex-col h-full bg-white">
      {/* Header */}
      <div className="flex items-center justify-between px-4 py-3 border-b border-slate-200 bg-slate-50 shrink-0">
        <div className="flex items-center gap-2">
          <Bot className="w-5 h-5 text-blue-600 shrink-0" />
          <div>
            <p className="text-sm font-semibold text-slate-900">Fraud Investigation Assistant</p>
            {context?.label && (
              <p className="text-xs text-slate-500">Context: {context.label}</p>
            )}
          </div>
        </div>
        <button
          onClick={onClose}
          className="p-1 rounded-md text-slate-400 hover:text-slate-600 hover:bg-slate-200 transition-colors"
          aria-label="Close assistant"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      {/* Messages */}
      <div className="flex-1 overflow-y-auto px-4 py-3 space-y-4">
        {messages.map((msg, i) => (
          <div
            key={i}
            className={`flex ${msg.role === 'user' ? 'justify-end' : 'justify-start'}`}
          >
            <div
              className={`max-w-[85%] rounded-lg px-3 py-2 text-sm leading-relaxed ${
                msg.role === 'user'
                  ? 'bg-blue-600 text-white'
                  : msg.isError
                  ? 'bg-amber-50 border border-amber-200 text-amber-800'
                  : 'bg-slate-100 text-slate-800'
              }`}
            >
              {/* Message content */}
              <p className="whitespace-pre-wrap">{msg.content}</p>

              {/* Human review warning */}
              {msg.role === 'assistant' && msg.requiresHumanReview && (
                <div className="mt-2 flex items-center gap-1.5 text-amber-600">
                  <ShieldAlert className="w-3.5 h-3.5 shrink-0" />
                  <span className="text-xs font-medium">Human review required</span>
                </div>
              )}

              {/* Sources */}
              {msg.role === 'assistant' &&
                msg.sources &&
                msg.sources.length > 0 && (
                  <div className="mt-2 flex flex-wrap gap-1">
                    <span className="text-xs text-slate-500 mr-1">Sources:</span>
                    {msg.sources.map((src, si) => (
                      <SourceChip key={si} source={src} />
                    ))}
                  </div>
                )}
            </div>
          </div>
        ))}

        {/* Loading indicator */}
        {loading && (
          <div className="flex justify-start">
            <div className="bg-slate-100 rounded-lg px-3 py-2 flex items-center gap-2">
              <Loader2 className="w-4 h-4 text-blue-500 animate-spin shrink-0" />
              <span className="text-sm text-slate-500">Investigating...</span>
            </div>
          </div>
        )}

        <div ref={bottomRef} />
      </div>

      {/* Input */}
      <div className="px-4 py-3 border-t border-slate-200 bg-slate-50 shrink-0">
        <div className="flex items-end gap-2">
          <div className="flex-1">
            <textarea
              ref={inputRef}
              value={input}
              onChange={(e) => setInput(e.target.value.slice(0, MAX_MESSAGE_LENGTH))}
              onKeyDown={handleKeyDown}
              placeholder="Ask about a transaction, alert, or fraud case..."
              rows={2}
              disabled={loading}
              className="w-full resize-none rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-1 focus:ring-blue-500 disabled:opacity-50 transition-all"
              aria-label="Chat message input"
            />
            <p className={`text-right text-xs mt-0.5 ${remaining <= 50 ? 'text-amber-600' : 'text-slate-400'}`}>
              {remaining} remaining
            </p>
          </div>
          <button
            onClick={sendMessage}
            disabled={!input.trim() || loading}
            className="mb-5 p-2.5 rounded-lg bg-blue-600 text-white hover:bg-blue-700 disabled:opacity-40 disabled:cursor-not-allowed transition-colors shrink-0"
            aria-label="Send message"
          >
            <Send className="w-4 h-4" />
          </button>
        </div>
        <p className="text-xs text-slate-400 text-center mt-1">
          Responses are grounded in actual system data only.
        </p>
      </div>
    </div>
  );
}
