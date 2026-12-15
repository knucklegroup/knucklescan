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
package com.knucklescan.app.scan

import com.knucklescan.scanner.Quad
import com.knucklescan.scanner.norm

/**
 * Shows a live quad only once it stops jumping: a detection must stay
 * within [tolerance] (in normalized 0..1 corner movement) for
 * [requiredStable] consecutive frames, otherwise nothing is drawn.
 * Kills single-frame hallucinations on cluttered backgrounds.
 */
class QuadStabilizer(
    private val tolerance: Double = 0.035,
    private val requiredStable: Int = 3,
) {
    private var stableCount = 0
    private var lastRawQuad: Quad? = null

    @Synchronized
    fun update(rawQuad: Quad?): Quad? {
        val previousQuad = lastRawQuad
        lastRawQuad = rawQuad

        if (rawQuad == null) {
            stableCount = 0
            return null
        }
        if (previousQuad == null) {
            stableCount = 1
            return null
        }
        stableCount = if (previousQuad.maxCornerDistanceTo(rawQuad) < tolerance) {
            stableCount + 1
        } else {
            1
        }
        return if (stableCount >= requiredStable) rawQuad else null
    }

    @Synchronized
    fun reset() {
        stableCount = 0
        lastRawQuad = null
    }
}

private fun Quad.maxCornerDistanceTo(other: Quad): Double {
    return maxOf(
        norm(topLeft, other.topLeft),
        norm(topRight, other.topRight),
        norm(bottomRight, other.bottomRight),
        norm(bottomLeft, other.bottomLeft),
    )
}
