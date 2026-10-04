import { useCallback, useEffect, useState } from 'react';
import { RefreshCw, Loader2 } from 'lucide-react';
import { Badge } from '../common/Badge';
import { Card, CardContent, CardHeader, CardTitle } from '../common/Card';
import { agentService } from '../../services/agentService';
import { authService } from '../../services/authService';
import type { EnterpriseRoleType, PrioritizedAlertResponse } from '../../types/api';

const WRITE_ROLES: EnterpriseRoleType[] = [
  'PLATFORM_ADMIN', 'SUPER_ADMIN', 'BANK_ADMIN', 'FRAUD_ANALYST', 'RISK_OFFICER',
];

function canReprioritize(): boolean {
  const user = authService.getStoredUser();
  if (!user) return false;
  return user.roles.some((r) => WRITE_ROLES.includes(r));
}

function priorityVariant(priority?: string): 'danger' | 'warning' | 'success' | 'default' {
  switch (priority) {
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

function queueLabel(q?: string): string {
  if (!q) return '';
  return q.replace(/_/g, ' ');
}

function truncate(text: string, max: number): { short: string; full: string; isTruncated: boolean } {
  if (text.length <= max) return { short: text, full: text, isTruncated: false };
  return { short: text.slice(0, max) + '…', full: text, isTruncated: true };
}

export function AlertPriorityQueue() {
  const [items, setItems] = useState<PrioritizedAlertResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [expanded, setExpanded] = useState<Record<number, boolean>>({});
  const [reprioritizing, setReprioritizing] = useState<Record<number, boolean>>({});
  const showReprioritize = canReprioritize();

  const load = useCallback(async (showSpinner = true) => {
    if (showSpinner) setLoading(true);
    setError('');
    try {
      const data = await agentService.getPrioritizedAlerts();
      setItems(data);
    } catch {
      setError('Unable to load priority queue.');
    } finally {
      if (showSpinner) setLoading(false);
    }
  }, []);

  useEffect(() => {
    let alive = true;
    load(true);
    const timer = window.setInterval(() => { if (alive) load(false); }, 30_000);
    return () => {
      alive = false;
      window.clearInterval(timer);
    };
  }, [load]);

  const handleReprioritize = async (alertId: number) => {
    setReprioritizing((prev) => ({ ...prev, [alertId]: true }));
    try {
      await agentService.triggerPrioritization(alertId);
    } catch {
      // ignore trigger errors silently
    }
    setTimeout(() => {
      load(false);
      setReprioritizing((prev) => ({ ...prev, [alertId]: false }));
    }, 5000);
  };

  const toggleExpand = (alertId: number) => {
    setExpanded((prev) => ({ ...prev, [alertId]: !prev[alertId] }));
  };

  if (loading) {
    return (
      <div className="flex items-center gap-2 py-6 text-sm text-slate-400">
        <Loader2 className="w-4 h-4 animate-spin" />
        <span>Loading priority queue...</span>
      </div>
    );
  }

  if (error) {
    return (
      <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
        {error}
      </div>
    );
  }

  if (items.length === 0) {
    return (
      <Card>
        <CardContent className="py-10 text-center">
          <p className="text-sm text-slate-400">No alerts in the priority queue.</p>
        </CardContent>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center justify-between">
          <CardTitle>AI Priority Queue</CardTitle>
          <button
            onClick={() => load(false)}
            className="p-1.5 rounded-md text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors"
            title="Refresh queue"
            aria-label="Refresh priority queue"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
      </CardHeader>

      <div className="divide-y divide-slate-100">
        {items.map((item, index) => {
          const pri = item.prioritization;
          const alertId = item.alert.id;
          const isCompleted = pri?.executionStatus === 'COMPLETED';
          const displayPriority = isCompleted ? pri?.priority : item.alert.severity;
          const reasonCodes = (pri?.reasonCodes ?? []).slice(0, 3);
          const exp = pri?.explanation ?? '';
          const { short, full, isTruncated } = truncate(exp, 120);
          const isExpanded = expanded[alertId] ?? false;
          const isReprioritizing = reprioritizing[alertId] ?? false;

          return (
            <div
              key={alertId}
              className="p-4 hover:bg-slate-50 transition-colors"
            >
              <div className="flex items-start gap-3">
                {/* rank number */}
                <span className="shrink-0 w-6 text-xs font-mono text-slate-400 pt-0.5 text-right">
                  {index + 1}.
                </span>

                <div className="flex-1 min-w-0 space-y-1.5">
                  {/* badges row */}
                  <div className="flex flex-wrap items-center gap-2">
                    <Badge variant={priorityVariant(displayPriority)}>
                      {displayPriority ?? 'UNKNOWN'}
                    </Badge>

                    {isCompleted && typeof pri?.priorityScore === 'number' && (
                      <span className="text-xs font-semibold text-slate-700 bg-slate-100 px-2 py-0.5 rounded-full">
                        Score: {pri.priorityScore}
                      </span>
                    )}

                    {isCompleted && pri?.recommendedQueue && (
                      <span className="text-xs text-blue-600 bg-blue-50 font-medium px-2 py-0.5 rounded">
                        {queueLabel(pri.recommendedQueue)}
                      </span>
                    )}
                  </div>

                  {/* title + reference */}
                  <p className="text-sm font-semibold text-slate-800 truncate">
                    {item.alert.title}
                  </p>
                  <p className="text-xs text-slate-400 font-mono">
                    Ref: {item.alert.transactionReference}
                  </p>

                  {/* explanation */}
                  {exp && (
                    <p className="text-xs text-slate-500 italic leading-relaxed">
                      {isExpanded ? full : short}
                      {isTruncated && (
                        <button
                          onClick={() => toggleExpand(alertId)}
                          className="ml-1 text-blue-500 hover:underline not-italic font-normal"
                        >
                          {isExpanded ? 'Show less' : 'Show more'}
                        </button>
                      )}
                    </p>
                  )}

                  {/* reason code chips */}
                  {reasonCodes.length > 0 && (
                    <div className="flex flex-wrap gap-1">
                      {reasonCodes.map((code, i) => (
                        <span
                          key={i}
                          className="text-xs font-mono bg-slate-100 text-slate-500 px-1.5 py-0.5 rounded"
                        >
                          {code.trim()}
                        </span>
                      ))}
                    </div>
                  )}
                </div>

                {/* re-prioritize button */}
                {showReprioritize && isCompleted && (
                  <div className="shrink-0 pt-0.5">
                    {isReprioritizing ? (
                      <div className="flex items-center gap-1 text-xs text-slate-400">
                        <Loader2 className="w-3 h-3 animate-spin" />
                        <span>Prioritizing…</span>
                      </div>
                    ) : (
                      <button
                        onClick={() => handleReprioritize(alertId)}
                        className="text-xs font-medium text-blue-600 border border-blue-200 px-2.5 py-1 rounded-md hover:bg-blue-50 transition-colors"
                      >
                        Re-prioritize
                      </button>
                    )}
                  </div>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </Card>
  );
}
