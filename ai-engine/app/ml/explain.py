from pydantic import BaseModel, Field, FiniteFloat, model_validator
from sklearn.ensemble import RandomForestRegressor
import numpy as np


class Supervised(BaseModel):
    features: list[str] = Field(min_length=1, max_length=32)
    training: list[list[FiniteFloat]] = Field(min_length=30, max_length=1000)
    targets: list[FiniteFloat] = Field(min_length=30, max_length=1000)
    sample: list[FiniteFloat]

    @model_validator(mode="after")
    def shape(self):
        if (
            len(self.training) != len(self.targets)
            or len(set(self.features)) != len(self.features)
            or any(
                len(row) != len(self.features) for row in self.training + [self.sample]
            )
        ):
            raise ValueError("Inconsistent shape")
        return self


def explain(payload):
    import shap

    model = RandomForestRegressor(
        n_estimators=32, max_depth=6, random_state=42, n_jobs=1
    ).fit(payload.training, payload.targets)
    row = np.array([payload.sample])
    output = shap.TreeExplainer(model)(row)
    return dict(
        model="Reference RandomForestRegressor · seed 42",
        base=float(output.base_values.flatten()[0]),
        prediction=float(model.predict(row)[0]),
        contributions=dict(zip(payload.features, output.values.flatten().tolist())),
    )
