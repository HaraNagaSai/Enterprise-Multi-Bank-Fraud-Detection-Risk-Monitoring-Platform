import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ShieldCheck, ArrowLeft, Mail, MessageSquare } from 'lucide-react';
import { Button } from '../../components/common/Button';
import { Card } from '../../components/common/Card';
import { api } from '../../services/api';

type Step = 'request' | 'reset' | 'done';
type Channel = 'EMAIL' | 'SMS';

export default function ForgotPasswordPage() {
  const navigate = useNavigate();

  const [step, setStep] = useState<Step>('request');
  const [identifier, setIdentifier] = useState('');
  const [channel, setChannel] = useState<Channel>('EMAIL');
  const [code, setCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [info, setInfo] = useState('');

  // Step 1 — request OTP
  const handleRequest = async (e: FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    try {
      await api.post('/auth/forgot-password', { identifier: identifier.trim(), channel });
      setInfo(`A reset code has been sent via ${channel === 'EMAIL' ? 'email' : 'SMS'}. Enter it below.`);
      setStep('reset');
    } catch {
      setError('Unable to process your request. Please try again.');
    } finally {
      setLoading(false);
    }
  };

  // Step 2 — verify OTP + set new password
  const handleReset = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    if (newPassword !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }
    setLoading(true);
    try {
      const res = await api.post<{ message: string }>('/auth/reset-password', {
        identifier: identifier.trim(),
        code: code.trim(),
        newPassword,
      });
      setInfo(res.data.message || 'Password reset successfully.');
      setStep('done');
    } catch (err: any) {
      const msg = err?.response?.data?.message || err?.response?.data || 'Invalid or expired code.';
      setError(typeof msg === 'string' ? msg : 'Invalid or expired code.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex items-center justify-center p-6">
      <Card className="w-full max-w-md">
        <div className="p-8 space-y-5">
          {/* Header */}
          <div className="flex items-center gap-3">
            <div className="h-11 w-11 rounded-lg bg-blue-600 text-white flex items-center justify-center shrink-0">
              <ShieldCheck className="h-6 w-6" />
            </div>
            <div>
              <h1 className="text-xl font-bold text-slate-900">Reset Password</h1>
              <p className="text-sm text-slate-500">
                {step === 'request' && 'Enter your username or email to receive a reset code.'}
                {step === 'reset' && 'Enter the code you received and choose a new password.'}
                {step === 'done' && 'Your password has been reset.'}
              </p>
            </div>
          </div>

          {info && <div className="rounded-md bg-blue-50 px-3 py-2 text-sm text-blue-700">{info}</div>}
          {error && <div className="rounded-md bg-red-50 px-3 py-2 text-sm text-red-700">{error}</div>}

          {/* Step 1 — Request OTP */}
          {step === 'request' && (
            <form onSubmit={handleRequest} className="space-y-4">
              <label className="block">
                <span className="text-sm font-medium text-slate-700">Username or email</span>
                <input
                  value={identifier}
                  onChange={(e) => setIdentifier(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100"
                  required
                  autoComplete="username"
                  placeholder="superadmin or you@example.com"
                />
              </label>

              <div>
                <span className="text-sm font-medium text-slate-700 block mb-2">Send code via</span>
                <div className="grid grid-cols-2 gap-3">
                  <button
                    type="button"
                    onClick={() => setChannel('EMAIL')}
                    className={`flex items-center justify-center gap-2 rounded-lg border px-4 py-3 text-sm font-medium transition-colors ${
                      channel === 'EMAIL'
                        ? 'border-blue-600 bg-blue-50 text-blue-700'
                        : 'border-slate-200 text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    <Mail className="w-4 h-4" />
                    Email
                  </button>
                  <button
                    type="button"
                    onClick={() => setChannel('SMS')}
                    className={`flex items-center justify-center gap-2 rounded-lg border px-4 py-3 text-sm font-medium transition-colors ${
                      channel === 'SMS'
                        ? 'border-blue-600 bg-blue-50 text-blue-700'
                        : 'border-slate-200 text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    <MessageSquare className="w-4 h-4" />
                    SMS
                  </button>
                </div>
              </div>

              <Button type="submit" className="w-full" disabled={loading}>
                {loading ? 'Sending code...' : 'Send reset code'}
              </Button>
            </form>
          )}

          {/* Step 2 — Enter OTP + new password */}
          {step === 'reset' && (
            <form onSubmit={handleReset} className="space-y-4">
              <label className="block">
                <span className="text-sm font-medium text-slate-700">6-digit reset code</span>
                <input
                  value={code}
                  onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100 tracking-widest text-center text-lg font-mono"
                  required
                  placeholder="000000"
                  maxLength={6}
                  inputMode="numeric"
                  autoComplete="one-time-code"
                />
              </label>

              <label className="block">
                <span className="text-sm font-medium text-slate-700">New password</span>
                <input
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  type="password"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100"
                  required
                  minLength={12}
                  autoComplete="new-password"
                  placeholder="Min 12 chars, upper, lower, number, symbol"
                />
              </label>

              <label className="block">
                <span className="text-sm font-medium text-slate-700">Confirm new password</span>
                <input
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  type="password"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100"
                  required
                  autoComplete="new-password"
                />
              </label>

              <p className="text-xs text-slate-500">
                Password must be at least 12 characters and include uppercase, lowercase, a number, and a special character.
              </p>

              <Button type="submit" className="w-full" disabled={loading}>
                {loading ? 'Resetting...' : 'Reset password'}
              </Button>

              <button
                type="button"
                onClick={() => { setStep('request'); setError(''); }}
                className="w-full text-sm text-slate-500 hover:text-slate-700 flex items-center justify-center gap-1"
              >
                <ArrowLeft className="w-3.5 h-3.5" /> Send a new code
              </button>
            </form>
          )}

          {/* Step 3 — Done */}
          {step === 'done' && (
            <div className="space-y-4">
              <div className="rounded-md bg-green-50 px-3 py-3 text-sm text-green-700">
                ✓ Password reset successfully. You can now sign in with your new password.
              </div>
              <Button className="w-full" onClick={() => navigate('/login')}>
                Go to Sign In
              </Button>
            </div>
          )}

          {/* Back to login link */}
          {step !== 'done' && (
            <Link
              to="/login"
              className="flex items-center justify-center gap-1 text-sm text-slate-500 hover:text-slate-700"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              Back to sign in
            </Link>
          )}
        </div>
      </Card>
    </div>
  );
}
