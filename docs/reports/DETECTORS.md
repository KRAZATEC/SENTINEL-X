# Detector comparison

The seeded experiment in ai-engine/scripts/evaluate_detectors.py uses 1,000 training examples, 500 held-out clean examples and 50 synthetic anomalies. The threshold for each detector is specific to its score distribution. The [machine-readable output](../research/detectors.json) records thresholds, scores and in-process throughput. Seed 42 fixes the sample.

| Detector | True positives | False positives | Misses | Precision | Recall | F1 | Average precision |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Isolation Forest | 49 | 25 | 1 | 66.2% | 98% | 0.790 | 0.976 |
| Local Outlier Factor | 50 | 29 | 0 | 63.3% | 100% | 0.775 | 0.980 |

Isolation Forest yielded four fewer false alarms at the cost of one missed anomaly. At these thresholds about one alert in three was false. LOF had higher average precision across thresholds. These results do not establish superiority on customer traffic. The monitoring incident decision and the per-row anomaly detector have different units of analysis.

Before using an alert to trigger operational review, evaluate chronological representative data with delayed outcomes, tune thresholds on a validation split and report false alarms per time window. Repeat with multiple seeds and examine performance by cohort. In-process rows per second excludes SDK, HTTP, database, queue and investigator latency. No end-to-end throughput claim follows from the benchmark.
