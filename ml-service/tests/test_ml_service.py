from __future__ import annotations

import math
import os
import unittest
from pathlib import Path

from pydantic import ValidationError
from fastapi import HTTPException

os.environ.setdefault("ML_API_KEY", "test-ml-api-key-that-is-at-least-32-chars")

from app.features import request_to_model_row
from app.main import ML_API_KEY, require_api_key
from app.predictor import FraudPredictor
from app.schemas import PredictionRequest


MODEL_PATH = Path(__file__).resolve().parents[1] / "app" / "model" / "fraud_model.pkl"


class FeaturePreparationTests(unittest.TestCase):
    def test_missing_balances_are_derived_consistently(self) -> None:
        row = request_to_model_row({"amount": 1_000, "type": "TRANSFER"})

        self.assertEqual(1_000, row["oldbalanceOrg"])
        self.assertEqual(0, row["newbalanceOrig"])
        self.assertEqual(0, row["oldbalanceDest"])
        self.assertEqual(1_000, row["newbalanceDest"])

    def test_non_finite_amount_is_rejected_by_api_schema(self) -> None:
        with self.assertRaises(ValidationError):
            PredictionRequest(amount=math.nan)


class ApiSecurityTests(unittest.TestCase):
    def test_internal_api_key_is_required(self) -> None:
        with self.assertRaises(HTTPException) as context:
            require_api_key("wrong-key")

        self.assertEqual(401, context.exception.status_code)
        self.assertIsNone(require_api_key(ML_API_KEY))


class PersistedModelTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.predictor = FraudPredictor(MODEL_PATH)

    def test_persisted_model_loads(self) -> None:
        self.assertTrue(self.predictor.is_loaded)

    def test_prediction_is_stable_and_bounded(self) -> None:
        payload = {
            "reference": "TEST-1",
            "amount": 1_000,
            "type": "TRANSFER",
            "oldbalanceOrg": 50_000,
            "newbalanceOrig": 49_000,
            "oldbalanceDest": 10_000,
            "newbalanceDest": 11_000,
        }

        first = self.predictor.predict(payload)
        second = self.predictor.predict(payload)

        self.assertEqual(first, second)
        self.assertGreaterEqual(first.fraudProbability, 0.0)
        self.assertLessEqual(first.fraudProbability, 1.0)
        self.assertGreaterEqual(first.mlRiskScore, 0)
        self.assertLessEqual(first.mlRiskScore, 100)


if __name__ == "__main__":
    unittest.main()
