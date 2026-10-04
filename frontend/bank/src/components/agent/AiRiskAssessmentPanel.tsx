import { useCallback, useEffect, useRef, useState } from 'react';
import { Bot, ShieldAlert, ShieldCheck, Loader2 } from 'lucide-react';
import { Badge } from '../common/Badge';
import { Card, CardContent, CardHeader, CardTitle } from '../common/Card';
import { agentService } from '../../services/agentService';
import { authService } from '../../services/authService';
import type { AgentRiskAssessmentResponse, EnterpriseRoleType } from '../../types/api';

interface Props {
  transactionId: number;
}

const WRITE_ROLES: EnterpriseRoleType[] = [
  'PLATFORM_ADMIN', 'SUPER_ADMIN', 'BANK_ADMIN', 'FRAUD_ANALYST', 'RISK_OFFICER',
];

function canTrigger(): boolean {
  const user = authService.getStoredUser();
  if (!user) return false;
  return user.roles.some((r) => WRITE_ROLES.includes(r));
}

function riskVariant(level: string): 'danger' | 'warning' | 'success' | 'default' {
  switch (level) {
    case 'CRITICAL':
    case 'HIGH':
      return 'danger';
    case 'MEDIUM':
      return 'warning';
    case 'LOW':
      return 'success';
    default:
      return 'default';
  }
}

function actionVariant(action: string): 'danger' | 'warning' | 'success' | 'default' {
  switch (action) {
    case 'BLOCK':
      return 'danger';
    case 'REVIEW':
      return 'warning';
    case 'APPROVE':
      return 'success';
    default:
      return 'default';
  }
}

type PanelState = 'loading' | 'not-requested' | 'triggering' | 'polling' | 'completed' | 'unavailable' | 'failed' | 'error';

