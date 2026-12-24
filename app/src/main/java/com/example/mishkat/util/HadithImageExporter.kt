package com.example.mishkat.util

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.annotation.FontRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.search.ArabicNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

enum class CardTemplate(
    val title: String,
    val isDark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val textCol: Color,
    val accentCol: Color,
    val borderCol: Color,
    val matnHighlightCol: Color
) {
    CLASSIC(
        title = "عاجية",
        isDark = false,
        bgTop = Color(0xFFFAF6EE),
        bgBottom = Color(0xFFEDE4D2),
        textCol = Color(0xFF1A2622),
        accentCol = Color(0xFF8C6923),
        borderCol = Color(0xFFD0B886),
        matnHighlightCol = Color(0xFFE3ECE6)
    ),
    MODERN(
        title = "نقية",
        isDark = false,
        bgTop = Color(0xFFFFFFFF),
        bgBottom = Color(0xFFF3F6F4),
        textCol = Color(0xFF13221D),
        accentCol = Color(0xFF1D5D49),
        borderCol = Color(0xFFCFD8D3),
        matnHighlightCol = Color(0xFFE4EFEA)
    ),
    MANUSCRIPT(
        title = "مخطوطة",
        isDark = false,
        bgTop = Color(0xFFFDF9F1),
        bgBottom = Color(0xFFEEDFC3),
        textCol = Color(0xFF2B1F17),
        accentCol = Color(0xFF7D5821),
        borderCol = Color(0xFFC2A373),
        matnHighlightCol = Color(0xFFE9DEC7)
    ),
    ROYAL(
        title = "ملكية",
        isDark = true,
        bgTop = Color(0xFF134137),
        bgBottom = Color(0xFF0A241E),
        textCol = Color(0xFFFDFBF6),
        accentCol = Color(0xFFE3C47C),
        borderCol = Color(0xFF427362),
        matnHighlightCol = Color(0xFF1E5245)
    ),
    NIGHT(
        title = "ليلية",
        isDark = true,
        bgTop = Color(0xFF121C19),
        bgBottom = Color(0xFF070C0B),
        textCol = Color(0xFFF3EFE6),
        accentCol = Color(0xFFDDBB6E),
        borderCol = Color(0xFF2D433C),
        matnHighlightCol = Color(0xFF1A2E28)
    ),
    ANDALUSIAN(
        title = "أندلسية",
        isDark = true,
        bgTop = Color(0xFF172235),
        bgBottom = Color(0xFF0B121E),
        textCol = Color(0xFFF4F6FA),
        accentCol = Color(0xFFD9B76E),
        borderCol = Color(0xFF35496B),
        matnHighlightCol = Color(0xFF1E2D45)
    )
}

enum class ImageOrnamentStyle(val title: String) {
    CLASSIC("كلاسيكي"),
    GEOMETRIC("زخرفي"),
    MINIMAL("بسيط")
}

enum class ImageTextAlign(val title: String) {
    CENTER("توسيط"),
    RIGHT("محاذاة لليمين")
}

enum class ImageTextColorPreset(val title: String, val color: Color?) {
    AUTO("تلقائي", null),
    CHARCOAL("داكن", Color(0xFF161D1A)),
    SEPIA("تراثي", Color(0xFF3B2818)),
    EMERALD("زمردي", Color(0xFF0E4435)),
    WHITE("أبيض", Color(0xFFFFFFFF)),
    IVORY("عاجي", Color(0xFFF7F1E3)),
    GOLD("ذهبي", Color(0xFFE8C984))
}

data class HadithImageConfig(
    val template: CardTemplate = CardTemplate.ROYAL,
    val ornamentStyle: ImageOrnamentStyle = ImageOrnamentStyle.CLASSIC,
    val textAlign: ImageTextAlign = ImageTextAlign.CENTER,
    val textColorPreset: ImageTextColorPreset = ImageTextColorPreset.AUTO,
    val fontSizeSp: Float = 19f,
    val fontKey: String = "cairo",
    val showNarrator: Boolean = true,
    val showSource: Boolean = true,
    val showGrade: Boolean = true,
    val showIsnad: Boolean = false,
    val showTashkeel: Boolean = true
) {
    val resolvedTextColor: Color
        get() = textColorPreset.color ?: template.textCol
}

