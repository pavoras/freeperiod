package org.freeperiod.app.ui.day

import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.freeperiod.shared.resources.*
import org.freeperiod.engine.*

internal fun flowLabel(value: FlowLevel): StringResource = when (value) {
    FlowLevel.NONE -> Res.string.entry_none
    FlowLevel.SPOTTING -> Res.string.flow_spotting
    FlowLevel.LIGHT -> Res.string.flow_light
    FlowLevel.MEDIUM -> Res.string.flow_medium
    FlowLevel.HEAVY -> Res.string.flow_heavy
}

internal fun appetiteLabel(value: Appetite): StringResource = when (value) {
    Appetite.LOW -> Res.string.appetite_low
    Appetite.NORMAL -> Res.string.appetite_normal
    Appetite.HIGH -> Res.string.appetite_high
}

internal fun libidoLabel(value: Libido): StringResource = when (value) {
    Libido.LOW -> Res.string.libido_low
    Libido.NORMAL -> Res.string.libido_normal
    Libido.HIGH -> Res.string.libido_high
}

internal fun moodLabel(value: Mood): StringResource = when (value) {
    Mood.GREAT -> Res.string.mood_great
    Mood.GOOD -> Res.string.mood_good
    Mood.OKAY -> Res.string.mood_okay
    Mood.LOW -> Res.string.mood_low
    Mood.BAD -> Res.string.mood_bad
}

internal fun moodIcon(value: Mood): DrawableResource = when (value) {
    Mood.GREAT -> Res.drawable.ic_mood_great
    Mood.GOOD -> Res.drawable.ic_mood_good
    Mood.OKAY -> Res.drawable.ic_mood_okay
    Mood.LOW -> Res.drawable.ic_mood_low
    Mood.BAD -> Res.drawable.ic_mood_bad
}

internal fun painLabel(value: Pain): StringResource = when (value) {
    Pain.NONE -> Res.string.entry_none
    Pain.MILD -> Res.string.pain_mild
    Pain.MODERATE -> Res.string.pain_moderate
    Pain.SEVERE -> Res.string.pain_severe
}

internal fun sexLabel(value: Sex): StringResource = when (value) {
    Sex.NONE -> Res.string.sex_none
    Sex.PROTECTED -> Res.string.sex_protected
    Sex.UNPROTECTED -> Res.string.sex_unprotected
}

internal fun dischargeLabel(value: Discharge): StringResource = when (value) {
    Discharge.NONE -> Res.string.discharge_none
    Discharge.STICKY -> Res.string.discharge_sticky
    Discharge.CREAMY -> Res.string.discharge_creamy
    Discharge.WATERY -> Res.string.discharge_watery
    Discharge.EGG_WHITE -> Res.string.discharge_egg_white
    Discharge.UNUSUAL -> Res.string.discharge_unusual
}

internal fun symptomLabel(value: Symptom): StringResource = when (value) {
    Symptom.CRAMPS -> Res.string.symptom_cramps
    Symptom.HEADACHE -> Res.string.symptom_headache
    Symptom.BACKACHE -> Res.string.symptom_backache
    Symptom.BLOATING -> Res.string.symptom_bloating
    Symptom.BREAST_TENDERNESS -> Res.string.symptom_breast_tenderness
    Symptom.ACNE -> Res.string.symptom_acne
    Symptom.FATIGUE -> Res.string.symptom_fatigue
    Symptom.NAUSEA -> Res.string.symptom_nausea
    Symptom.CRAVINGS -> Res.string.symptom_cravings
    Symptom.INSOMNIA -> Res.string.symptom_insomnia
    Symptom.DIGESTION -> Res.string.symptom_digestion
    Symptom.ANXIOUS -> Res.string.symptom_anxious
    Symptom.IRRITABLE -> Res.string.symptom_irritable
    Symptom.SAD -> Res.string.symptom_sad
    Symptom.ENERGETIC -> Res.string.symptom_energetic
    Symptom.HOT_FLUSHES -> Res.string.symptom_hot_flushes
    Symptom.NIGHT_SWEATS -> Res.string.symptom_night_sweats
    Symptom.BRAIN_FOG -> Res.string.symptom_brain_fog
    Symptom.JOINT_PAIN -> Res.string.symptom_joint_pain
    Symptom.VAGINAL_DRYNESS -> Res.string.symptom_vaginal_dryness
    Symptom.MOOD_SWINGS -> Res.string.symptom_mood_swings
    Symptom.HEART_RACING -> Res.string.symptom_heart_racing
    Symptom.LOW_LIBIDO -> Res.string.symptom_low_libido
}

internal fun symptomIcon(value: Symptom): DrawableResource = when (value) {
    Symptom.CRAMPS -> Res.drawable.ic_symptom_cramps
    Symptom.HEADACHE -> Res.drawable.ic_symptom_headache
    Symptom.BACKACHE -> Res.drawable.ic_symptom_backache
    Symptom.BLOATING -> Res.drawable.ic_symptom_bloating
    Symptom.BREAST_TENDERNESS -> Res.drawable.ic_symptom_breast_tenderness
    Symptom.ACNE -> Res.drawable.ic_symptom_acne
    Symptom.FATIGUE -> Res.drawable.ic_symptom_fatigue
    Symptom.NAUSEA -> Res.drawable.ic_symptom_nausea
    Symptom.CRAVINGS -> Res.drawable.ic_symptom_cravings
    Symptom.INSOMNIA -> Res.drawable.ic_symptom_insomnia
    Symptom.DIGESTION -> Res.drawable.ic_symptom_digestion
    Symptom.ANXIOUS -> Res.drawable.ic_symptom_anxious
    Symptom.IRRITABLE -> Res.drawable.ic_symptom_irritable
    Symptom.SAD -> Res.drawable.ic_symptom_sad
    Symptom.ENERGETIC -> Res.drawable.ic_symptom_energetic
    Symptom.HOT_FLUSHES -> Res.drawable.ic_symptom_hot_flushes
    Symptom.NIGHT_SWEATS -> Res.drawable.ic_symptom_night_sweats
    Symptom.BRAIN_FOG -> Res.drawable.ic_symptom_brain_fog
    Symptom.JOINT_PAIN -> Res.drawable.ic_symptom_joint_pain
    Symptom.VAGINAL_DRYNESS -> Res.drawable.ic_item_droplets
    Symptom.MOOD_SWINGS -> Res.drawable.ic_item_spiral
    Symptom.HEART_RACING -> Res.drawable.ic_item_pulse
    Symptom.LOW_LIBIDO -> Res.drawable.ic_fp_sex
}
