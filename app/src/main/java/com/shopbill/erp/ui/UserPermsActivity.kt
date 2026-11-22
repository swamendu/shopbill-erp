package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.CheckBox
import android.widget.LinearLayout
import com.shopbill.erp.util.Perms

/** What this person may do — ticked by the owner, not assumed from a job title. */
class UserPermsActivity : BaseActivity() {

    private var userId = 0L
    private var role = "CASHIER"
    private var brand = ""
    private val ticks = LinkedHashMap<String, CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getLongExtra("id", 0L)
        val u = db.users().firstOrNull { it.id == userId }
        if (u == null) { Ui.toast(this, "That person no longer exists"); finish(); return }
        role = u.role
        brand = u.brand
        val chosen = Perms.parse(u.perms).ifEmpty { Perms.preset(u.role) }

        screen(u.name.ifBlank { "Permissions" }, back = true, footer = { bar ->
            val save = Ui.btn(this, "Save what they can do", true)
            save.setOnClickListener { saveAll() }
            bar.addView(save)
        }) { root ->
            val head = Ui.card(this)
            head.addView(Ui.tv(this, u.name, 15f, Ui.INK, true))
            head.addView(Ui.tv(this, roleLabel(u.role), 12f, Ui.MUTED))
            root.addView(head)
            root.addView(Ui.gap(this, 10f))

            root.addView(Ui.tv(this, "Brand", 14f, Ui.INK, true))
            root.addView(Ui.tv(this, "One brand only. Leave as All brands for a manager or a shop with no brands.", 11f, Ui.MUTED))
            val brands = listOf("All brands") + db.items("", 0, false, 500).map { it.brand }.filter { it.isNotBlank() }.distinct().sorted()
            val sp = Ui.spinner(this, brands, if (brand.isBlank()) "All brands" else brand)
            sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    brand = brands[pos]
                }
                override fun onNothingSelected(a: android.widget.AdapterView<*>?) {}
            }
            root.addView(sp)
            root.addView(Ui.gap(this, 14f))

            for (g in Perms.groups()) {
                root.addView(Ui.tv(this, g, 14f, Ui.INK, true))
                for (p in Perms.ALL.filter { it.third == g }) {
                    val cb = CheckBox(this).apply {
                        text = p.second
                        isChecked = chosen.contains(p.first)

                    }
                    ticks[p.first] = cb
                    root.addView(cb)
                }
                root.addView(Ui.gap(this, 8f))
            }
        }
    }

    private fun roleLabel(r: String) = when (r) {
        "OWNER" -> "Owner"; "AREA" -> "Area manager"; "MANAGER" -> "Outlet manager"
        "DUTY" -> "Duty manager"; "STOCK" -> "Stock manager"; else -> "Sales user"
    }

    private fun saveAll() {
        val on = ticks.filter { it.value.isChecked }.keys
        val u = db.users().firstOrNull { it.id == userId } ?: return
        val newBrand = if (brand == "All brands") "" else brand
        db.saveUser(u.copy(perms = Perms.join(on), brand = newBrand))
        db.audit("Permissions changed", u.name + " -> " + on.joinToString(", "))
        Ui.toast(this, "Saved")
        finish()
    }
}
