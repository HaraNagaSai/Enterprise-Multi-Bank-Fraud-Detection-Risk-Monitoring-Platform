"""
ML service unit tests.
Run with:  pytest tests/ -v
"""
from __future__ import annotations

import pytest

from app.features import (
    clean_transactions,
    infer_type,
    normalize_type,
    prepare_feature_frame,
    request_to_model_row,
)
from app.schemas import PredictionRequest, PredictionResponse


# ── normalize_type ────────────────────────────────────────────────────────

class TestNormalizeType:
    def test_known_types_returned_as_is(self):
        assert normalize_type("PAYMENT") == "PAYMENT"
        assert normalize_type("TRANSFER") == "TRANSFER"
        assert normalize_type("CASH_OUT") == "CASH_OUT"
        assert normalize_type("CASH_IN") == "CASH_IN"
        assert normalize_type("DEBIT") == "DEBIT"

    def test_lowercase_normalized(self):
        assert normalize_type("payment") == "PAYMENT"
        assert normalize_type("transfer") == "TRANSFER"

    def test_unknown_type_returns_unknown(self):
        assert normalize_type("WIRE") == "UNKNOWN"
        assert normalize_type("GARBAGE") == "UNKNOWN"

    def test_none_returns_unknown(self):
        assert normalize_type(None) == "UNKNOWN"


# ── infer_type ────────────────────────────────────────────────────────────

class TestInferType:
    def test_explicit_type_used(self):
        assert infer_type(explicit_type="TRANSFER") == "TRANSFER"

    def test_wire_transfer_channel_maps_to_transfer(self):
        assert infer_type(channel="WIRE_TRANSFER") == "TRANSFER"

    def test_atm_channel_maps_to_cash_out(self):
        assert infer_type(channel="ATM") == "CASH_OUT"

    def test_deposit_channel_maps_to_cash_in(self):
        assert infer_type(channel="DEPOSIT") == "CASH_IN"

    def test_no_hints_defaults_to_payment(self):
        assert infer_type() == "PAYMENT"

    def test_none_channel_defaults_to_payment(self):
        assert infer_type(channel=None, merchant_category=None) == "PAYMENT"


# ── request_to_model_row ──────────────────────────────────────────────────

class TestRequestToModelRow:
    def test_basic_payload(self):
        payload = {"amount": 500.0, "type": "PAYMENT"}
        row = request_to_model_row(payload)
        assert row["amount"] == 500.0
        assert row["type"] == "PAYMENT"

    def test_balance_defaults_filled(self):
        payload = {"amount": 200.0}
        row = request_to_model_row(payload)
        assert row["oldbalanceOrg"] == 200.0
        assert row["newbalanceOrig"] == 0.0
        assert row["oldbalanceDest"] == 0.0
        assert row["newbalanceDest"] == 200.0

    def test_explicit_balances_respected(self):
        payload = {
            "amount": 100.0,
            "oldbalanceOrg": 1000.0,
            "newbalanceOrig": 900.0,
            "oldbalanceDest": 50.0,
            "newbalanceDest": 150.0,
        }
        row = request_to_model_row(payload)
        assert row["oldbalanceOrg"] == 1000.0
        assert row["newbalanceOrig"] == 900.0
        assert row["oldbalanceDest"] == 50.0
        assert row["newbalanceDest"] == 150.0

    def test_negative_balance_clamped_to_zero(self):
        payload = {"amount": 100.0, "oldbalanceOrg": -50.0}
        row = request_to_model_row(payload)
        assert row["oldbalanceOrg"] == 0.0


# ── prepare_feature_frame ─────────────────────────────────────────────────

class TestPrepareFeatureFrame:
    def test_output_has_all_feature_columns(self):
        import pandas as pd
        from app.features import FEATURE_COLUMNS

        row = request_to_model_row({"amount": 999.0, "type": "TRANSFER"})
        df = prepare_feature_frame(pd.DataFrame([row]))
        assert list(df.columns) == FEATURE_COLUMNS
        assert len(df) == 1

    def test_nan_amounts_filled_with_zero(self):
        import pandas as pd
        import numpy as np

        row = {"amount": np.nan, "type": "PAYMENT"}
        df = prepare_feature_frame(pd.DataFrame([row]))
        assert df["amount"].iloc[0] == 0.0


# ── schemas ───────────────────────────────────────────────────────────────

class TestSchemas:
    def test_prediction_request_valid(self):
        req = PredictionRequest(amount=1000.0, type="TRANSFER")
        assert req.amount == 1000.0
        assert req.type == "TRANSFER"

    def test_prediction_request_zero_amount(self):
        req = PredictionRequest(amount=0.0)
        assert req.amount == 0.0

    def test_prediction_request_negative_amount_rejected(self):
        with pytest.raises(Exception):
            PredictionRequest(amount=-100.0)

    def test_prediction_response(self):
        resp = PredictionResponse(fraudProbability=0.87, mlRiskScore=87)
        assert resp.fraudProbability == 0.87
        assert resp.mlRiskScore == 87


# ── clean_transactions ────────────────────────────────────────────────────

class TestCleanTransactions:
    def _sample_df(self, rows=10, fraud_count=2):
        import pandas as pd
        import numpy as np

        data = {
            "step": list(range(rows)),
            "type": ["PAYMENT"] * rows,
            "amount": [float(i + 1) * 100 for i in range(rows)],
            "oldbalanceOrg": [1000.0] * rows,
            "newbalanceOrig": [900.0] * rows,
            "oldbalanceDest": [0.0] * rows,
            "newbalanceDest": [100.0] * rows,
            "isFraud": [1] * fraud_count + [0] * (rows - fraud_count),
            "isFlaggedFraud": [0] * rows,
        }
        return pd.DataFrame(data)

    def test_clean_returns_expected_columns(self):
        df, report = clean_transactions(self._sample_df())
        assert "amount" in df.columns
        assert "type" in df.columns
        assert "isFraud" in df.columns

    def test_report_counts_match(self):
        df, report = clean_transactions(self._sample_df(rows=10, fraud_count=3))
        assert report["fraud_rows"] == 3
        assert report["legitimate_rows"] == 7
        assert report["clean_rows"] == 10

    def test_missing_amount_rows_dropped(self):
        import pandas as pd
        import numpy as np

        sample = self._sample_df(rows=5, fraud_count=1)
        sample.loc[0, "amount"] = np.nan
        _, report = clean_transactions(sample)
        assert report["dropped_missing_required"] >= 1

    def test_negative_amount_rows_dropped(self):
        sample = self._sample_df(rows=5, fraud_count=1)
        sample.loc[0, "amount"] = -100.0
        _, report = clean_transactions(sample)
        assert report["dropped_invalid_required"] >= 1
