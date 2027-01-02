package com.shopbill.erp

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.shopbill.erp.data.Db
import com.shopbill.erp.ui.BillingActivity
import com.shopbill.erp.ui.DayCloseActivity
import com.shopbill.erp.ui.HomeActivity
import com.shopbill.erp.ui.ItemEditActivity
import com.shopbill.erp.ui.ItemsActivity
import com.shopbill.erp.ui.AgeingActivity
import com.shopbill.erp.ui.BooksSetupActivity
import com.shopbill.erp.ui.CashBookActivity
import com.shopbill.erp.ui.DashboardActivity
import com.shopbill.erp.ui.DayBookActivity
import com.shopbill.erp.ui.ExpiryActivity
import com.shopbill.erp.ui.LabelActivity
import com.shopbill.erp.ui.LimitsActivity
import com.shopbill.erp.ui.PartySlabsActivity
import com.shopbill.erp.ui.RecipeActivity
import com.shopbill.erp.ui.RouteActivity
import com.shopbill.erp.ui.WastageActivity
import com.shopbill.erp.ui.LedgerActivity
import com.shopbill.erp.ui.ReconcileActivity
import com.shopbill.erp.ui.RepackActivity
import com.shopbill.erp.ui.SettingsActivity
import com.shopbill.erp.ui.TaxRatesActivity
import com.shopbill.erp.ui.StartActivity
import com.shopbill.erp.ui.ModulesActivity
import com.shopbill.erp.ui.ThermalLogoActivity
import com.shopbill.erp.ui.ExpressBillingActivity
import com.shopbill.erp.ui.ExpressFinishActivity
import com.shopbill.erp.ui.ReceiptPreviewActivity
import com.shopbill.erp.ui.ExpressSetupActivity
import com.shopbill.erp.ui.PrinterActivity
import com.shopbill.erp.ui.SelfCheckActivity
import com.shopbill.erp.ui.SetupActivity
import com.shopbill.erp.ui.SplashActivity
import com.shopbill.erp.ui.StylePickerActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the real screens on the build machine and writes PNGs, so every build
 * can carry screenshots without an emulator.
 *
 * The emulator route failed repeatedly and opaquely on the runner; this needs no
 * KVM, no AVD and no device. Each screen is attempted on its own, so one screen
 * that needs state we have not seeded cannot cost us the rest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w360dp-h1600dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    // P7S22: a tall page, so a screen is shown whole instead of cut at the fold
    private val width = 720
    private val height = 3200
    private val outDir = File("build/screenshots").apply { mkdirs() }
    private val rendered = StringBuilder()
    private val failed = StringBuilder()

    private fun shoot(name: String, activity: Activity) {
        try {
            val root: View = activity.window.decorView
            root.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, width, height)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            rendered.append(name).append(' ')
        } catch (e: Throwable) {
            failed.append(name).append(": ").append(e.message ?: e.toString()).append('\n')
        }
    }

    private fun launch(name: String, cls: Class<out Activity>) {
        try {
            val activity = Robolectric.buildActivity(cls).setup().get()
            idle()
            shoot(name, activity)
        } catch (e: Throwable) {
            failed.append(name).append(": launch failed: ")
                .append(e.message ?: e.toString()).append('\n')
        }
    }

    /**
     * P7S22: the splash, shown settled. Its plate starts at scale 0.2 and alpha 0 and
     * animates in, which a still frame cannot show - so the views are revealed first, the
     * way they look when the animation ends. The delayed route is not idled, so the splash
     * is still the screen being drawn.
     */
    private fun launchSplash(name: String, cls: Class<out Activity>) {
        try {
            val activity = Robolectric.buildActivity(cls).setup().get()
            reveal(activity.window.decorView)
            shoot(name, activity)
        } catch (e: Throwable) {
            failed.append(name).append(": launch failed: ")
                .append(e.message ?: e.toString()).append('\n')
        }
    }

    private fun reveal(v: View) {
        v.alpha = 1f
        v.scaleX = 1f
        v.scaleY = 1f
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) reveal(v.getChildAt(i))
    }

    private fun launchWithId(name: String, cls: Class<out Activity>, id: Long) {
        try {
            val i = android.content.Intent(ApplicationProvider.getApplicationContext<Context>(), cls)
            i.putExtra("id", id)
            val activity = Robolectric.buildActivity(cls, i).setup().get()
            idle()
            shoot(name, activity)
        } catch (e: Throwable) {
            failed.append(name).append(": launch failed: ")
                .append(e.message ?: e.toString()).append('\n')
        }
    }

    private fun idle() {
        repeat(3) { if (Looper.myLooper() == null) Looper.prepare() ; Looper.getMainLooper().let { } }
        android.os.SystemClock.sleep(50)
    }

    @Test
    fun captureScreens() {
        val ctx: Context = ApplicationProvider.getApplicationContext()

        // a fresh install: the setup wizard, before any shop exists
        launch("01-setup", SetupActivity::class.java)

        // seed a sample grocery shop, then capture the working screens
        try {
            val db = Db.get(ctx)
            db.seedDemo("grocery")
        } catch (e: Throwable) {
            failed.append("seed: ").append(e.message ?: e.toString()).append('\n')
        }

        launch("02-home", HomeActivity::class.java)
        launch("03-billing", BillingActivity::class.java)
        launch("04-items", ItemsActivity::class.java)
        launch("05-settings", SettingsActivity::class.java)

        // a food counter: proves the F2 screen, which the grocery shop above cannot show
        try {
            Db.get(ctx).seedDemo("chaat")
        } catch (e: Throwable) {
            failed.append("seed chaat: ").append(e.message ?: e.toString()).append('\n')
        }
        launch("06-billing-f2", BillingActivity::class.java)

        // the item form, where the GST slab picker lives
        launch("07-new-item", ItemEditActivity::class.java)

        launch("10-day-close", DayCloseActivity::class.java)
        launch("12-ledger", LedgerActivity::class.java)
        launch("13-day-book", DayBookActivity::class.java)
        launch("14-cash-book", CashBookActivity::class.java)
        launch("15-repack", RepackActivity::class.java)
        launch("16-books-setup", BooksSetupActivity::class.java)
        launch("17-reconcile", ReconcileActivity::class.java)
        launch("18-ageing", AgeingActivity::class.java)
        launch("19-expiry", ExpiryActivity::class.java)
        launch("20-labels", LabelActivity::class.java)
        launch("21-wastage", WastageActivity::class.java)
        launch("22-recipes", RecipeActivity::class.java)
        launch("23-party-slabs", PartySlabsActivity::class.java)
        launch("24-routes", RouteActivity::class.java)
        launch("25-dashboard", DashboardActivity::class.java)
        launch("26-limits", LimitsActivity::class.java)
        launch("27-self-check", SelfCheckActivity::class.java)
        launch("28-printer", PrinterActivity::class.java)
        launch("29-express-setup", ExpressSetupActivity::class.java)
        launch("30-express-bill", ExpressBillingActivity::class.java)
        launch("31-start", StartActivity::class.java)
        launch("32-thermal-logo", ThermalLogoActivity::class.java)
        launch("33-modules", ModulesActivity::class.java)
        launchSplash("34-splash", SplashActivity::class.java)
        launch("35-header-styles", StylePickerActivity::class.java)
        launch("36-express-printer", ExpressFinishActivity::class.java)
        launch("37-receipt-preview", ReceiptPreviewActivity::class.java)
        launch("11-tax-rates", TaxRatesActivity::class.java)

        // an existing item, which is the only way to see the packs section added in P1S11
        try {
            val firstId = Db.get(ctx).items("", 0, false, 5).firstOrNull()?.id ?: 0L
            if (firstId > 0L) launchWithId("08-item-packs", ItemEditActivity::class.java, firstId)
            else failed.append("08-item-packs: no seeded item to open\n")
        } catch (e: Throwable) {
            failed.append("08-item-packs: ").append(e.message ?: e.toString()).append('\n')
        }

        // a wholesale shop: the trade label decides the family, so setting it is enough
        try {
            val d = Db.get(ctx)
            d.saveProfile(d.profile().copy(businessType = "Wholesale / Godown"))
        } catch (e: Throwable) {
            failed.append("seed wholesale: ").append(e.message ?: e.toString()).append('\n')
        }
        launch("09-billing-f5", BillingActivity::class.java)


        File(outDir, "RENDERED.txt").writeText(
            "rendered: " + (rendered.toString().ifBlank { "(none)" }) + "\n" +
            "failed:\n" + (failed.toString().ifBlank { "  (none)" })
        )
        println("[screenshots] rendered: " + rendered)
        if (failed.isNotBlank()) println("[screenshots] failed:\n" + failed)
    }
}
