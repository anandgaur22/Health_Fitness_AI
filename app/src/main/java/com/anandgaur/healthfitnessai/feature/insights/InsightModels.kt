package com.anandgaur.healthfitnessai.feature.insights

import com.anandgaur.healthfitnessai.data.local.entity.HealthInsight
import kotlinx.serialization.Serializable

/**
 * Wire format returned by Gemini for a single cross-domain health insight.
 */
@Serializable
data class InsightDto(
    val title: String,
    val observation: String,
    val suggestion: String,
    val priority: String, // LOW | MEDIUM | HIGH
)

/**
 * Maps a Gemini-produced [InsightDto] into the persisted [HealthInsight] entity.
 */
fun InsightDto.toEntity(generatedDate: Long): HealthInsight = HealthInsight(
    generatedDate = generatedDate,
    title = title,
    observation = observation,
    suggestion = suggestion,
    priority = priority,
)
