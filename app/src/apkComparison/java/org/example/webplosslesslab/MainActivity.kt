package org.example.webplosslesslab

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorSpace
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val gallery = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        gallery.addView(TextView(this).apply {
            text = "PNG / WebP resource gallery"
            textSize = 20f
        })

        Log.i(TAG, "BEGIN api=${Build.VERSION.SDK_INT} premultipliedRequested=true")
        val files = checkNotNull(assets.list("")).filter {
            it.endsWith(".png") || it.endsWith(".webp")
        }.sorted()
        check(files.size == 4) { "Expected four image assets, found ${files.size}" }

        for (file in files) {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
                inPremultiplied = true
            }
            val bitmap = assets.open(file).use {
                checkNotNull(BitmapFactory.decodeStream(it, null, options)) { "Could not decode $file" }
            }
            gallery.addView(TextView(this).apply {
                text = file
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(4))
            }, MATCH_PARENT, WRAP_CONTENT)
            gallery.addView(ImageView(this).apply {
                contentDescription = file
                setBackgroundColor(Color.LTGRAY)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(bitmap)
            }, dp(144), dp(108))
            Log.i(TAG, "DISPLAY asset=$file size=${bitmap.width}x${bitmap.height} " +
                "config=${bitmap.config} hasAlpha=${bitmap.hasAlpha()} " +
                "isPremultiplied=${bitmap.isPremultiplied}")
        }

        setContentView(ScrollView(this).apply { addView(gallery) })
        Log.i(TAG, "END displayed=${files.size}")
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val TAG = "WebPApkComparison"
    }
}
