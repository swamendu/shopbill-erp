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

    val TAX_RATES = listOf(0.0, 5.0, 12.0, 18.0, 28.0)

    data class Preset(
        val name: String,
        val units: List<String>,
        val categories: List<String>,
        val serial: Boolean = false,
        val popular: Boolean = false,
        val finance: Boolean = false,
        val kyc: Boolean = false
    )

    val PRESETS = listOf(
        Preset("Mobile & Electronics", listOf("pcs"), listOf("Mobiles", "Accessories", "Spares", "Service"),
            serial = true, popular = true, finance = true, kyc = true),
        Preset("Grocery / Kirana", listOf("pcs", "kg", "g", "litre", "ml", "packet", "dozen", "bag"),
            listOf("Staples", "Oil & Ghee", "Dairy", "Snacks", "Beverages", "Household"), popular = true),
        Preset("Vegetable & Fruits", listOf("kg", "g", "dozen", "pcs", "bundle"),
            listOf("Vegetables", "Fruits", "Leafy", "Exotic")),
        Preset("Chaat / Food Counter", listOf("plate", "cup", "pcs", "service"),
            listOf("Chaat", "Snacks", "Beverages", "Sweets"), popular = true),
        Preset("Hardware", listOf("pcs", "kg", "mtr", "sqft", "box", "bundle", "bag"),
            listOf("Tools", "Fittings", "Paints", "Electrical", "Plumbing"), popular = true),
        Preset("Pharmacy", listOf("strip", "bottle", "pcs", "box"),
            listOf("Tablets", "Syrups", "Ointments", "Surgical")),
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
        Preset("Restaurant / Dhaba", listOf("plate", "pcs", "cup", "service"),
            listOf("Starters", "Main Course", "Breads", "Rice", "Beverages", "Desserts")),
        Preset("Tea / Juice Stall", listOf("cup", "plate", "pcs"),
            listOf("Tea & Coffee", "Cold Drinks", "Snacks")),
        Preset("Electrical & Lighting", listOf("pcs", "mtr", "box", "bundle", "set"),
            listOf("Bulbs & Lights", "Diwali & Decor", "Wires", "Switches", "Fans", "Fittings")),
        Preset("Building Materials", listOf("bag", "pcs", "kg", "sqft", "quintal"),
            listOf("Cement", "Steel", "Bricks", "Sand & Stone", "Tiles", "Pipes")),
        Preset("Agri & Fertiliser", listOf("bag", "kg", "litre", "packet"),
            listOf("Seeds", "Fertiliser", "Pesticide", "Tools", "Pumps")),
        Preset("Auto Spare Parts", listOf("pcs", "litre", "set", "box"),
            listOf("Engine", "Electrical", "Body Parts", "Oils & Lubricants", "Accessories")),
        Preset("Furniture", listOf("pcs", "set"),
            listOf("Home", "Office", "Beds", "Chairs", "Sofas", "Modular")),
        Preset("Jewellery", listOf("pcs", "set", "g", "pair"),
            listOf("Necklace", "Bangles", "Earrings", "Rings", "Imitation", "Silver")),
        Preset("Tailoring / Boutique", listOf("pcs", "mtr", "service", "set"),
            listOf("Stitching", "Alteration", "Fabric", "Readymade", "Accessories")),
        Preset("Service / Repair Shop", listOf("service", "pcs", "set"),
            listOf("Repair", "Spares", "Accessories", "Labour", "AMC")),
        Preset("Optical", listOf("pcs", "pair", "service"),
            listOf("Frames", "Lenses", "Sunglasses", "Solution", "Repair")),
        Preset("Sports & Fitness", listOf("pcs", "pair", "set"),
            listOf("Cricket", "Football", "Gym & Fitness", "Apparel", "Footwear")),
        Preset("Wholesale / Godown", listOf("box", "bag", "pcs", "kg", "dozen", "quintal"),
            listOf("Bulk", "Cartons", "Loose", "Returns"))
    )
}
