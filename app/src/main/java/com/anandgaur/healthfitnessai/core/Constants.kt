package com.anandgaur.healthfitnessai.core

/** App-wide constants shared across all four features and the insight engine. */
object Constants {
    const val DATABASE_NAME = "vitalai_encrypted.db"

    /** Data retention window (NON-NEGOTIABLE DESIGN PRINCIPLE — data minimisation). */
    const val DATA_RETENTION_DAYS = 90L

    /** Anomaly detector cannot alert until this many days of baseline are collected (#6). */
    const val BASELINE_REQUIRED_DAYS = 14
    const val PERSONAL_NORM_WINDOW_DAYS = 30
    const val ANOMALY_WINDOW_DAYS = 7
    const val ANOMALY_FEATURE_COUNT = 8

    /** Alert thresholds (severity-tiered, cautious). */
    const val ANOMALY_ALERT_MIN_SCORE = 0.6
    const val ANOMALY_HIGH_SCORE = 0.85
    const val ANOMALY_MEDIUM_SCORE = 0.70

    /** Confidence thresholds for the two-stage food pipeline. */
    const val MLKIT_CONFIDENCE_THRESHOLD = 0.75f
    const val GEMINI_TEMPERATURE = 0.1f

    /** Pose form-check thresholds (degrees). */
    const val POSE_MIN_DETECTION_CONFIDENCE = 0.5f
    const val POSE_MIN_TRACKING_CONFIDENCE = 0.5f
    const val POSE_MIN_PRESENCE_CONFIDENCE = 0.5f

    /** Standard medical disclaimer surfaced on every health-related AI output (#5). */
    const val MEDICAL_DISCLAIMER =
        "This is an AI estimate, not a medical diagnosis. For anything health-significant, " +
            "please consult a qualified healthcare professional."

    const val DIETITIAN_DISCLAIMER =
        "This is an AI estimate. For precise medical dietary tracking, consult a dietitian."

    /** WorkManager unique work names. */
    const val WORK_RETENTION = "vitalai_retention_purge"
    const val WORK_FOOD_ANALYSIS = "vitalai_food_analysis"
    const val WORK_WEEKLY_INSIGHTS = "vitalai_weekly_insights"

    /** Asset / model file names (see README for download instructions). */
    const val POSE_MODEL_ASSET = "pose_landmarker_full.task"
    const val ANOMALY_MODEL_ASSET = "health_anomaly_lstm.tflite"
}
