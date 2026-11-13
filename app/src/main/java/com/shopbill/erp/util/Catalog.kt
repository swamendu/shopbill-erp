package com.shopbill.erp.util

data class UnitDef(val code: String, val label: String, val decimal: Boolean)

object Catalog {

    val UNITS = listOf(
        UnitDef("pcs", "pcs", false),
        UnitDef("kg", "kg", true),
        UnitDef("g", "g", true),
        UnitDef("litre", "litre", true),
        UnitDef("ml", "ml", true),
        UnitDef("mtr", "mtr", true),
        UnitDef("sqft", "sqft", true),
        UnitDef("box", "box", false),
        UnitDef("dozen", "dozen", true),
        UnitDef("packet", "packet", false),
        UnitDef("bag", "bag", false),
        UnitDef("bundle", "bundle", false),
        UnitDef("plate", "plate", false),
        UnitDef("cup", "cup", false),
        UnitDef("strip", "strip", false),
        UnitDef("bottle", "bottle", false),
        UnitDef("service", "service", false)
    )

    fun label(code: String): String = UNITS.firstOrNull { it.code == code }?.label ?: code

    fun decimal(code: String): Boolean = UNITS.firstOrNull { it.code == code }?.decimal ?: false

    val TAX_RATES = listOf(0.0, 5.0, 12.0, 18.0, 28.0)

    data class Preset(val name: String, val units: List<String>, val categories: List<String>, val serial: Boolean)

    val PRESETS = listOf(
        Preset("Mobile & Electronics", listOf("pcs"), listOf("Mobiles", "Accessories", "Spares", "Service"), true),
        Preset("Grocery / Kirana", listOf("pcs", "kg", "g", "litre", "ml", "packet", "dozen", "bag"),
            listOf("Staples", "Oil & Ghee", "Dairy", "Snacks", "Beverages", "Household"), false),
        Preset("Vegetable & Fruits", listOf("kg", "g", "dozen", "pcs", "bundle"),
            listOf("Vegetables", "Fruits", "Leafy", "Exotic"), false),
        Preset("Chaat / Food Counter", listOf("plate", "cup", "pcs", "service"),
            listOf("Chaat", "Snacks", "Beverages", "Sweets"), false),
        Preset("Hardware", listOf("pcs", "kg", "mtr", "sqft", "box", "bundle", "bag"),
            listOf("Tools", "Fittings", "Paints", "Electrical", "Plumbing"), false),
        Preset("Pharmacy", listOf("strip", "bottle", "pcs", "box"),
            listOf("Tablets", "Syrups", "Ointments", "Surgical"), false),
        Preset("Apparel", listOf("pcs", "dozen", "bundle"),
            listOf("Men", "Women", "Kids", "Accessories"), false),
        Preset("General / Variety", listOf("pcs", "kg", "litre", "packet", "box", "dozen"),
            listOf("General", "Fancy", "Stationery", "Gifts"), false)
    )
}
