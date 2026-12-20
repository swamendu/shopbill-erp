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
        UnitDef("service", "service", false),
        UnitDef("set", "set", false),
        UnitDef("pair", "pair", false),
        UnitDef("quintal", "quintal", true)
    )

    fun label(code: String): String = UNITS.firstOrNull { it.code == code }?.label ?: code

    fun decimal(code: String): Boolean = UNITS.firstOrNull { it.code == code }?.decimal ?: false

    /**
     * The slabs a new item may be given, as they stand after the 56th GST Council
     * rationalisation (Notifications 09/2025 and 10/2025-CT(Rate), in force from
     * 22 September 2025): nil, 5, 18 and 40 percent, with 3 percent for gold,
     * silver and jewellery. The 12 and 28 percent slabs no longer apply to
     * ordinary goods, so they are no longer offered.
     *
     * An item already stored on a retired slab keeps that slab: the picker adds
     * the item's own rate back to the list rather than silently rounding it to
     * zero. Dated, per-HSN rates come with the tax table in a later stage.
     */
    val TAX_RATES = listOf(0.0, 3.0, 5.0, 18.0, 40.0)

    data class Preset(
        val name: String,
        val units: List<String>,
        val categories: List<String>,
        val serial: Boolean = false,
        val popular: Boolean = false,
        val finance: Boolean = false,
        val kyc: Boolean = false
    )

    val PRESETS = listOf(Preset("Grocery / Kirana", listOf("pcs", "kg", "g", "litre", "ml", "packet", "dozen", "bag"),
            listOf("Staples", "Oil & Ghee", "Dairy", "Snacks", "Beverages", "Household"), popular = true),
        Preset("Vegetable & Fruits", listOf("kg", "g", "dozen", "pcs", "bundle"),
            listOf("Vegetables", "Fruits", "Leafy", "Exotic")),
        Preset("Chaat / Food Counter", listOf("plate", "cup", "pcs", "service"),
            listOf("Chaat", "Snacks", "Beverages", "Sweets"), popular = true),
        Preset("Apparel", listOf("pcs", "dozen", "bundle"),
            listOf("Men", "Women", "Kids", "Accessories"), popular = true),
        Preset("General / Variety", listOf("pcs", "kg", "litre", "packet", "box", "dozen"),
            listOf("General", "Fancy", "Stationery", "Gifts")),
        Preset("Gift & Fancy Shop", listOf("pcs", "dozen", "packet", "box", "set"),
            listOf("Toys", "Bags & Wallets", "Belts & Caps", "Lights & Decor", "Gift Items", "Party Supplies"),
            popular = true),
        Preset("Stationery & Books", listOf("pcs", "dozen", "packet", "box"),
            listOf("Pens & Pencils", "Notebooks", "School Bags", "Art & Craft", "Office", "Books")),
        Preset("Footwear", listOf("pair", "pcs", "box", "dozen"),
            listOf("Men", "Women", "Kids", "Sports", "Slippers", "Socks")),
        Preset("Cosmetics & Beauty", listOf("pcs", "packet", "box", "ml"),
            listOf("Makeup", "Skincare", "Hair", "Fragrance", "Accessories")),
        Preset("Bakery & Sweets", listOf("pcs", "kg", "g", "box", "plate"),
            listOf("Cakes", "Pastries", "Bread", "Sweets", "Namkeen")),
        Preset("Tea / Juice Stall", listOf("cup", "plate", "pcs"),
            listOf("Tea & Coffee", "Cold Drinks", "Snacks")),
        Preset("Wholesale / Godown", listOf("box", "bag", "pcs", "kg", "dozen", "quintal"),
            listOf("Bulk", "Cartons", "Loose", "Returns")),
        Preset("Distribution", listOf("box", "bag", "pcs", "kg", "dozen", "quintal"),
            listOf("FMCG", "Beverages", "Snacks", "Personal Care", "Bulk"), popular = true)
    )
}