sealed class ImageSaveResult {
    data class Success(val uri: Uri, val fileName: String) : ImageSaveResult()
    data class RequiresSafSave(val fileName: String, val bitmap: Bitmap) : ImageSaveResult()
    data class Error(val message: String) : ImageSaveResult()
}

object HadithImageExporter {
    const val IMAGE_WIDTH_PX = 1080
    private const val SCALE = 3.0f // 360dp logical width at 3x crisp resolution
    const val MIN_IMAGE_HEIGHT_PX = 960
    private const val MAX_BITMAP_HEIGHT_PX = 14400

    fun buildFileName(hadith: Hadith): String {
        val col = hadith.collectionId
            ?.replace(Regex("[^A-Za-z0-9]"), "")
            ?.take(16)
            ?.ifBlank { "hadith" }
            ?: "hadith"
        val num = hadith.displayNumber
            ?.replace(Regex("[^A-Za-z0-9]"), "")
            ?.take(12)
            ?.ifBlank { "item" }
            ?: "item"
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "mishkat_${col}_${num}_$stamp.png"
    }

    private val typefaceCache = java.util.concurrent.ConcurrentHashMap<String, Typeface>()

    internal fun resolveUiFontKey(readingFontKey: String): String =
        if (readingFontKey == "almarai") "almarai" else "cairo"

    private fun isVariableFontKey(fontKey: String): Boolean =
        fontKey == "cairo" || fontKey == "naskh"

    @FontRes
    private fun fontResForKeyAndWeight(fontKey: String, weight: Int): Int = when (fontKey) {
        "almarai" -> if (weight >= 600) R.font.almarai_bold else R.font.almarai
        "amiri" -> if (weight >= 600) R.font.amiri_bold else R.font.amiri
        "naskh" -> R.font.noto_naskh_arabic
        else -> R.font.cairo
    }

