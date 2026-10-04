# Fraud Monitoring Dashboard

React 19 and TypeScript dashboard for transaction monitoring, fraud investigations, alerts, analytics, customer/account administration, security incidents, and platform configuration.

Routes are lazy-loaded and protected by authentication, forced-password-change, and role guards. API calls use a shared Axios client with a single-flight refresh flow and rotated refresh-token persistence.

## Configure and run

`VITE_API_BASE_URL` defaults to `/api`, which is appropriate when a reverse proxy serves the frontend and backend on one origin.

```powershell
npm install
npm run dev
```

## Quality gates

```powershell
npm run lint
npm run build
```

The production build performs strict TypeScript checks, including unused locals and parameters.
