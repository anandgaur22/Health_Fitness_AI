package com.anandgaur.healthfitnessai.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * VitalAI "Health" palette — a clean, trustworthy medical/fitness look built on a single calm
 * green accent (no gradients). Solid colours only.
 */

// --- Primary health green ---
val Primary = Color(0xFF0E9E74)      // emerald — main accent
val PrimaryDeep = Color(0xFF0B7A5A)  // pressed / deep
val PrimarySoft = Color(0xFFE3F6EF)  // tinted surface / chips

// --- Secondary accents (solid) ---
val Teal = Color(0xFF0EA5A4)
val TealDeep = Color(0xFF0F766E)
val TealSoft = Color(0xFFE0F5F4)
val Sky = Color(0xFF2F80ED)
val Red = Color(0xFFEF4444)          // heart rate / danger
val Amber = Color(0xFFF59E0B)        // warning

// --- Neutrals (light surfaces) ---
val AppBackground = Color(0xFFF3F7F5)   // app canvas (subtle green-grey)
val SurfaceWhite = Color(0xFFFFFFFF)    // cards
val SurfaceMuted = Color(0xFFEDF1EF)    // subtle fills / chips
val Hairline = Color(0xFFE4EAE7)        // borders/dividers

// --- Text ---
val InkStrong = Color(0xFF0F172A)   // slate-900 headings
val InkBody = Color(0xFF334155)     // slate-700 body
val InkMuted = Color(0xFF64748B)    // slate-500 secondary
val OnAccent = Color(0xFFFFFFFF)    // text on green

// --- Semantic ---
val Success = Color(0xFF16A34A)
val SuccessSoft = Color(0xFFDCFCE7)
val WarningSoft = Color(0xFFFEF3C7)
val DangerSoft = Color(0xFFFEE2E2)

// --- Backward-compatible aliases (old orange/lime names now map to the health palette,
//     so existing screens recolour automatically without edits) ---
val Orange = Primary
val OrangeDeep = PrimaryDeep
val OrangeSoft = PrimarySoft
val Lime = Teal
val LimeDeep = TealDeep
val Coral = Red

// --- Legacy template names ---
val Purple80 = Teal
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)
val Purple40 = Primary
val PurpleGrey40 = InkMuted
val Pink40 = Red
