import { useState, type FormEvent } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { KeyRound } from 'lucide-react';
import { Button } from '../../components/common/Button';
import { Card } from '../../components/common/Card';
import { authService } from '../../services/authService';

type MfaLocationState = {
  username?: string;
  challengeToken?: string;
  from?: string;
};

export default function MfaChallenge() {
  const [mfaCode, setMfaCode] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const location = useLocation();
  const locationState = location.state as MfaLocationState | null;

  if (!locationState?.username || !locationState?.challengeToken) {
    return <Navigate to="/login" replace />;
  }

  const username = locationState.username;
  const challengeToken = locationState.challengeToken;
  const from = locationState.from || '/dashboard';

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setLoading(true);
    setError('');
    try {
      const response = await authService.completeMfa({
        challengeToken,
        code: mfaCode.trim(),
      });
      if (response.mfaRequired) {
        setError('Enter the 6-digit code from your authenticator app.');
        return;
      }
      navigate(response.mustChangePassword ? '/dashboard/settings?forcePasswordChange=true' : from, { replace: true });
    } catch {
      setError('Invalid MFA code. Check your authenticator app and try again.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex items-center justify-center p-6">
      <Card className="w-full max-w-md">
        <form onSubmit={handleSubmit} className="p-8 space-y-5">
          <div className="flex items-center gap-3">
            <div className="h-11 w-11 rounded-lg bg-blue-600 text-white flex items-center justify-center">
              <KeyRound className="h-6 w-6" />
            </div>
            <div>
              <h1 className="text-xl font-bold text-slate-900">MFA Verification</h1>
              <p className="text-sm text-slate-500">{username}</p>
            </div>
          </div>

          {error && <div className="rounded-md bg-red-50 px-3 py-2 text-sm text-red-700">{error}</div>}

          <label className="block">
            <span className="text-sm font-medium text-slate-700">Authenticator code</span>
            <input
              value={mfaCode}
              onChange={(event) => setMfaCode(event.target.value.replace(/\D/g, '').slice(0, 6))}
              inputMode="numeric"
              pattern="\d{6}"
              autoComplete="one-time-code"
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100"
              autoFocus
              required
            />
          </label>

          <Button type="submit" className="w-full" disabled={loading || mfaCode.length !== 6}>
            {loading ? 'Verifying...' : 'Verify code'}
          </Button>

          <Button type="button" variant="ghost" className="w-full" onClick={() => navigate('/login', { replace: true })}>
            Use a different account
          </Button>
        </form>
      </Card>
    </div>
  );
}
