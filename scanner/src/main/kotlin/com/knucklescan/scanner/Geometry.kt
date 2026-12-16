/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * Adapted for knucklescan from FairScan (https://github.com/pynicolas/FairScan),
 * used under GPL-3.0-or-later. See THIRD_PARTY_NOTICES.md.
 */
package com.knucklescan.scanner

import kotlin.math.atan2
import kotlin.math.hypot

data class Point(val x: Double, val y: Double) {
    constructor(x: Int, y: Int) : this (x.toDouble(), y.toDouble())
}

data class Line(val from: Point, val to: Point) {
    fun norm(): Double {
        return norm(from, to)
    }
}

fun norm(p1: Point, p2: Point): Double {
    val dx = (p2.x - p1.x)
    val dy = (p2.y - p1.y)
    return hypot(dx, dy)
}

data class Quad(
    val topLeft: Point,
    val topRight: Point,
    val bottomRight: Point,
    val bottomLeft: Point
) {
    fun edges(): List<Line> {
        return listOf(
            Line(topLeft, topRight),
            Line(topRight, bottomRight),
            Line(bottomRight, bottomLeft),
            Line(bottomLeft, topLeft))
    }

    /**
     * Returns `true` when the four corners form a strictly convex polygon with
     * correct winding order (topLeft -> topRight -> bottomRight -> bottomLeft
     * clockwise in screen coordinates where y increases downward).
     *
     * The check computes the cross product at each corner of consecutive edges
     * and verifies that all four cross products are strictly positive.
     */
    fun isConvex(): Boolean {
        val pts = listOf(topLeft, topRight, bottomRight, bottomLeft)
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (cross <= 0.0) return false
        }
        return true
    }

    fun rotate90(iterations: Int, imageSize: ImageSize): Quad {
        val rotatedPoints = listOf(
            rotate90(topLeft, imageSize, iterations),
            rotate90(topRight, imageSize, iterations),
            rotate90(bottomRight, imageSize, iterations),
            rotate90(bottomLeft, imageSize, iterations)
        )
        return createQuad(rotatedPoints)
    }
    private fun rotate90(p: Point, imageSize: ImageSize, iterations: Int): Point {
        val width = imageSize.width
        val height = imageSize.height
        return when (iterations % 4) {
            1 -> Point(height - p.y, p.x)         // 90°
            2 -> Point(width - p.x, height - p.y) // 180°
            3 -> Point(p.y, width - p.x)          // 270°
            else -> p                                      // 0°
        }
    }
}

fun createQuad(vertices: List<Point>): Quad {
    require(vertices.size == 4)

    // Centroid of the points
    val cx = vertices.map { it.x }.average()
    val cy = vertices.map { it.y }.average()

    // Sort by angle from centroid (clockwise)
    val sorted = vertices.sortedWith(compareBy {
        atan2(it.y - cy, it.x - cx)
    })

    return Quad(sorted[0], sorted[1], sorted[2], sorted[3])
}

/**
 * Live-analysis quad into normalized display coordinates. The quad arrives
 * in mask space (sensor orientation); rotating it into display orientation
 * swaps the frame axes on odd quarter-turns, so normalization must divide
 * by the rotated size — otherwise the box stretches in landscape.
 * [rotationDegrees] is one of 0, 90, 180, 270.
 */
fun Quad.toDisplayNormalized(segWidth: Int, segHeight: Int, rotationDegrees: Int): Quad {
    val rotated = rotate90(rotationDegrees / 90, ImageSize(segWidth, segHeight))
    val size = if ((rotationDegrees / 90) % 2 == 1) {
        ImageSize(segHeight, segWidth)
    } else {
        ImageSize(segWidth, segHeight)
    }
    return rotated.scaledTo(size.width, size.height, 1.0, 1.0)
}

/**
 * Detection corners into canvas pixels. Fill (cover) scales the frame so it
 * covers the canvas and crops the overflow; fit scales so the whole frame
 * stays visible and letterboxes the rest. Same transform the preview
 * applies, so the box never drifts from the picture — including a sideways
 * phone inside a portrait-locked activity.
 */
fun mapQuadToCanvas(
    quad: Quad,
    frameAspect: Float?,
    canvasWidth: Double,
    canvasHeight: Double,
    fill: Boolean = true,
): List<Point> {
    val corners = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
    if (frameAspect == null) {
        return corners.map { Point(it.x * canvasWidth, it.y * canvasHeight) }
    }
    val scale = if (fill) {
        maxOf(canvasWidth / frameAspect, canvasHeight)
    } else {
        minOf(canvasWidth / frameAspect, canvasHeight)
    }
    val offsetX = (canvasWidth - frameAspect * scale) / 2.0
    val offsetY = (canvasHeight - scale) / 2.0
    return corners.map {
        Point(it.x * frameAspect * scale + offsetX, it.y * scale + offsetY)
    }
}

fun Quad.scaledTo(fromWidth: Double, fromHeight: Double, toWidth: Double, toHeight: Double): Quad {
    val scaleX = toWidth / fromWidth
    val scaleY = toHeight / fromHeight
    return Quad(
        topLeft = topLeft.scaled(scaleX, scaleY),
        topRight = topRight.scaled(scaleX, scaleY),
        bottomRight = bottomRight.scaled(scaleX, scaleY),
        bottomLeft = bottomLeft.scaled(scaleX, scaleY)
    )
}

fun Quad.scaledTo(fromWidth: Int, fromHeight: Int, toWidth: Int, toHeight: Int): Quad {
    return scaledTo(
        fromWidth.toDouble(),
        fromHeight.toDouble(),
        toWidth.toDouble(),
        toHeight.toDouble())
}

fun Point.scaled(scaleX: Double, scaleY: Double): Point {
    return Point((x * scaleX), (y * scaleY))
}

data class ImageSize(val width: Double, val height: Double) {
    constructor(width: Int, height: Int) : this (width.toDouble(), height.toDouble())
}
