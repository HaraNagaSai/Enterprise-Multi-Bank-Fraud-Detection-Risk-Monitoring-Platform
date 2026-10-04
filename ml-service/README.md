# Fraud Detection ML Service

FastAPI inference service backed by a persisted XGBoost/scikit-learn pipeline. It returns an ML fraud probability and score; Spring Boot applies contextual rules and owns the final `APPROVE`, `REVIEW`, or `BLOCK` decision.

## Security and API

`ML_API_KEY` is mandatory and must contain at least 32 characters. Send it in `X-ML-API-Key` for `/predict`, `/logs`, `/logs/stream`, and `/model/feature-importance`. `/health` is intentionally public for orchestration probes and does not expose filesystem paths.

```powershell
.\venv\Scripts\python.exe -m pip install -r requirements.txt
$env:ML_API_KEY='replace-with-at-least-32-random-characters'
.\venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Prediction request:

```json
{
  "reference": "TXN-1001",
  "amount": 1000,
  "type": "TRANSFER",
  "oldbalanceOrg": 50000,
  "newbalanceOrig": 49000,
  "oldbalanceDest": 10000,
  "newbalanceDest": 11000
}
```

Response:

```json
{
  "fraudProbability": 0.0000867,
  "mlRiskScore": 0
}
```

## Training and validation

The trainer uses `FRAUD_DATASET_PATH` when supplied and otherwise falls back to the committed cleaned sample. It performs deterministic stratified splitting, imbalance weighting, threshold selection, and writes ROC AUC, average precision, precision, recall, F1, confusion matrix, and feature importance.

```powershell
.\venv\Scripts\python.exe training\train_model.py
$env:ML_API_KEY='test-ml-api-key-that-is-at-least-32-chars'
.\venv\Scripts\python.exe -m unittest discover -s tests -v
.\venv\Scripts\python.exe training\validate_model_behavior.py
```

The persisted model currently records ROC AUC `0.9990`, average precision `0.9918`, fraud recall `0.9817`, and fraud F1 `0.9667` on its held-out evaluation set. These results should be supplemented with temporal and institution-specific validation before a real banking rollout.
