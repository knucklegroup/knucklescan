package com.knucklescan.app.data

import com.knucklescan.scanner.Point
import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.createQuad
import com.knucklescan.scanner.scaledTo
import kotlinx.serialization.Serializable

/** Normalized quad corners: [tlx, tly, trx, try, brx, bry, blx, bly], 0..1. Null when undetected. */
@Serializable
data class PageMeta(
    val id: Long,
    val fileName: String,
    val sourceName: String,
    val colorMode: String,
    val autoMode: String,
    val rotation: Int = 0,
    val quad: List<Double>? = null,
    val png: Boolean = false,
    val deskew: Boolean = true,
    /** Capture preset at shutter time; reprocessing honors it for aspect and tint. */
    val docType: String = "DOCUMENT",
    /** Book-spread half: 0 = left, 1 = right, null = whole page. */
    val spreadHalf: Int? = null,
)

/** Denormalized quad corners back into pixel space. */
fun Quad.denormalized(width: Int, height: Int): Quad =
    scaledTo(1.0, 1.0, width.toDouble(), height.toDouble())

/** Normalized 0..1 corner list for storage. */
fun Quad.normalized(): List<Double> = listOf(
    topLeft.x, topLeft.y, topRight.x, topRight.y,
    bottomRight.x, bottomRight.y, bottomLeft.x, bottomLeft.y,
)

/** Stored quad in 0..1 space, or null when undetected. */
fun PageMeta.toQuad(): Quad? {
    val q = quad ?: return null
    if (q.size != 8) return null
    return createQuad(
        listOf(Point(q[0], q[1]), Point(q[2], q[3]), Point(q[4], q[5]), Point(q[6], q[7])),
    )
}

@Serializable
data class DocMeta(
    val id: Long,
    val name: String,
    val uri: String,
    val pageCount: Int,
    val updatedMs: Long,
    val folderId: Long? = null,
    val favorite: Boolean = false,
    val tags: List<String> = emptyList(),
    /** OCR words joined at export time; powers full-text search. */
    val ocrText: String = "",
) {
    val isPdf: Boolean get() = name.endsWith(".pdf", ignoreCase = true)
}

@Serializable
data class FolderMeta(
    val id: Long,
    val name: String,
    val updatedMs: Long,
)
