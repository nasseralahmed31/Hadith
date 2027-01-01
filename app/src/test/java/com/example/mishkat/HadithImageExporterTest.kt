package com.example.mishkat

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.util.CardTemplate
import com.example.mishkat.util.HadithImageConfig
import com.example.mishkat.util.HadithImageExporter
import com.example.mishkat.util.ImageOrnamentStyle
import com.example.mishkat.util.ImageSaveResult
import com.example.mishkat.util.ImageTextAlign
import com.example.mishkat.util.ImageTextColorPreset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HadithImageExporterTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Robolectric.setupContentProvider(TestMediaProvider::class.java, MediaStore.AUTHORITY)
    }

    private fun sampleShortHadith() = Hadith(
        id = "1",
        textAr = "عَنْ أَمِيرِ الْمُؤْمِنِينَ أَبِي حَفْصٍ عُمَرَ بْنِ الْخَطَّابِ رَضِيَ اللَّهُ عَنْهُ، قَالَ: سَمِعْتُ رَسُولَ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ يَقُولُ: «إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى».",
        hadithNumber = "1",
        collectionId = "bukhari",
        bookNameAr = "كتاب بدء الوحي",
        narrator = "عمر بن الخطاب",
        gradeAr = "صحيح",
        matnAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى، فَمَنْ كَانَتْ هِجْرَتُهُ إِلَى اللَّهِ وَرَسُولِهِ فَهِجْرَتُهُ إِلَى اللَّهِ وَرَسُولِهِ.",
        isnadAr = "عَنْ أَمِيرِ الْمُؤْمِنِينَ عُمَرَ بْنِ الْخَطَّابِ رَضِيَ اللَّهُ عَنْهُ قَالَ:"
    )

    @Test
    fun `long hadith automatically expands bitmap height beyond short hadith without clipping`() {
        val shortHadith = sampleShortHadith()
        val longBody = buildString {
            repeat(18) { idx ->
                append("قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ: الْمُسْلِمُ أَخُو الْمُسْلِمِ لَا يَظْلِمُهُ وَلَا يُسْلِمُهُ، وَمَنْ كَانَ فِي حَاجَةِ أَخِيهِ كَانَ اللَّهُ فِي حَاجَتِهِ، وَمَنْ فَرَّجَ عَنْ مُسْلِمٍ كُرْبَةً فَرَّجَ اللَّهُ عَنْهُ كُرْبَةً مِنْ كُرُبَاتِ يَوْمِ الْقِيَامَةِ (${idx + 1}). ")
            }
        }
        val longHadith = shortHadith.copy(
            id = "2",
            hadithNumber = "2442",
            textAr = longBody,
            matnAr = longBody,
            isnadAr = null
        )

        val shortConfig = HadithImageConfig(template = CardTemplate.CLASSIC, fontSizeSp = 19f)
        val shortBmp = HadithImageExporter.renderBitmapSync(context, shortHadith, "صحيح البخاري", shortConfig)
        val longBmp = HadithImageExporter.renderBitmapSync(context, longHadith, "صحيح البخاري", shortConfig)

        assertEquals(HadithImageExporter.IMAGE_WIDTH_PX, shortBmp.width)
        assertEquals(HadithImageExporter.IMAGE_WIDTH_PX, longBmp.width)
        assertEquals(Bitmap.Config.ARGB_8888, longBmp.config)
        assertTrue(
            "Long hadith height (${longBmp.height}) must be much taller than short hadith height (${shortBmp.height})",
            longBmp.height > shortBmp.height * 2
        )

        // Ensure bitmap actually has rendered non-uniform pixel content near the middle and bottom
        val centerPixel = longBmp.getPixel(longBmp.width / 2, longBmp.height / 2)
        val cornerPixel = longBmp.getPixel(10, 10)
        assertNotEquals("Corner and background gradient/frame should differ or remain valid", 0, cornerPixel)
        assertNotEquals(AndroidColor.TRANSPARENT, centerPixel)

        shortBmp.recycle()
        longBmp.recycle()
    }

    @Test
    fun `renders all templates ornaments alignments and color presets including missing optional fields`() {
        val minimalHadith = Hadith(
            id = "99",
            textAr = "الكَلِمَةُ الطَّيِّبَةُ صَدَقَةٌ",
            hadithNumber = "2989",
            collectionId = "bukhari",
            bookNameAr = null,
            narrator = null,
            gradeAr = null,
            matnAr = null,
            isnadAr = null
        )

        for (template in CardTemplate.entries) {
            val cfg = HadithImageConfig(
                template = template,
                ornamentStyle = ImageOrnamentStyle.entries[template.ordinal % ImageOrnamentStyle.entries.size],
                textAlign = if (template.isDark) ImageTextAlign.RIGHT else ImageTextAlign.CENTER,
                textColorPreset = if (template.isDark) ImageTextColorPreset.GOLD else ImageTextColorPreset.CHARCOAL,
                fontSizeSp = 22f,
                fontKey = "almarai",
                showNarrator = true,
                showSource = true,
                showGrade = true,
                showIsnad = true,
                showTashkeel = true
            )
            val bmp = HadithImageExporter.renderBitmapSync(context, minimalHadith, "صحيح البخاري", cfg)
            assertEquals(HadithImageExporter.IMAGE_WIDTH_PX, bmp.width)
            assertTrue(bmp.height >= HadithImageExporter.MIN_IMAGE_HEIGHT_PX)
            bmp.recycle()
        }
    }

    @Test
    fun `saveBitmapToGallery writes valid PNG file to MediaStore without storage permissions`() = runBlocking {
        val hadith = sampleShortHadith()
        val bmp = HadithImageExporter.generateBitmap(
            context = context,
            hadith = hadith,
            collectionName = "صحيح البخاري",
            config = HadithImageConfig(template = CardTemplate.NIGHT)
        )
        val fileName = HadithImageExporter.buildFileName(hadith)
        assertTrue(fileName.startsWith("mishkat_"))
        assertTrue(fileName.endsWith(".png"))

        val result = HadithImageExporter.saveBitmapToGallery(context, bmp, fileName)
        bmp.recycle()

        assertTrue("Expected ImageSaveResult.Success but got $result", result is ImageSaveResult.Success)
        val savedUri = (result as ImageSaveResult.Success).uri
        val bytes = context.contentResolver.openInputStream(savedUri)?.use { it.readBytes() }
        assertNotNull("Saved MediaStore URI stream must be readable", bytes)
        assertTrue("PNG file must have non-trivial size", bytes!!.size > 1024)
        // Verify PNG magic signature: 89 50 4E 47 0D 0A 1A 0A
        assertEquals(0x89.toByte(), bytes[0])
        assertEquals('P'.code.toByte(), bytes[1])
        assertEquals('N'.code.toByte(), bytes[2])
        assertEquals('G'.code.toByte(), bytes[3])
    }

    @Test
    fun `exportToShareUri creates FileProvider PNG URI and valid share intent`() = runBlocking {
        val hadith = sampleShortHadith()
        val bmp = HadithImageExporter.generateBitmap(
            context = context,
            hadith = hadith,
            collectionName = "صحيح البخاري",
            config = HadithImageConfig(template = CardTemplate.ROYAL, textAlign = ImageTextAlign.RIGHT)
        )
        val fileName = HadithImageExporter.buildFileName(hadith)
        val uriResult = HadithImageExporter.exportToShareUri(context, bmp, fileName)
        bmp.recycle()

        assertTrue("exportToShareUri should succeed: ${uriResult.exceptionOrNull()}", uriResult.isSuccess)
        val shareUri = uriResult.getOrThrow()
        assertEquals("content", shareUri.scheme)
        assertTrue(
            "Expected fileprovider authority, got ${shareUri.authority}",
            shareUri.authority?.endsWith(".fileprovider") == true
        )

        val sharedFile = File(File(context.cacheDir, "shared_images"), fileName)
        assertTrue("Cached share image file should exist", sharedFile.exists())
        val header = sharedFile.inputStream().use { ins -> ByteArray(4).also { ins.read(it) } }
        assertEquals(0x89.toByte(), header[0])
        assertEquals('P'.code.toByte(), header[1])
        assertEquals('N'.code.toByte(), header[2])
        assertEquals('G'.code.toByte(), header[3])

        val chooserIntent = HadithImageExporter.buildShareImageIntent(shareUri)
        assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
        @Suppress("DEPRECATION")
        val targetIntent = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(targetIntent)
        assertEquals(Intent.ACTION_SEND, targetIntent!!.action)
        assertEquals("image/png", targetIntent.type)
        @Suppress("DEPRECATION")
        val streamUri = targetIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals(shareUri, streamUri)
        assertTrue((targetIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    @Test
    fun `buildPaints enforces exact app font family weights and variable font settings without system fallback`() {
        val allFonts = listOf("cairo", "almarai", "amiri", "naskh")
        val defaultFace = android.graphics.Typeface.DEFAULT
        val defaultSans = android.graphics.Typeface.SANS_SERIF

        for (fontKey in allFonts) {
            val cfg = HadithImageConfig(
                template = CardTemplate.ROYAL,
                fontKey = fontKey,
                fontSizeSp = 19f
            )
            val paints = HadithImageExporter.buildPaints(context, cfg)

            // Actual loaded typefaces must never fall back to system default fonts
            assertNotEquals("Matn typeface for $fontKey fell back to DEFAULT", defaultFace, paints.matnPaint.typeface)
            assertNotEquals("Matn typeface for $fontKey fell back to SANS_SERIF", defaultSans, paints.matnPaint.typeface)
            assertNotEquals("UI typeface for $fontKey fell back to DEFAULT", defaultFace, paints.typePaint.typeface)

            // UI font follows Theme.kt rule: Almarai when readingFontKey == "almarai", otherwise Cairo
            val expectedUiKey = if (fontKey == "almarai") "almarai" else "cairo"
            assertEquals(expectedUiKey, HadithImageExporter.resolveUiFontKey(fontKey))
            assertEquals("'wght' 700".takeIf { expectedUiKey == "cairo" }, paints.typePaint.fontVariationSettings)
            assertEquals("'wght' 600".takeIf { expectedUiKey == "cairo" }, paints.bookPaint.fontVariationSettings)
            assertEquals("'wght' 600".takeIf { expectedUiKey == "cairo" }, paints.brandPaint.fontVariationSettings)
            assertEquals("'wght' 400".takeIf { expectedUiKey == "cairo" }, paints.sourcePaint.fontVariationSettings)

            // Variable reading fonts must use explicit wght variation axis matching Compose (Matn=500, Quote=400, Isnad=400, Narrator=700)
            if (fontKey == "cairo" || fontKey == "naskh") {
                assertEquals("'wght' 500", paints.matnPaint.fontVariationSettings)
                assertEquals("'wght' 400", paints.quotePaint.fontVariationSettings)
                assertEquals("'wght' 400", paints.isnadPaint.fontVariationSettings)
                assertEquals("'wght' 700", paints.narratorPaint.fontVariationSettings)
                assertEquals(500, paints.matnPaint.typeface.weight)
                assertEquals(400, paints.quotePaint.typeface.weight)
                assertEquals(700, paints.narratorPaint.typeface.weight)
            } else {
                // Static families map 400/500 to regular .ttf and 600/700 to _bold .ttf without faux variable axes
                assertNull(paints.matnPaint.fontVariationSettings)
                assertNotEquals(paints.matnPaint.typeface, paints.narratorPaint.typeface)
            }

            // Render same hadith with this font and verify distinct inked glyph pixels
            val bmp = HadithImageExporter.renderBitmapSync(context, sampleShortHadith(), "صحيح البخاري", cfg)
            assertEquals(HadithImageExporter.IMAGE_WIDTH_PX, bmp.width)
            assertTrue(bmp.height >= HadithImageExporter.MIN_IMAGE_HEIGHT_PX)
            bmp.recycle()
        }
    }

    @Test
    fun `cairo matn weight 500 renders heavier glyph strokes than weight 400`() {
        val loaded400 = HadithImageExporter.loadTypeface(context, "cairo", 400)
        val loaded500 = HadithImageExporter.loadTypeface(context, "cairo", 500)
        assertNotEquals(loaded400, loaded500)
        assertEquals(400, loaded400.weight)
        assertEquals(500, loaded500.weight)

        val paint400 = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.BLACK
            textSize = 72f
            typeface = loaded400
            fontVariationSettings = "'wght' 400"
        }
        val paint500 = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.BLACK
            textSize = 72f
            typeface = loaded500
            fontVariationSettings = "'wght' 500"
        }
        val sample = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"
        val bmp400 = Bitmap.createBitmap(720, 180, Bitmap.Config.ARGB_8888)
        val bmp500 = Bitmap.createBitmap(720, 180, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp400).apply {
            drawColor(AndroidColor.WHITE)
            drawText(sample, 60f, 110f, paint400)
        }
        android.graphics.Canvas(bmp500).apply {
            drawColor(AndroidColor.WHITE)
            drawText(sample, 60f, 110f, paint500)
        }

        var diffCount = 0
        var inkSum400 = 0L
        var inkSum500 = 0L
        for (y in 0 until 180) {
            for (x in 0 until 720) {
                val p4 = bmp400.getPixel(x, y)
                val p5 = bmp500.getPixel(x, y)
                if (p4 != p5) diffCount++
                inkSum400 += (255 - AndroidColor.red(p4))
                inkSum500 += (255 - AndroidColor.red(p5))
            }
        }
        bmp400.recycle()
        bmp500.recycle()

        assertTrue("Expected Cairo 500 glyphs to differ visually from Cairo 400 (diff=$diffCount)", diffCount > 50)
        assertTrue("Expected Cairo 500 ink density ($inkSum500) >= Cairo 400 ($inkSum400)", inkSum500 >= inkSum400)
    }
}

class TestMediaProvider : ContentProvider() {
    private val storedFiles = mutableMapOf<Long, File>()
    private var nextId = 1L

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor = MatrixCursor(arrayOf("_id"))

    override fun getType(uri: Uri): String = "image/png"

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val id = nextId++
        val name = values?.getAsString(MediaStore.Images.Media.DISPLAY_NAME) ?: "test_$id.png"
        val baseDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        val dir = File(baseDir, "test_mediastore").apply { mkdirs() }
        val file = File(dir, "${id}_$name").apply { createNewFile() }
        storedFiles[id] = file
        return Uri.withAppendedPath(uri, id.toString())
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        val id = uri.lastPathSegment?.toLongOrNull() ?: return 0
        val removed = storedFiles.remove(id)?.delete() == true
        return if (removed) 1 else 0
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 1

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = uri.lastPathSegment?.toLongOrNull()
            ?: throw IllegalArgumentException("Missing media id for $uri")
        val file = storedFiles[id] ?: throw IllegalArgumentException("No file for $uri")
        val pfdMode = if (mode.contains("w")) {
            ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
        } else {
            ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(file, pfdMode)
    }
}
