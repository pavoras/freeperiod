package org.freeperiod.app.ui.components

import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** Stable keys for original, bundled line icons. Never persist drawable IDs; never rename or drop a key. */
object FpIcons {
    class Icon(val key: String, val drawable: DrawableResource, val label: StringResource)
    class Group(val title: StringResource, val icons: List<Icon>)

    /** The icon picker for entry items and categories, in display order. */
    val groups = listOf(
        Group(Res.string.icon_group_cycle, listOf(
            Icon("drop", Res.drawable.ic_item_drop, Res.string.icon_drop),
            Icon("droplets", Res.drawable.ic_item_droplets, Res.string.icon_droplets),
            Icon("pad", Res.drawable.ic_item_pad, Res.string.icon_pad),
            Icon("tampon", Res.drawable.ic_item_tampon, Res.string.icon_tampon),
            Icon("menstrual_cup", Res.drawable.ic_item_menstrual_cup, Res.string.icon_menstrual_cup),
            Icon("discharge", Res.drawable.ic_fp_discharge, Res.string.icon_discharge),
            Icon("cramps", Res.drawable.ic_symptom_cramps, Res.string.symptom_cramps),
            Icon("pain", Res.drawable.ic_item_pain, Res.string.icon_pain),
            Icon("backache", Res.drawable.ic_symptom_backache, Res.string.symptom_backache),
            Icon("bloating", Res.drawable.ic_symptom_bloating, Res.string.symptom_bloating),
            Icon("breast", Res.drawable.ic_symptom_breast_tenderness, Res.string.symptom_breast_tenderness),
            Icon("headache", Res.drawable.ic_symptom_headache, Res.string.symptom_headache),
            Icon("joint", Res.drawable.ic_symptom_joint_pain, Res.string.symptom_joint_pain),
            Icon("acne", Res.drawable.ic_symptom_acne, Res.string.symptom_acne),
            Icon("digestion", Res.drawable.ic_symptom_digestion, Res.string.symptom_digestion),
            Icon("nausea", Res.drawable.ic_symptom_nausea, Res.string.symptom_nausea),
            Icon("warmth", Res.drawable.ic_symptom_hot_flushes, Res.string.symptom_hot_flushes),
            Icon("night", Res.drawable.ic_symptom_night_sweats, Res.string.symptom_night_sweats))),
        Group(Res.string.icon_group_health, listOf(
            Icon("thermometer", Res.drawable.ic_item_thermometer, Res.string.icon_thermometer),
            Icon("test_strip", Res.drawable.ic_item_test_strip, Res.string.icon_test_strip),
            Icon("pill", Res.drawable.ic_item_pill, Res.string.icon_pill),
            Icon("stethoscope", Res.drawable.ic_item_stethoscope, Res.string.icon_stethoscope),
            Icon("pulse", Res.drawable.ic_item_pulse, Res.string.icon_pulse),
            Icon("scale", Res.drawable.ic_item_scale, Res.string.icon_scale),
            Icon("tooth", Res.drawable.ic_item_tooth, Res.string.icon_tooth),
            Icon("eye", Res.drawable.ic_item_eye, Res.string.icon_eye),
            Icon("hot_water_bottle", Res.drawable.ic_item_hot_water_bottle, Res.string.icon_hot_water_bottle),
            Icon("bathtub", Res.drawable.ic_item_bathtub, Res.string.icon_bathtub),
            Icon("candle", Res.drawable.ic_item_candle, Res.string.icon_candle),
            Icon("lotion", Res.drawable.ic_item_lotion, Res.string.icon_lotion))),
        Group(Res.string.icon_group_mood, listOf(
            Icon("smile", Res.drawable.ic_item_smile, Res.string.icon_smile),
            Icon("meh", Res.drawable.ic_item_meh, Res.string.icon_meh),
            Icon("calm", Res.drawable.ic_item_calm, Res.string.icon_calm),
            Icon("sad", Res.drawable.ic_symptom_sad, Res.string.symptom_sad),
            Icon("anxious", Res.drawable.ic_symptom_anxious, Res.string.symptom_anxious),
            Icon("irritable", Res.drawable.ic_symptom_irritable, Res.string.symptom_irritable),
            Icon("spiral", Res.drawable.ic_item_spiral, Res.string.icon_spiral),
            Icon("sparkles", Res.drawable.ic_item_sparkles, Res.string.icon_sparkles),
            Icon("focus", Res.drawable.ic_symptom_brain_fog, Res.string.symptom_brain_fog))),
        Group(Res.string.icon_group_sleep, listOf(
            Icon("sleep", Res.drawable.ic_symptom_insomnia, Res.string.symptom_insomnia),
            Icon("bed", Res.drawable.ic_item_bed, Res.string.icon_bed),
            Icon("nap", Res.drawable.ic_item_nap, Res.string.icon_nap),
            Icon("alarm", Res.drawable.ic_item_alarm, Res.string.icon_alarm),
            Icon("fatigue", Res.drawable.ic_symptom_fatigue, Res.string.symptom_fatigue),
            Icon("battery_full", Res.drawable.ic_item_battery_full, Res.string.icon_battery_full),
            Icon("energetic", Res.drawable.ic_symptom_energetic, Res.string.symptom_energetic))),
        Group(Res.string.icon_group_activity, listOf(
            Icon("sneaker", Res.drawable.ic_item_sneaker, Res.string.icon_sneaker),
            Icon("footprints", Res.drawable.ic_item_footprints, Res.string.icon_footprints),
            Icon("stretch", Res.drawable.ic_item_stretch, Res.string.icon_stretch),
            Icon("dumbbell", Res.drawable.ic_item_dumbbell, Res.string.icon_dumbbell),
            Icon("bike", Res.drawable.ic_item_bike, Res.string.icon_bike),
            Icon("ball", Res.drawable.ic_item_ball, Res.string.icon_ball),
            Icon("mountain", Res.drawable.ic_item_mountain, Res.string.icon_mountain),
            Icon("waves", Res.drawable.ic_item_waves, Res.string.icon_waves))),
        Group(Res.string.icon_group_food, listOf(
            Icon("glass", Res.drawable.ic_item_glass, Res.string.icon_glass),
            Icon("teacup", Res.drawable.ic_item_teacup, Res.string.icon_teacup),
            Icon("wine", Res.drawable.ic_item_wine, Res.string.icon_wine),
            Icon("apple", Res.drawable.ic_item_apple, Res.string.icon_apple),
            Icon("carrot", Res.drawable.ic_item_carrot, Res.string.icon_carrot),
            Icon("chocolate", Res.drawable.ic_item_chocolate, Res.string.icon_chocolate),
            Icon("pizza", Res.drawable.ic_item_pizza, Res.string.icon_pizza),
            Icon("cutlery", Res.drawable.ic_item_cutlery, Res.string.icon_cutlery),
            Icon("cravings", Res.drawable.ic_symptom_cravings, Res.string.symptom_cravings))),
        Group(Res.string.icon_group_people, listOf(
            Icon("sex", Res.drawable.ic_fp_sex, Res.string.icon_sex),
            Icon("person", Res.drawable.ic_item_person, Res.string.icon_person),
            Icon("people", Res.drawable.ic_item_people, Res.string.icon_people),
            Icon("chat", Res.drawable.ic_item_chat, Res.string.icon_chat),
            Icon("phone", Res.drawable.ic_item_phone, Res.string.icon_phone),
            Icon("gift", Res.drawable.ic_item_gift, Res.string.icon_gift),
            Icon("balloon", Res.drawable.ic_item_balloon, Res.string.icon_balloon),
            Icon("home", Res.drawable.ic_item_home, Res.string.icon_home))),
        Group(Res.string.icon_group_everyday, listOf(
            Icon("briefcase", Res.drawable.ic_item_briefcase, Res.string.icon_briefcase),
            Icon("book", Res.drawable.ic_item_book, Res.string.icon_book),
            Icon("laptop", Res.drawable.ic_item_laptop, Res.string.icon_laptop),
            Icon("pencil", Res.drawable.ic_item_pencil, Res.string.icon_pencil),
            Icon("clock", Res.drawable.ic_item_clock, Res.string.icon_clock),
            Icon("today", Res.drawable.ic_fp_today, Res.string.icon_today),
            Icon("note", Res.drawable.ic_fp_note, Res.string.icon_note),
            Icon("plane", Res.drawable.ic_item_plane, Res.string.icon_plane),
            Icon("car", Res.drawable.ic_item_car, Res.string.icon_car),
            Icon("bag", Res.drawable.ic_item_bag, Res.string.icon_bag),
            Icon("music", Res.drawable.ic_item_music, Res.string.icon_music),
            Icon("lightbulb", Res.drawable.ic_item_lightbulb, Res.string.icon_lightbulb))),
        Group(Res.string.icon_group_nature, listOf(
            Icon("sun", Res.drawable.ic_item_sun, Res.string.icon_sun),
            Icon("moon", Res.drawable.ic_item_moon, Res.string.icon_moon),
            Icon("cloud", Res.drawable.ic_item_cloud, Res.string.icon_cloud),
            Icon("rain", Res.drawable.ic_item_rain, Res.string.icon_rain),
            Icon("snowflake", Res.drawable.ic_item_snowflake, Res.string.icon_snowflake),
            Icon("leaf", Res.drawable.ic_item_leaf, Res.string.icon_leaf),
            Icon("flower", Res.drawable.ic_item_flower, Res.string.icon_flower),
            Icon("sprout", Res.drawable.ic_item_sprout, Res.string.icon_sprout),
            Icon("paw", Res.drawable.ic_item_paw, Res.string.icon_paw))),
        Group(Res.string.icon_group_shapes, listOf(
            Icon("tag", Res.drawable.ic_fp_tags, Res.string.icon_tag),
            Icon("circle", Res.drawable.ic_item_circle, Res.string.icon_circle),
            Icon("square", Res.drawable.ic_item_square, Res.string.icon_square),
            Icon("triangle", Res.drawable.ic_item_triangle, Res.string.icon_triangle),
            Icon("diamond", Res.drawable.ic_item_diamond, Res.string.icon_diamond),
            Icon("star", Res.drawable.ic_item_star, Res.string.icon_star),
            Icon("flag", Res.drawable.ic_item_flag, Res.string.icon_flag),
            Icon("bell", Res.drawable.ic_item_bell, Res.string.icon_bell),
            Icon("check", Res.drawable.ic_item_check, Res.string.icon_check),
            Icon("plus", Res.drawable.ic_item_plus, Res.string.icon_plus),
            Icon("bookmark", Res.drawable.ic_item_bookmark, Res.string.icon_bookmark),
            Icon("pin", Res.drawable.ic_item_pin, Res.string.icon_pin)))
    )
    val itemKeys = groups.flatMap { group -> group.icons.map { it.key } }
    val byKey: Map<String, DrawableResource> = mapOf("tags" to Res.drawable.ic_fp_tags, "history" to Res.drawable.ic_fp_history,
        "settings" to Res.drawable.ic_fp_settings) + groups.flatMap { it.icons }.associate { it.key to it.drawable }
}
