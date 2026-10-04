from __future__ import annotations

from typing import Optional

from pydantic import BaseModel, ConfigDict, Field


class PredictionRequest(BaseModel):
    model_config = ConfigDict(allow_inf_nan=False, str_strip_whitespace=True)

    transactionId: Optional[int] = None
    reference: Optional[str] = Field(default=None, max_length=80)
    amount: float = Field(..., ge=0)
    type: Optional[str] = Field(default=None, max_length=40)
    oldbalanceOrg: Optional[float] = Field(default=None, ge=0)
    newbalanceOrig: Optional[float] = Field(default=None, ge=0)
    oldbalanceDest: Optional[float] = Field(default=None, ge=0)
    newbalanceDest: Optional[float] = Field(default=None, ge=0)


class PredictionResponse(BaseModel):
    fraudProbability: float
    mlRiskScore: int
