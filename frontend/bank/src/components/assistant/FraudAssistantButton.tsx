import { useRef, useState, useEffect } from 'react';
import { Bot, X } from 'lucide-react';
import { FraudAssistantPanel } from './FraudAssistantPanel';
import type { AssistantContext } from './FraudAssistantPanel';
import { authService } from '../../services/authService';
import type { EnterpriseRoleType } from '../../types/api';

interface Props {
  /** Optional context — pre-loads the panel with a transaction/alert/case. */
  context?: AssistantContext;
  /**
   * topbar  — compact icon+label button rendered inside the dashboard top navbar (default).
   * floating — fixed bottom-right pill (legacy, still usable).
   * inline   — small button that opens a panel in-place on a detail page.
   */
  variant?: 'topbar' | 'floating' | 'inline';
}

/** Roles that are allowed to use the Fraud Investigation Assistant. */
const ALLOWED_ROLES: EnterpriseRoleType[] = [
  'PLATFORM_ADMIN',
  'SUPER_ADMIN',
  'BANK_ADMIN',
  'FRAUD_ANALYST',
  'RISK_OFFICER',
  'AUDITOR',
];

function canUseAssistant(): boolean {
  const user = authService.getStoredUser();
  if (!user) return false;
  return user.roles.some((r) => ALLOWED_ROLES.includes(r));
}

export function FraudAssistantButton({ context, variant = 'topbar' }: Props) {
  const [open, setOpen] = useState(false);
  const panelRef = useRef<HTMLDivElement>(null);

  // Close panel when clicking outside (topbar variant only)
  useEffect(() => {
    if (!open || variant !== 'topbar') return;
    const handleClick = (e: MouseEvent) => {
      if (panelRef.current && !panelRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClick);
    return () => document.removeEventListener('mousedown', handleClick);
  }, [open, variant]);

  if (!canUseAssistant()) return null;

  // ── Inline variant (detail pages) ─────────────────────────────────────
  if (variant === 'inline') {
    return (
      <>
        <button
          onClick={() => setOpen((v) => !v)}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-sm font-medium bg-blue-50 text-blue-700 border border-blue-200 hover:bg-blue-100 transition-colors"
          aria-expanded={open}
          aria-label="Open Fraud Investigation Assistant"
        >
          <Bot className="w-4 h-4" />
          Ask Fraud Assistant
        </button>

        {open && (
          <div className="mt-3 rounded-xl border border-slate-200 shadow-lg overflow-hidden" style={{ height: '520px' }}>
            <FraudAssistantPanel context={context} onClose={() => setOpen(false)} />
          </div>
        )}
      </>
    );
  }

  // ── Floating variant (fixed bottom-right) ─────────────────────────────
  if (variant === 'floating') {
    return (
      <>
        <button
          onClick={() => setOpen((v) => !v)}
          className={`fixed bottom-6 right-6 z-50 flex items-center gap-2 px-4 py-3 rounded-full shadow-lg text-sm font-semibold transition-all duration-200 ${
            open ? 'bg-slate-700 text-white hover:bg-slate-800' : 'bg-blue-600 text-white hover:bg-blue-700'
          }`}
          aria-expanded={open}
          aria-label={open ? 'Close Fraud Assistant' : 'Open Fraud Assistant'}
        >
          {open ? <><X className="w-4 h-4" />Close</> : <><Bot className="w-4 h-4" />Fraud Assistant</>}
        </button>

        <div
          className={`fixed bottom-20 right-6 z-50 w-[400px] max-w-[calc(100vw-3rem)] rounded-xl border border-slate-200 shadow-2xl overflow-hidden transition-all duration-200 ${
            open ? 'opacity-100 translate-y-0 pointer-events-auto' : 'opacity-0 translate-y-4 pointer-events-none'
          }`}
          style={{ height: '560px' }}
          role="dialog"
          aria-label="Fraud Investigation Assistant"
        >
          <FraudAssistantPanel context={context} onClose={() => setOpen(false)} />
        </div>
      </>
    );
  }

  // ── Topbar variant (inside the dashboard navbar, right end) ───────────
  return (
    <div className="relative" ref={panelRef}>
      {/* Topbar button */}
      <button
        onClick={() => setOpen((v) => !v)}
        className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-sm font-medium transition-colors border ${
          open
            ? 'bg-blue-600 text-white border-blue-600 shadow-sm'
            : 'bg-white text-slate-600 border-slate-200 hover:bg-blue-50 hover:text-blue-700 hover:border-blue-200'
        }`}
        aria-expanded={open}
        aria-label={open ? 'Close Fraud Assistant' : 'Open Fraud Investigation Assistant'}
        title="Fraud Investigation Assistant"
      >
        <Bot className="w-4 h-4 shrink-0" />
        <span className="hidden sm:inline">Fraud Assistant</span>
      </button>

      {/* Drop-down panel anchored below the topbar button */}
      {open && (
        <div
          className="absolute right-0 top-full mt-2 z-50 w-[400px] max-w-[calc(100vw-2rem)] rounded-xl border border-slate-200 shadow-2xl overflow-hidden"
          style={{ height: '560px' }}
          role="dialog"
          aria-label="Fraud Investigation Assistant"
          aria-modal="false"
        >
          <FraudAssistantPanel context={context} onClose={() => setOpen(false)} />
        </div>
      )}
    </div>
  );
}
