package com.shopbill.erp.pdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfUtil {

    fun uriFor(ctx: Context, f: File): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun share(ctx: Context, f: File, title: String, phone: String = "") {
        if (com.shopbill.erp.data.Db.get(ctx).profile().demoMode) {
            android.widget.Toast.makeText(ctx, "Demo bills cannot be shared", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uriFor(ctx, f))
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, title)
            if (phone.isNotBlank()) putExtra("jid", phone.replace(Regex("[^0-9]"), "") + "@s.whatsapp.net")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Share invoice"))
    }

    fun open(ctx: Context, f: File) {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriFor(ctx, f), "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { ctx.startActivity(i) } catch (e: Exception) { share(ctx, f, f.name) }
    }

    fun print(ctx: Context, f: File, job: String) {
        if (com.shopbill.erp.data.Db.get(ctx).profile().demoMode) {
            android.widget.Toast.makeText(ctx, "Demo bills cannot be printed", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val pm = ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val name = job.ifBlank { "Invoice" }
        pm.print(name, object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, signal: CancellationSignal?, callback: LayoutResultCallback?, extras: Bundle?) {
                if (signal?.isCanceled == true) { callback?.onLayoutCancelled(); return }
                val info = PrintDocumentInfo.Builder("$name.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN).build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(pages: Array<out PageRange>?, destination: ParcelFileDescriptor?, signal: CancellationSignal?, callback: WriteResultCallback?) {
                try {
                    FileInputStream(f).use { input ->
                        FileOutputStream(destination!!.fileDescriptor).use { out -> input.copyTo(out) }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }, null)
    }
}