    /**
     * Loads the exact Typeface matching Compose's FontFamily + FontWeight mapping synchronously
     * before any StaticLayout measurement or Canvas drawing occurs. Never falls back to Typeface.DEFAULT.
     */
    internal fun loadTypeface(context: Context, fontKey: String, weight: Int): Typeface {
        val clampedWeight = when (fontKey) {
            "almarai", "amiri" -> if (weight >= 600) 700 else 400
            else -> weight.coerceIn(400, 700)
        }
        val cacheKey = "$fontKey:$clampedWeight"
        typefaceCache[cacheKey]?.let { return it }

        val resId = fontResForKeyAndWeight(fontKey, clampedWeight)
        val appContext = context.applicationContext ?: context
        val isVar = isVariableFontKey(fontKey)

        val resolved: Typeface = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isVar) {
                val platformFont = android.graphics.fonts.Font.Builder(appContext.resources, resId)
                    .setWeight(clampedWeight)
                    .setSlant(android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT)
                    .setFontVariationSettings("'wght' $clampedWeight")
                    .build()
                val family = android.graphics.fonts.FontFamily.Builder(platformFont).build()
                Typeface.CustomFallbackBuilder(family)
                    .setStyle(
                        android.graphics.fonts.FontStyle(
                            clampedWeight,
                            android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT
                        )
                    )
                    .build()
            } else {
                val base = checkNotNull(ResourcesCompat.getFont(appContext, resId)) {
                    "Failed to load required font resource for key=$fontKey"
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && isVar) {
                    Typeface.create(base, clampedWeight, false)
                } else {
                    base
                }
            }
        } catch (_: Throwable) {
            val base = checkNotNull(ResourcesCompat.getFont(appContext, resId)) {
                "Failed to load required font resource for key=$fontKey"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && isVar) {
                Typeface.create(base, clampedWeight, false)
            } else {
                base
            }
        }

        typefaceCache.putIfAbsent(cacheKey, resolved)
        return resolved
    }

    internal data class ResolvedPaints(
        val typePaint: TextPaint,
        val isnadPaint: TextPaint,
        val matnPaint: TextPaint,
        val quotePaint: TextPaint,
        val narratorPaint: TextPaint,
        val sourcePaint: TextPaint,
        val bookPaint: TextPaint,
        val gradePaint: TextPaint,
        val brandPaint: TextPaint
    )

    private fun createHadithTextPaint(
        context: Context,
        fontKey: String,
        weight: Int,
        colorArgb: Int,
        textSizePx: Float
    ): TextPaint {
        val loadedTypeface = loadTypeface(context, fontKey, weight)
        val isVar = isVariableFontKey(fontKey)
        return TextPaint(
            Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
        ).apply {
            color = colorArgb
            textSize = textSizePx
            typeface = loadedTypeface
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isVar) {
                fontVariationSettings = "'wght' ${weight.coerceIn(400, 700)}"
            }
        }
    }

    internal fun buildPaints(
        context: Context,
        config: HadithImageConfig,
        dp: Float = SCALE
    ): ResolvedPaints {
        val template = config.template
        val textArgb = config.resolvedTextColor.toArgb()
        val accentArgb = template.accentCol.toArgb()
        val readingKey = config.fontKey
        val uiKey = resolveUiFontKey(readingKey)

        return ResolvedPaints(
            typePaint = createHadithTextPaint(context, uiKey, 700, accentArgb, 12.5f * dp),
            isnadPaint = createHadithTextPaint(
                context, readingKey, 400, textArgb.withAlpha(0.78f),
                (config.fontSizeSp - 3f).coerceAtLeast(13f) * dp
            ),
            matnPaint = createHadithTextPaint(
                context, readingKey, 500, textArgb,
                config.fontSizeSp.coerceIn(14f, 32f) * dp
            ),
            quotePaint = createHadithTextPaint(context, readingKey, 400, accentArgb.withAlpha(0.55f), 24f * dp),
            narratorPaint = createHadithTextPaint(context, readingKey, 700, accentArgb, 14f * dp),
            sourcePaint = createHadithTextPaint(context, uiKey, 400, textArgb.withAlpha(0.86f), 12.5f * dp),
            bookPaint = createHadithTextPaint(context, uiKey, 600, textArgb.withAlpha(0.70f), 11.5f * dp),
            gradePaint = createHadithTextPaint(context, uiKey, 700, accentArgb, 11.5f * dp),
            brandPaint = createHadithTextPaint(context, uiKey, 600, textArgb.withAlpha(0.54f), 11f * dp)
        )
    }

    private fun buildRtlLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment,
        lineSpacingMult: Float = 1.45f
    ): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width.coerceAtLeast(100))
            .setAlignment(alignment)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(true)
            .build()
    }

    private fun Int.withAlpha(alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun StaticLayout.drawAt(canvas: Canvas, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        draw(canvas)
        canvas.restore()
    }

    suspend fun generateBitmap(
        context: Context,
        hadith: Hadith,
        collectionName: String,
        config: HadithImageConfig
    ): Bitmap = withContext(Dispatchers.Default) {
        renderBitmapSync(context, hadith, collectionName, config)
    }

    fun renderBitmapSync(
        context: Context,
        hadith: Hadith,
        collectionName: String,
        config: HadithImageConfig
    ): Bitmap {
        val dp = SCALE
        val widthPx = IMAGE_WIDTH_PX
        val outerPad = 12f * dp
        val innerPadX = 24f * dp
        val innerPadTop = 26f * dp
        val innerPadBottom = 24f * dp
        val contentWidth = (widthPx - (outerPad + innerPadX) * 2f).toInt()

        val template = config.template
        val accentArgb = template.accentCol.toArgb()
        val borderArgb = template.borderCol.toArgb()

        val rawMatn = hadith.resolvedMatn ?: hadith.fullText
        val displayMatn = if (config.showTashkeel) rawMatn else ArabicNormalizer.stripTashkeelForDisplay(rawMatn)

        val rawIsnad = if (config.showIsnad && hadith.hasSeparateIsnadAndMatn) hadith.resolvedIsnad else null
        val displayIsnad = rawIsnad?.let {
            if (config.showTashkeel) it else ArabicNormalizer.stripTashkeelForDisplay(it)
        }?.takeIf { it.isNotBlank() }

        val textAlignment = when (config.textAlign) {
            ImageTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            ImageTextAlign.RIGHT -> Layout.Alignment.ALIGN_NORMAL
        }

        // Paints with exact FontFamily + FontWeight matching Compose card typography
        val paints = buildPaints(context, config, dp)
        val typePaint = paints.typePaint
        val isnadPaint = paints.isnadPaint
        val matnPaint = paints.matnPaint
        val quotePaint = paints.quotePaint
        val narratorPaint = paints.narratorPaint
        val sourcePaint = paints.sourcePaint
        val bookPaint = paints.bookPaint
        val gradePaint = paints.gradePaint
        val brandPaint = paints.brandPaint

        // Layouts
        val typeLayout = buildRtlLayout(
            text = hadith.hadithType.label,
            paint = typePaint,
            width = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER,
            lineSpacingMult = 1.2f
        )

        val isnadLayout = displayIsnad?.let {
            buildRtlLayout(
                text = it,
                paint = isnadPaint,
                width = contentWidth,
                alignment = textAlignment,
                lineSpacingMult = 1.45f
            )
        }

        val matnLayout = buildRtlLayout(
            text = displayMatn,
            paint = matnPaint,
            width = contentWidth,
            alignment = textAlignment,
            lineSpacingMult = 1.56f
        )

        val narratorText = if (config.showNarrator && !hadith.cleanNarrator.isNullOrBlank()) {
            "عن ${hadith.cleanNarrator}"
        } else null
        val narratorLayout = narratorText?.let {
            buildRtlLayout(
                text = it,
                paint = narratorPaint,
                width = contentWidth,
                alignment = Layout.Alignment.ALIGN_CENTER,
                lineSpacingMult = 1.25f
            )
        }

        val sourceLine = if (config.showSource) {
            buildString {
                append(collectionName)
                hadith.displayNumber?.let { append(" • حديث $it") }
            }.takeIf { it.isNotBlank() }
        } else null
        val sourceLayout = sourceLine?.let {
            buildRtlLayout(
                text = it,
                paint = sourcePaint,
                width = contentWidth,
                alignment = Layout.Alignment.ALIGN_CENTER,
                lineSpacingMult = 1.25f
            )
        }

        val bookLine = if (config.showSource) {
            hadith.bookNameAr?.takeIf { it.isNotBlank() }
        } else null
        val bookLayout = bookLine?.let {
            buildRtlLayout(
                text = it,
                paint = bookPaint,
                width = contentWidth,
                alignment = Layout.Alignment.ALIGN_CENTER,
                lineSpacingMult = 1.25f
            )
        }

        val gradeText = if (config.showGrade) hadith.cleanGrade else null
        val gradeLayout = gradeText?.let {
            val measuredW = kotlin.math.ceil(gradePaint.measureText(it) + 4f * dp).toInt().coerceAtMost(contentWidth)
            buildRtlLayout(
                text = it,
                paint = gradePaint,
                width = measuredW,
                alignment = Layout.Alignment.ALIGN_CENTER,
                lineSpacingMult = 1.15f
            )
        }

        val brandLayout = buildRtlLayout(
            text = "مِشكاة · مكتبة الحديث النبوي",
            paint = brandPaint,
            width = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER,
            lineSpacingMult = 1.15f
        )

        val showQuotes = config.ornamentStyle != ImageOrnamentStyle.MINIMAL
        val openQuoteLayout = if (showQuotes) {
            buildRtlLayout(
                text = "«",
                paint = quotePaint,
                width = contentWidth,
                alignment = when (config.textAlign) {
                    ImageTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                    ImageTextAlign.RIGHT -> Layout.Alignment.ALIGN_NORMAL
                },
                lineSpacingMult = 0.85f
            )
        } else null
        val closeQuoteLayout = if (showQuotes) {
            buildRtlLayout(
                text = "»",
                paint = quotePaint,
                width = contentWidth,
                alignment = when (config.textAlign) {
                    ImageTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                    ImageTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                },
                lineSpacingMult = 0.85f
            )
        } else null

        val topOrnamentHeight = if (config.ornamentStyle == ImageOrnamentStyle.MINIMAL) 4f * dp else 24f * dp
        val gapAfterOrnament = 8f * dp
        val gapAfterType = 16f * dp
        val gapAfterIsnad = 12f * dp
        val matnExtraBuffer = 10f * dp // protects tall stacked Arabic diacritics from clipping
        val gapBeforeBottomDivider = 16f * dp
        val gapAfterBottomDivider = 14f * dp
        val gapBeforeBrand = 16f * dp

        var innerContentHeight = 0f
        innerContentHeight += topOrnamentHeight
        innerContentHeight += gapAfterOrnament
        innerContentHeight += typeLayout.height
        innerContentHeight += gapAfterType
        if (isnadLayout != null) {
            innerContentHeight += isnadLayout.height + gapAfterIsnad
        }
        if (openQuoteLayout != null) {
            innerContentHeight += openQuoteLayout.height * 0.82f
        }
        innerContentHeight += matnLayout.height + matnExtraBuffer
        if (closeQuoteLayout != null) {
            innerContentHeight += closeQuoteLayout.height * 0.82f
        }
        innerContentHeight += gapBeforeBottomDivider
        innerContentHeight += 2f * dp // divider
        innerContentHeight += gapAfterBottomDivider
        if (narratorLayout != null) {
            innerContentHeight += narratorLayout.height + 6f * dp
        }
        if (sourceLayout != null) {
            innerContentHeight += sourceLayout.height + 4f * dp
        }
        if (bookLayout != null) {
            innerContentHeight += bookLayout.height + 6f * dp
        }
        if (gradeLayout != null) {
            innerContentHeight += 6f * dp + gradeLayout.height + 10f * dp
        }
        innerContentHeight += gapBeforeBrand
        innerContentHeight += brandLayout.height

        val naturalHeight = (outerPad * 2f + innerPadTop + innerContentHeight + innerPadBottom).toInt()
        val targetHeight = naturalHeight.coerceAtLeast(MIN_IMAGE_HEIGHT_PX)
        val bitmapScaleDown = if (targetHeight > MAX_BITMAP_HEIGHT_PX) {
            MAX_BITMAP_HEIGHT_PX.toFloat() / targetHeight.toFloat()
        } else {
            1f
        }
        val finalWidth = widthPx
        val finalHeight = if (bitmapScaleDown < 1f) MAX_BITMAP_HEIGHT_PX else targetHeight

        val bitmap = Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Full gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, finalHeight.toFloat(),
                template.bgTop.toArgb(), template.bgBottom.toArgb(),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, finalWidth.toFloat(), finalHeight.toFloat(), bgPaint)

        if (bitmapScaleDown < 1f) {
            val scaledWidth = widthPx * bitmapScaleDown
            val dx = (finalWidth - scaledWidth) / 2f
            canvas.translate(dx, 0f)
            canvas.scale(bitmapScaleDown, bitmapScaleDown)
        }

        // Subtle warm radial glow near top center for depth on decorated cards
        if (config.ornamentStyle != ImageOrnamentStyle.MINIMAL) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    widthPx / 2f,
                    outerPad + innerPadTop + 60f * dp,
                    widthPx * 0.45f,
                    accentArgb.withAlpha(if (template.isDark) 0.14f else 0.08f),
                    accentArgb.withAlpha(0f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, widthPx.toFloat(), targetHeight.toFloat(), glowPaint)
        }

        // 2. Outer frame & border
        val outerRect = RectF(outerPad, outerPad, widthPx - outerPad, targetHeight - outerPad)
        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * dp
            color = borderArgb
        }
        canvas.drawRoundRect(outerRect, 20f * dp, 20f * dp, outerBorderPaint)

        // 3. Inner hairline frame
        val innerPadInset = outerPad + 9f * dp
        val innerRect = RectF(innerPadInset, innerPadInset, widthPx - innerPadInset, targetHeight - innerPadInset)
        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (config.ornamentStyle == ImageOrnamentStyle.GEOMETRIC) 1.2f * dp else 0.85f * dp
            color = accentArgb.withAlpha(if (config.ornamentStyle == ImageOrnamentStyle.MINIMAL) 0.25f else 0.45f)
        }
        canvas.drawRoundRect(innerRect, 14f * dp, 14f * dp, innerBorderPaint)

        if (config.ornamentStyle == ImageOrnamentStyle.GEOMETRIC) {
            drawGeometricCornerOrnaments(canvas, innerRect, accentArgb, dp)
        }

        // Vertically center the measured content nicely if the minimum height is larger than naturalHeight
        val extraVerticalCentering = ((targetHeight - naturalHeight).coerceAtLeast(0)) / 2f
        val leftX = outerPad + innerPadX
        var y = outerPad + innerPadTop + extraVerticalCentering

        // 4. Top geometric ornament / minimalist line
        when (config.ornamentStyle) {
            ImageOrnamentStyle.CLASSIC -> drawClassicTopOrnament(canvas, widthPx / 2f, y + topOrnamentHeight / 2f, accentArgb, dp)
            ImageOrnamentStyle.GEOMETRIC -> drawGeometricStarOrnament(canvas, widthPx / 2f, y + topOrnamentHeight / 2f, accentArgb, dp)
            ImageOrnamentStyle.MINIMAL -> drawSimpleLine(canvas, widthPx / 2f, y + topOrnamentHeight / 2f, 52f * dp, accentArgb.withAlpha(0.55f), dp)
        }
        y += topOrnamentHeight + gapAfterOrnament

        // 5. Hadith Type Label
        typeLayout.drawAt(canvas, leftX, y)
        y += typeLayout.height + gapAfterType

        // 6. Optional Isnad
        if (isnadLayout != null) {
            isnadLayout.drawAt(canvas, leftX, y)
            y += isnadLayout.height + gapAfterIsnad
        }

        // 7. Opening quote + Full Hadith Matn + Closing quote (zero truncation)
        if (openQuoteLayout != null) {
            openQuoteLayout.drawAt(canvas, leftX, y)
            y += openQuoteLayout.height * 0.82f
        }

        matnLayout.drawAt(canvas, leftX, y)
        y += matnLayout.height + matnExtraBuffer

        if (closeQuoteLayout != null) {
            closeQuoteLayout.drawAt(canvas, leftX, y)
            y += closeQuoteLayout.height * 0.82f
        }

        // 8. Divider before metadata
        y += gapBeforeBottomDivider
        drawSimpleLine(canvas, widthPx / 2f, y, 88f * dp, accentArgb.withAlpha(0.5f), dp)
        y += 2f * dp + gapAfterBottomDivider

        // 9. Narrator, Source + Number, Book, Authentic Grade
        if (narratorLayout != null) {
            narratorLayout.drawAt(canvas, leftX, y)
            y += narratorLayout.height + 6f * dp
        }
        if (sourceLayout != null) {
            sourceLayout.drawAt(canvas, leftX, y)
            y += sourceLayout.height + 4f * dp
        }
        if (bookLayout != null) {
            bookLayout.drawAt(canvas, leftX, y)
            y += bookLayout.height + 6f * dp
        }
        if (gradeLayout != null) {
            y += 6f * dp
            val pillPadX = 14f * dp
            val pillPadY = 4f * dp
            val pillWidth = gradeLayout.width + pillPadX * 2f
            val pillHeight = gradeLayout.height + pillPadY * 2f
            val pillLeft = (widthPx - pillWidth) / 2f
            val pillRect = RectF(pillLeft, y, pillLeft + pillWidth, y + pillHeight)

            val pillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = accentArgb.withAlpha(0.14f)
            }
            val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f * dp
                color = accentArgb.withAlpha(0.45f)
            }
            canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillFill)
            canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillStroke)
            gradeLayout.drawAt(canvas, pillLeft + pillPadX, y + pillPadY)
            y += pillHeight + 4f * dp
        }

        // 10. Subtle Mishkat Brand Footer
        y += gapBeforeBrand
        brandLayout.drawAt(canvas, leftX, y)

        return bitmap
    }

    private fun drawSimpleLine(canvas: Canvas, cx: Float, cy: Float, halfWidth: Float, color: Int, dp: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.1f * dp
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - halfWidth, cy, cx + halfWidth, cy, paint)
    }

    private fun drawClassicTopOrnament(canvas: Canvas, cx: Float, cy: Float, accentArgb: Int, dp: Float) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb.withAlpha(0.65f)
            strokeWidth = 1.1f * dp
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - 52f * dp, cy, cx - 14f * dp, cy, linePaint)
        canvas.drawLine(cx + 14f * dp, cy, cx + 52f * dp, cy, linePaint)

        val r = 5.5f * dp
        val path = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentArgb
        }
        canvas.drawPath(path, fill)
    }

    private fun drawGeometricStarOrnament(canvas: Canvas, cx: Float, cy: Float, accentArgb: Int, dp: Float) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb.withAlpha(0.6f)
            strokeWidth = 1.1f * dp
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - 64f * dp, cy, cx - 18f * dp, cy, linePaint)
        canvas.drawLine(cx + 18f * dp, cy, cx + 64f * dp, cy, linePaint)

        // 8-point Rub el Hizb geometric star
        val outerR = 9f * dp
        val innerR = 5.8f * dp
        val path = Path()
        for (i in 0 until 8) {
            val a1 = Math.toRadians((i * 45.0) - 90.0)
            val a2 = Math.toRadians((i * 45.0) + 22.5 - 90.0)
            val x1 = cx + (outerR * cos(a1)).toFloat()
            val y1 = cy + (outerR * sin(a1)).toFloat()
            val x2 = cx + (innerR * cos(a2)).toFloat()
            val y2 = cy + (innerR * sin(a2)).toFloat()
            if (i == 0) path.moveTo(x1, y1) else path.lineTo(x1, y1)
            path.lineTo(x2, y2)
        }
        path.close()
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * dp
            color = accentArgb
        }
        canvas.drawPath(path, starPaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentArgb
        }
        canvas.drawCircle(cx, cy, 2.2f * dp, dotPaint)
    }

    private fun drawGeometricCornerOrnaments(canvas: Canvas, innerRect: RectF, accentArgb: Int, dp: Float) {
        val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * dp
            color = accentArgb.withAlpha(0.65f)
            strokeCap = Paint.Cap.ROUND
        }
        val arm = 18f * dp
        val inset = 8f * dp

        fun drawCorner(x: Float, y: Float, dx: Float, dy: Float) {
            canvas.drawLine(x, y, x + arm * dx, y, cornerPaint)
            canvas.drawLine(x, y, x, y + arm * dy, cornerPaint)
            val dotX = x + 5f * dp * dx
            val dotY = y + 5f * dp * dy
            val r = 2.4f * dp
            val diamond = Path().apply {
                moveTo(dotX, dotY - r)
                lineTo(dotX + r, dotY)
                lineTo(dotX, dotY + r)
                lineTo(dotX - r, dotY)
                close()
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = accentArgb.withAlpha(0.75f)
            }
            canvas.drawPath(diamond, fill)
        }

        drawCorner(innerRect.left + inset, innerRect.top + inset, 1f, 1f)
        drawCorner(innerRect.right - inset, innerRect.top + inset, -1f, 1f)
        drawCorner(innerRect.left + inset, innerRect.bottom - inset, 1f, -1f)
        drawCorner(innerRect.right - inset, innerRect.bottom - inset, -1f, -1f)
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): ImageSaveResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Mishkat")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            var insertedUri: Uri? = null
            try {
                insertedUri = resolver.insert(collection, values)
                    ?: return@withContext ImageSaveResult.Error("تعذّر إنشاء ملف الصورة في المعرض.")
                resolver.openOutputStream(insertedUri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("PNG compression failed")
                    }
                    out.flush()
                } ?: throw IllegalStateException("Could not open MediaStore stream")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, publishValues, null, null)
                ImageSaveResult.Success(insertedUri, fileName)
            } catch (e: Exception) {
                insertedUri?.let {
                    try {
                        resolver.delete(it, null, null)
                    } catch (_: Exception) {}
                }
                ImageSaveResult.Error("تعذّر حفظ الصورة في المعرض: ${e.localizedMessage ?: "خطأ غير متوقع"}")
            }
        } else {
            // Android 7-9: try MediaStore external insert first; if storage permission unavailable, hand off to zero-permission SAF
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.TITLE, fileName.removeSuffix(".png"))
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            throw IllegalStateException("PNG compression failed")
                        }
                        out.flush()
                    } ?: throw IllegalStateException("Stream null")
                    return@withContext ImageSaveResult.Success(uri, fileName)
                }
                ImageSaveResult.RequiresSafSave(fileName, bitmap)
            } catch (_: SecurityException) {
                ImageSaveResult.RequiresSafSave(fileName, bitmap)
            } catch (_: Exception) {
                ImageSaveResult.RequiresSafSave(fileName, bitmap)
            }
        }
    }

    suspend fun writeBitmapToUri(
        context: Context,
        bitmap: Bitmap,
        targetUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out: OutputStream = context.contentResolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("تعذّر فتح مسار الحفظ المحدد.")
            out.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IllegalStateException("تعذّر ضغط الصورة بصيغة PNG.")
                }
                stream.flush()
            }
        }
    }

    suspend fun exportToShareUri(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val shareDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            // Prune stale temp files older than 12 hours
            val cutoff = System.currentTimeMillis() - 12 * 60 * 60 * 1000L
            shareDir.listFiles()?.forEach { old ->
                if (old.isFile && old.lastModified() < cutoff) {
                    old.delete()
                }
            }
            val outFile = File(shareDir, fileName)
            FileOutputStream(outFile).use { fos ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                    throw IllegalStateException("تعذّر تجهيز ملف الصورة للمشاركة.")
                }
                fos.flush()
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }

    fun buildShareImageIntent(uri: Uri, captionText: String? = null): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!captionText.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, captionText)
            }
            clipData = ClipData.newRawUri("Mishkat Hadith Card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "مشاركة صورة الحديث")
    }
}
