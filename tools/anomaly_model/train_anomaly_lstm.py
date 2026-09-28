#!/usr/bin/env python3
"""
Train + export the on-device health-anomaly LSTM for VitalAI (Feature 3).

The app feeds the model a 7-day window of 8 per-day health features, each expressed as a
*personal* z-score (deviation from that user's own 30-day baseline, not a population average).
The model returns 4 anomaly scores in [0, 1] — resting HR, HRV, SpO2, sleep — where higher
means "further from this person's normal".

    Input tensor : float32 [1, 7, 8]   (7-day window x 8 features)
    Output tensor: float32 [1, 4]      (resting HR, HRV, SpO2, sleep anomaly scores)

Design
------
A tiny LSTM encoder reads the week-long sequence and a sigmoid head emits the 4 scores.
Because real labelled anomalies are scarce and personal, we train on *synthetic* data whose
statistics match the z-scored feature space the app produces:

  * "Normal" weeks: z-scores drawn from N(0, ~0.7) — small day-to-day wobble around baseline.
  * "Anomalous" weeks: one or more of the 4 monitored metrics drifts to a sustained large
    |z| over the final days of the window (e.g. resting HR climbing, HRV collapsing, SpO2
    dipping, sleep debt accumulating). The target score for a metric is a smooth function of
    how far and how persistently it departed from baseline.

This yields a model that behaves sensibly on the app's real z-scored input and degrades
gracefully; you can later fine-tune / retrain on de-identified real data using the same shapes.

The 8 features (order must match AnomalyDetector.kt):
  0 resting HR z   1 HRV z   2 SpO2 z   3 sleep z
  4 avg HR z       5 steps z 6 stress z 7 day-position (0..1 within the window)

Run:
    python3 train_anomaly_lstm.py --out ../../app/src/main/assets/health_anomaly_lstm.tflite
"""
import argparse
import numpy as np

RNG = np.random.default_rng(1337)

WINDOW = 7          # days
N_FEATURES = 8      # per day
N_OUTPUTS = 4       # resting HR, HRV, SpO2, sleep

# Indices of the 4 monitored metrics within the 8-feature vector.
MONITORED = [0, 1, 2, 3]


def _score_from_z(abs_z_last3: np.ndarray) -> np.ndarray:
    """Map a metric's mean |z| over the last 3 days to a 0..1 anomaly target (logistic)."""
    # |z| ~1 -> ~0.2, |z| ~2 -> ~0.6, |z| ~3 -> ~0.9
    return 1.0 / (1.0 + np.exp(-1.6 * (abs_z_last3 - 1.6)))


def make_sample(anomalous: bool):
    """Return (x[7,8], y[4])."""
    x = RNG.normal(0.0, 0.7, size=(WINDOW, N_FEATURES)).astype(np.float32)
    # Feature 7 is a deterministic day-position ramp 0..1 (as the app supplies it).
    x[:, 7] = np.linspace(0.0, 1.0, WINDOW, dtype=np.float32)

    if anomalous:
        # Perturb a random subset of the 4 monitored metrics over the tail of the window.
        n_bad = RNG.integers(1, len(MONITORED) + 1)
        bad = RNG.choice(MONITORED, size=n_bad, replace=False)
        for m in bad:
            direction = RNG.choice([-1.0, 1.0])
            magnitude = RNG.uniform(1.5, 3.5)
            ramp_start = RNG.integers(2, 5)  # anomaly builds over recent days
            for d in range(ramp_start, WINDOW):
                frac = (d - ramp_start + 1) / (WINDOW - ramp_start)
                x[d, m] += direction * magnitude * frac

    # Targets: per monitored metric, from its mean |z| over the last 3 days.
    y = np.zeros(N_OUTPUTS, dtype=np.float32)
    for i, m in enumerate(MONITORED):
        abs_z_last3 = np.abs(x[-3:, m]).mean()
        y[i] = _score_from_z(abs_z_last3)
    return x, y


def build_dataset(n: int):
    xs, ys = [], []
    for _ in range(n):
        anomalous = RNG.random() < 0.5
        x, y = make_sample(anomalous)
        xs.append(x)
        ys.append(y)
    return np.stack(xs), np.stack(ys)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="health_anomaly_lstm.tflite")
    ap.add_argument("--epochs", type=int, default=25)
    ap.add_argument("--train", type=int, default=12000)
    ap.add_argument("--val", type=int, default=2000)
    args = ap.parse_args()

    import tensorflow as tf
    tf.random.set_seed(1337)

    x_train, y_train = build_dataset(args.train)
    x_val, y_val = build_dataset(args.val)

    # A genuine LSTM, but UNROLLED over the fixed 7-step window. Unrolling replaces the
    # dynamic while-loop / TensorList machinery (which needs Flex/SELECT_TF_OPS) with a static
    # chain of plain matmul/add/activation ops, so the model converts to pure TFLite builtins
    # and runs with the app's existing `org.tensorflow:tensorflow-lite` dependency (CPU only).
    model = tf.keras.Sequential([
        tf.keras.layers.Input(shape=(WINDOW, N_FEATURES), name="week_window"),
        tf.keras.layers.LSTM(32, unroll=True),
        tf.keras.layers.Dense(24, activation="relu"),
        tf.keras.layers.Dense(N_OUTPUTS, activation="sigmoid", name="anomaly_scores"),
    ])
    model.compile(optimizer=tf.keras.optimizers.Adam(1e-3), loss="mse", metrics=["mae"])
    model.summary()
    model.fit(
        x_train, y_train,
        validation_data=(x_val, y_val),
        epochs=args.epochs,
        batch_size=128,
        verbose=2,
    )

    # --- Convert to TFLite as a fused, BUILT-IN LSTM (no Flex / SELECT_TF_OPS). ---
    # We wrap the model in a concrete function with a fixed batch size of 1 so the converter
    # emits the native `UnidirectionalSequenceLSTM` builtin op instead of TensorList/Flex ops.
    # This keeps the model loadable by the app's plain `org.tensorflow:tensorflow-lite`
    # Interpreter (CPU only), with no extra dependency required.
    # The MLIR converter recognises a plain Keras `LSTM` and fuses it into the native
    # `UnidirectionalSequenceLSTM` builtin when only TFLITE_BUILTINS are allowed.
    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]
    tflite_model = converter.convert()

    with open(args.out, "wb") as f:
        f.write(tflite_model)
    print(f"\nWrote {args.out} ({len(tflite_model) / 1024:.1f} KiB)")

    # --- Quick self-test: a calm week should score low, a spiking week high. ---
    interp = tf.lite.Interpreter(model_content=tflite_model)
    interp.allocate_tensors()
    inp = interp.get_input_details()[0]
    out = interp.get_output_details()[0]
    print("input", inp["shape"], inp["dtype"], "| output", out["shape"], out["dtype"])

    calm, _ = make_sample(anomalous=False)
    spike = calm.copy()
    spike[3:, 0] += 3.0  # resting HR climbs hard over the last 4 days

    for name, x in [("calm", calm), ("resting-HR spike", spike)]:
        interp.set_tensor(inp["index"], x[None, ...].astype(np.float32))
        interp.invoke()
        scores = interp.get_tensor(out["index"])[0]
        print(f"{name:18s} -> restHR={scores[0]:.2f} hrv={scores[1]:.2f} "
              f"spo2={scores[2]:.2f} sleep={scores[3]:.2f}")


if __name__ == "__main__":
    main()