export function AiRiskAssessmentPanel({ transactionId }: Props) {
  const [panelState, setPanelState] = useState<PanelState>('loading');
  const [assessment, setAssessment] = useState<AgentRiskAssessmentResponse | null>(null);
  const pollRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const pollCount = useRef(0);

  const stopPolling = useCallback(() => {
    if (pollRef.current !== null) {
      clearInterval(pollRef.current);
      pollRef.current = null;
    }
  }, []);

  const resolveState = useCallback((result: AgentRiskAssessmentResponse | null) => {
    if (!result) {
      setPanelState('not-requested');
      return;
    }
    setAssessment(result);
    const s = result.executionStatus;
    if (s === 'COMPLETED') {
      setPanelState('completed');
    } else if (s === 'AGENT_DISABLED' || s === 'AGENT_UNAVAILABLE') {
      setPanelState('unavailable');
    } else {
      setPanelState('failed');
    }
  }, []);

  // initial load
  useEffect(() => {
    let alive = true;
    setPanelState('loading');
    agentService.getRiskAssessment(transactionId)
      .then((result) => { if (alive) resolveState(result); })
      .catch(() => { if (alive) setPanelState('error'); });
    return () => {
      alive = false;
      stopPolling();
    };
  }, [transactionId, resolveState, stopPolling]);

  const startPolling = useCallback(() => {
    pollCount.current = 0;
    setPanelState('polling');
    pollRef.current = setInterval(async () => {
      pollCount.current += 1;
      try {
        const result = await agentService.getRiskAssessment(transactionId);
        if (result) {
          stopPolling();
          resolveState(result);
          return;
        }
      } catch {
        // keep polling
      }
      if (pollCount.current >= 12) {
        stopPolling();
        setPanelState('not-requested');
      }
    }, 5000);
  }, [transactionId, resolveState, stopPolling]);

  const handleRequest = async () => {
    setPanelState('triggering');
    try {
      await agentService.triggerRiskAssessment(transactionId);
      startPolling();
    } catch {
      setPanelState('error');
    }
  };

  // ── render states ────────────────────────────────────────────────────────

  if (panelState === 'loading') {
    return (
      <div className="flex items-center gap-2 px-1 py-2 text-sm text-slate-400">
        <Loader2 className="w-4 h-4 animate-spin" />
        <span>Loading AI assessment...</span>
      </div>
    );
  }

  if (panelState === 'error') {
    return null; // silent fail — never break the page
  }

  if (panelState === 'not-requested') {
    if (!canTrigger()) return null;
    return (
      <Card>
        <CardContent className="flex items-center justify-between gap-4 py-4">
          <div className="flex items-center gap-3">
            <Bot className="w-5 h-5 text-slate-400 shrink-0" />
            <p className="text-sm text-slate-500">No AI risk assessment for this transaction yet.</p>
          </div>
          <button
            onClick={handleRequest}
            className="shrink-0 px-3 py-1.5 rounded-md bg-blue-600 text-white text-xs font-semibold hover:bg-blue-700 transition-colors"
          >
            Request AI Assessment
          </button>
        </CardContent>
      </Card>
    );
  }

  if (panelState === 'triggering' || panelState === 'polling') {
    return (
      <Card>
        <CardContent className="flex items-center gap-3 py-4">
          <Loader2 className="w-4 h-4 text-blue-500 animate-spin shrink-0" />
          <p className="text-sm text-slate-500">AI assessment in progress...</p>
        </CardContent>
      </Card>
    );
  }

  if (panelState === 'unavailable') {
    return (
      <Card>
        <CardContent className="flex items-center gap-3 py-4">
          <Bot className="w-4 h-4 text-slate-300 shrink-0" />
          <p className="text-sm text-slate-400">AI assessment not available for this transaction.</p>
        </CardContent>
      </Card>
    );
  }

  if (panelState === 'failed') {
    return (
      <Card className="border-amber-200">
        <CardContent className="flex items-center gap-3 py-4">
          <ShieldAlert className="w-4 h-4 text-amber-500 shrink-0" />
          <p className="text-sm text-amber-700">
            AI assessment encountered an error. Deterministic fraud scoring applies.
          </p>
        </CardContent>
      </Card>
    );
  }

  // ── COMPLETED ────────────────────────────────────────────────────────────

  if (!assessment) return null;

  const reasonCodes = assessment.reasonCodes ?? [];
  const evidence = (assessment.evidence ?? []).filter(Boolean);
  const confidencePct = typeof assessment.confidence === 'number'
    ? `${Math.round(assessment.confidence * 100)}%`
    : 'N/A';

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-2">
          <Bot className="w-5 h-5 text-blue-500 shrink-0" />
          <CardTitle>AI Risk Assessment</CardTitle>
        </div>
      </CardHeader>
      <CardContent>
        <div className="space-y-5">

          {/* Key signals row */}
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500 mb-1">Risk Level</p>
              <Badge variant={riskVariant(assessment.riskLevel)}>{assessment.riskLevel}</Badge>
            </div>
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500 mb-1">Confidence</p>
              <p className="text-sm font-semibold text-slate-900">{confidencePct}</p>
            </div>
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500 mb-1">Recommendation</p>
              <Badge variant={actionVariant(assessment.recommendedAction)}>
                {assessment.recommendedAction}
              </Badge>
            </div>
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500 mb-1">Human Review</p>
              {assessment.requiresHumanReview
                ? <span className="text-xs font-semibold text-amber-600 flex items-center gap-1"><ShieldAlert className="w-3 h-3" />Required</span>
                : <span className="text-xs font-semibold text-emerald-600 flex items-center gap-1"><ShieldCheck className="w-3 h-3" />Not Required</span>}
            </div>
          </div>

          {/* Human review banner */}
          {assessment.requiresHumanReview && (
            <div className="flex items-start gap-2 rounded-md bg-amber-50 border border-amber-200 px-3 py-2.5">
              <ShieldAlert className="w-4 h-4 text-amber-500 shrink-0 mt-0.5" />
              <p className="text-xs text-amber-700 font-medium">
                This transaction requires human review before any irreversible action.
              </p>
            </div>
          )}

          {/* Reason codes */}
          {reasonCodes.length > 0 && (
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500 mb-2">Reason Codes</p>
              <div className="flex flex-wrap gap-1.5">
                {reasonCodes.map((code, i) => (
                  <span
                    key={i}
                    className="inline-block bg-slate-100 text-slate-600 text-xs font-mono rounded px-2 py-0.5"
                  >
                    {code.trim()}
                  </span>
                ))}
              </div>
            </div>
          )}

          {/* Explanation */}
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500 mb-1">Explanation</p>
            <p className="text-sm text-slate-600 italic leading-relaxed">{assessment.explanation}</p>
          </div>

          {/* Evidence */}
          {evidence.length > 0 && (
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500 mb-1">Evidence</p>
              <ul className="space-y-1 list-disc list-inside">
                {evidence.map((item, i) => (
                  <li key={i} className="text-sm text-slate-600">{item.trim()}</li>
                ))}
              </ul>
            </div>
          )}

          {/* Footer */}
          <p className="text-xs text-slate-400 border-t border-slate-100 pt-3">
            Powered by{' '}
            <span className="font-medium">{assessment.llmProvider ?? 'AI'}</span>
            {assessment.modelName ? ` · ${assessment.modelName}` : ''}
            {assessment.promptVersion ? ` · prompt ${assessment.promptVersion}` : ''}
          </p>
        </div>
      </CardContent>
    </Card>
  );
}
