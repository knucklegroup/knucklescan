package com.knucklescan.app.print

import android.content.Context
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.FileOutputStream

/**
 * Prints PDF bytes through the system print dialog. Everything renders
 * on-device; the bytes only travel to the chosen printer.
 */
object DocPrinter {
    fun printPdf(context: Context, jobName: String, pdf: ByteArray) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        manager.print(jobName, PdfBytesAdapter(jobName, pdf), null)
    }

    private class PdfBytesAdapter(
        private val jobName: String,
        private val pdf: ByteArray,
    ) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: android.os.Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(jobName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback?.onLayoutFinished(info, newAttributes != oldAttributes)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?,
        ) {
            if (destination == null) {
                callback?.onWriteFailed(null)
                return
            }
            try {
                FileOutputStream(destination.fileDescriptor).use { it.write(pdf) }
                @Suppress("DEPRECATION")
                callback?.onWriteFinished(
                    if (pages == null || pages.isEmpty()) {
                        arrayOf(PageRange.ALL_PAGES)
                    } else {
                        pages
                    },
                )
            } catch (_: Exception) {
                callback?.onWriteFailed(null)
            }
        }
    }
}
