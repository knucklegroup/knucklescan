package com.knucklescan.app.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.ByteArrayOutputStream

/** Password protection for exported PDFs, applied fully on-device. */
object PdfLock {
    /**
     * Encrypts [pdf] so a viewer asks for [password] on open.
     * Returns the input unchanged when the password is blank.
     */
    fun encrypt(pdf: ByteArray, password: String): ByteArray {
        if (password.isBlank()) return pdf
        PDDocument.load(pdf).use { document ->
            val policy = StandardProtectionPolicy(password, password, AccessPermission())
            policy.encryptionKeyLength = 128
            document.protect(policy)
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        }
    }
}
