import axios from 'axios';
import type { AuthResponse } from '../types/api';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';
const DEVICE_ID_KEY = 'securebank_device_id';
let refreshPromise: Promise<AuthResponse> | null = null;

const deviceId = () => {
  const existing = localStorage.getItem(DEVICE_ID_KEY);
  if (existing) {
    return existing;
  }
  const next = crypto.randomUUID ? crypto.randomUUID() : `device-${Date.now()}-${Math.random().toString(16).slice(2)}`;
  localStorage.setItem(DEVICE_ID_KEY, next);
  return next;
};

export const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('auth_token');
    const isLoginRequest = config.url?.includes('/auth/login');
    if (token && config.headers && !isLoginRequest) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    if (config.headers) {
      config.headers['X-Device-Id'] = deviceId();
    }
    return config;
  },
  (error) => Promise.reject(error)
);

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const isAuthRequest = originalRequest?.url?.includes('/auth/login')
      || originalRequest?.url?.includes('/auth/mfa/complete')
      || originalRequest?.url?.includes('/auth/refresh');
    if (error.response?.status === 401 && originalRequest && !originalRequest._retry && !isAuthRequest) {
      const refreshToken = localStorage.getItem('refresh_token');
      if (refreshToken) {
        originalRequest._retry = true;
        try {
          if (!refreshPromise) {
            refreshPromise = axios.post(`${API_BASE_URL}/auth/refresh`, { refreshToken }, {
              headers: {
                'Content-Type': 'application/json',
                'X-Device-Id': deviceId(),
              },
            }).then((response) => response.data)
              .finally(() => {
                refreshPromise = null;
              });
          }
          const session = await refreshPromise;
          if (!session.token) {
            throw new Error('Refresh response did not include an access token');
          }
          localStorage.setItem('auth_token', session.token);
          if (session.refreshToken) {
            localStorage.setItem('refresh_token', session.refreshToken);
          }
          localStorage.setItem('auth_user', JSON.stringify(session));
          originalRequest.headers.Authorization = `Bearer ${session.token}`;
          return api(originalRequest);
        } catch {
          localStorage.removeItem('auth_token');
          localStorage.removeItem('refresh_token');
          localStorage.removeItem('auth_user');
          window.location.href = '/login';
        }
      }
    }
    if (error.response?.status === 401) {
      localStorage.removeItem('auth_token');
      localStorage.removeItem('refresh_token');
      localStorage.removeItem('auth_user');
      if (window.location.pathname !== '/login') {
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);
