import { useState, type FormEvent } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import { ShieldCheck } from 'lucide-react';
import { Button } from '../../components/common/Button';
import { Card } from '../../components/common/Card';
import { authService } from '../../services/authService';

const DEV_USERNAME = import.meta.env.DEV ? 'superadmin' : '';

type RedirectLocation = {
  pathname?: string;
  search?: string;
  hash?: string;
};

type LoginLocationState = {
  from?: RedirectLocation;
  reason?: string;
};

const redirectTarget = (from?: RedirectLocation) => {
  const pathname = from?.pathname || '/dashboard';
  return `${pathname}${from?.search || ''}${from?.hash || ''}`;
};

export default function Login() {
  const [username, setUsername] = useState(DEV_USERNAME);
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const location = useLocation();
  const locationState = location.state as LoginLocationState | null;
  const from = redirectTarget(locationState?.from);
  const notice = locationState?.reason === 'session-timeout' ? 'Your session timed out. Sign in again to continue.' : '';

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setLoading(true);
    setError('');
    try {
      const nextUsername = username.trim();
      const response = await authService.login({
        username: nextUsername,
        password,
      });
      if (response.mfaRequired) {
        if (!response.mfaChallengeToken) {
          setError('The server did not issue an MFA challenge. Try signing in again.');
          return;
        }
        navigate('/login/mfa', {
          state: {
            username: nextUsername,
            challengeToken: response.mfaChallengeToken,
            from,
          },
        });
        return;
      }
      navigate(response.mustChangePassword ? '/dashboard/settings?forcePasswordChange=true' : from, { replace: true });
    } catch {
      setError('Login failed. Check your username, password, and backend server.');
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
              <ShieldCheck className="h-6 w-6" />
            </div>
            <div>
              <h1 className="text-xl font-bold text-slate-900">SecureBank Login</h1>
              <p className="text-sm text-slate-500">Connected to Spring Boot API</p>
            </div>
          </div>

          {notice && !error && <div className="rounded-md bg-amber-50 px-3 py-2 text-sm text-amber-700">{notice}</div>}
          {error && <div className="rounded-md bg-red-50 px-3 py-2 text-sm text-red-700">{error}</div>}

          <label className="block">
            <span className="text-sm font-medium text-slate-700">Username or email</span>
            <input
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100"
              required
              autoComplete="username"
              placeholder="Enter your username or email"
            />
          </label>

          <label className="block">
            <span className="text-sm font-medium text-slate-700">Password</span>
            <input
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              type="password"
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-100"
              required
              autoComplete="current-password"
            />
          </label>

          <div className="flex justify-end -mt-1">
            <Link to="/forgot-password" className="text-sm text-blue-600 hover:text-blue-700">
              Forgot password?
            </Link>
          </div>

          <Button type="submit" className="w-full" disabled={loading}>
            {loading ? 'Signing in...' : 'Sign in'}
          </Button>

          <p className="text-sm text-slate-500 text-center">
            Use the temporary credentials issued by your platform or bank administrator.
          </p>
        </form>
      </Card>
    </div>
  );
}
