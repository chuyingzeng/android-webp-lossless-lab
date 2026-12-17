package org.example.webplosslesslab

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val srgb = ColorSpace.get(ColorSpace.Named.SRGB)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.i(TAG, "BEGIN api=${Build.VERSION.SDK_INT} release=${Build.VERSION.RELEASE} " +
            "build=${Build.ID} abi=${Build.SUPPORTED_ABIS.first()} " +
            "scaled=false sampleSize=1 preferredConfig=ARGB_8888 preferredColorSpace=sRGB " +
            "premultiplied=false")
        val results = CASES.map { name ->
            val result = compare(name)
            Log.i(TAG, result)
            result
        }
        Log.i(TAG, "END cases=${results.size}")

        val stageTwo = runStageTwoChecks()
        val report = TextView(this).apply {
            setPadding(24, 24, 24, 24)
            text = stageTwo + "\n\nOriginal four pairs\n\n" +
                results.joinToString("\n\n") { it.replace("; ", "\n") }
        }
        setContentView(ScrollView(this).apply { addView(report) })
    }

    private fun compare(name: String): String {
        val png = decode("$name.png")
        val webp = decode("$name.webp")
        val sizeEqual = png.sameSizeAs(webp)
        val pixelsEqual = png.samePixelsAs(webp)
        return "case=$name; png=${png.description}; webp=${webp.description}; " +
            "sizeEqual=$sizeEqual; pixelsEqual=$pixelsEqual; " +
            "hasAlphaDiffers=${png.hasAlpha != webp.hasAlpha}"
    }

    private fun runStageTwoChecks(): String {
        val alphaResults = listOf("rgba_opaque.png", "rgba_opaque.webp").map { name ->
            val image = decode(name)
            val branch = if (image.hasAlpha) "ALPHA_PATH" else "OPAQUE_PATH"
            val result = "asset=$name hasAlpha=${image.hasAlpha} branch=$branch"
            Log.i(TAG, "ALPHA_BRANCH $result")
            result
        }

        val original = decode("rgb_opaque.png")
        val changed = decode("rgb_changed.webp")
        val sizeEqual = original.sameSizeAs(changed)
        val pixelsEqual = original.samePixelsAs(changed)
        val differentPixels = if (sizeEqual) {
            original.pixels.indices.count { original.pixels[it] != changed.pixels[it] }
        } else {
            null
        }
        val reason = when {
            !sizeEqual -> "SIZE_DIFFERS"
            !pixelsEqual -> "PIXELS_DIFFER"
            changed.bytes >= original.bytes -> "NO_SIZE_SAVING"
            else -> "ELIGIBLE"
        }
        val allowed = reason == "ELIGIBLE"

        Log.i(TAG, "NEGATIVE_CONTROL original=rgb_opaque.png candidate=rgb_changed.webp " +
            "originalBytes=${original.bytes} candidateBytes=${changed.bytes} " +
            "originalSize=${original.width}x${original.height} " +
            "candidateSize=${changed.width}x${changed.height} sizeEqual=$sizeEqual " +
            "pixelsEqual=$pixelsEqual differentPixels=$differentPixels " +
            "replaceAllowed=$allowed reason=$reason")

        return "Alpha-dependent branch\n" + alphaResults.joinToString("\n") +
            "\n\nPixel mismatch check\n" +
            "rgb_opaque.png / rgb_changed.webp\n" +
            "${original.bytes} B / ${changed.bytes} B, sizeEqual=$sizeEqual\n" +
            "pixelsEqual=$pixelsEqual, differentPixels=$differentPixels\n" +
            "replaceAllowed=$allowed, reason=$reason"
    }

    private fun decode(name: String): DecodedImage {
        val encoded = assets.open(name).use { it.readBytes() }
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = 1
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPreferredColorSpace = srgb
            inPremultiplied = false
        }
        val bitmap = checkNotNull(BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options)) {
            "Could not decode $name"
        }
        try {
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            return DecodedImage(
                encoded.size, width, height, pixels, bitmap.hasAlpha(), bitmap.config, bitmap.colorSpace
            )
        } finally {
            bitmap.recycle()
        }
    }

    private data class DecodedImage(
        val bytes: Int,
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        val hasAlpha: Boolean,
        val config: Bitmap.Config?,
        val colorSpace: ColorSpace?
    ) {
        fun sameSizeAs(other: DecodedImage): Boolean = width == other.width && height == other.height

        fun samePixelsAs(other: DecodedImage): Boolean = sameSizeAs(other) && pixels.contentEquals(other.pixels)

        val description: String
            get() = "${bytes}B ${width}x$height hasAlpha=$hasAlpha " +
                "config=$config colorSpace=${colorSpace?.name}"
    }

    private companion object {
        const val TAG = "WebPLosslessLab"
        val CASES = listOf("rgb_opaque", "rgba_opaque", "rgba_semitransparent", "rgba_transparent")
    }
}
