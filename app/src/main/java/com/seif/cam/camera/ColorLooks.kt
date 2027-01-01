package com.seif.cam.camera

import android.graphics.ColorMatrix

data class ColorLook(
    val id: String,
    val name: String,
    val shortLabel: String,
    val swatchHex: Long,
    val matrixValues: FloatArray
) {
    fun toBlendedMatrix(intensity: Float): ColorMatrix {
        val t = intensity.coerceIn(0f, 1f)
        if (id == "natural" || t <= 0.001f) {
            return ColorMatrix()
        }
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        val out = FloatArray(20)
        for (i in 0 until 20) {
            out[i] = identity[i] + (matrixValues[i] - identity[i]) * t
        }
        return ColorMatrix(out)
    }

    override fun equals(other: Any?): Boolean = other is ColorLook && id == other.id
    override fun hashCode(): Int = id.hashCode()
}

object ColorLooks {
    val all: List<ColorLook> = listOf(
        ColorLook(
            id = "natural",
            name = "Natural",
            shortLabel = "NAT",
            swatchHex = 0xFF8A9BA8,
            matrixValues = floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        ColorLook(
            id = "leica_classic",
            name = "Leica Classic",
            shortLabel = "LEI",
            swatchHex = 0xFFD93829,
            matrixValues = floatArrayOf(
                1.18f, 0.04f, -0.04f, 0f, -10f,
                0.02f, 1.08f, -0.02f, 0f, -8f,
                -0.06f, 0.02f, 1.04f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        ColorLook(
            id = "portra_400",
            name = "Portra 400",
            shortLabel = "PRT",
            swatchHex = 0xFFE6B89C,
            matrixValues = floatArrayOf(
                1.09f, 0.05f, -0.02f, 0f, 8f,
                0.02f, 1.04f, 0.01f, 0f, 6f,
                -0.04f, 0.03f, 0.93f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        ColorLook(
            id = "cinematic_to",
            name = "Cinema T&O",
            shortLabel = "CIN",
            swatchHex = 0xFF2AA198,
            matrixValues = floatArrayOf(
                1.16f, -0.04f, -0.08f, 0f, 4f,
                -0.03f, 1.04f, 0.06f, 0f, -4f,
                -0.08f, 0.14f, 1.12f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        ColorLook(
            id = "noir_bw",
            name = "Noir B&W",
            shortLabel = "B&W",
            swatchHex = 0xFFE0E0E0,
            matrixValues = floatArrayOf(
                0.38f, 0.66f, 0.14f, 0f, -26f,
                0.38f, 0.66f, 0.14f, 0f, -26f,
                0.38f, 0.66f, 0.14f, 0f, -26f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        ColorLook(
            id = "golden_hour",
            name = "Golden Hour",
            shortLabel = "GLD",
            swatchHex = 0xFFFFB347,
            matrixValues = floatArrayOf(
                1.16f, 0.06f, -0.02f, 0f, 12f,
                0.02f, 1.05f, -0.02f, 0f, 4f,
                -0.06f, -0.02f, 0.86f, 0f, -4f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        ColorLook(
            id = "vivid_pro",
            name = "Crisp Vivid",
            shortLabel = "VIV",
            swatchHex = 0xFF2EE59D,
            matrixValues = floatArrayOf(
                1.24f, -0.10f, -0.08f, 0f, -6f,
                -0.08f, 1.24f, -0.08f, 0f, -6f,
                -0.08f, -0.08f, 1.26f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        ColorLook(
            id = "matte_film",
            name = "Matte Film",
            shortLabel = "MAT",
            swatchHex = 0xFF7D8597,
            matrixValues = floatArrayOf(
                0.94f, 0.04f, 0.02f, 0f, 18f,
                0.02f, 0.96f, 0.02f, 0f, 18f,
                0.00f, 0.04f, 0.92f, 0f, 22f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    fun byId(id: String): ColorLook = all.firstOrNull { it.id == id } ?: all.first()
}
