package com.esom.styler.ai

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import com.esom.styler.data.BodyProfile
import com.esom.styler.data.ClosetItem
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The free option: everything runs on the phone with Google ML Kit (bundled models, no key, no internet)
 * plus a rule-based stylist. Less clever than Claude/Gemini, but costs nothing and keeps photos offline.
 */
class OnDeviceStylist : Stylist {

    // ---------------------------------------------------------------- closet scan

    override suspend fun scanCloset(photo: Bitmap): List<ScannedItem> = withContext(Dispatchers.Default) {
        val detector = ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build(),
        )
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.45f).build())
        try {
            val objects = detector.process(InputImage.fromBitmap(photo, 0)).await()
            val imgArea = photo.width.toFloat() * photo.height
            val boxes = objects.map { clamp(it.boundingBox, photo) }
                .filter { it.width() * it.height() > imgArea * 0.03f }
                .sortedByDescending { it.width() * it.height() }
            val kept = mutableListOf<Rect>()
            for (b in boxes) if (kept.none { iou(it, b) > 0.5f }) kept += b

            val regions: List<Rect?> = if (kept.size <= 1) listOf(null) else kept.take(12)
            regions.map { rect ->
                val crop = rect?.let { Bitmap.createBitmap(photo, it.left, it.top, it.width(), it.height()) } ?: photo
                val labels = labeler.process(InputImage.fromBitmap(crop, 0)).await()
                describe(crop, labels, rect?.let { normalized(it, photo) })
            }
        } finally {
            detector.close()
            labeler.close()
        }
    }

    private fun describe(crop: Bitmap, labels: List<ImageLabel>, box: List<Int>?): ScannedItem {
        val names = labels.sortedByDescending { it.confidence }.map { it.text.lowercase() }
        val (category, subtype) = classify(names, crop)
        val colors = dominantColors(crop)
        val formality = when {
            names.any { it in setOf("suit", "tie", "blazer", "tuxedo", "gown") } -> 4
            names.any { it in setOf("dress", "high heels", "coat") } -> 3
            names.any { it in setOf("jeans", "t-shirt", "sneakers", "shorts", "hoodie", "sportswear", "jersey") } -> 1
            else -> 2
        }
        val seasons = when {
            names.any { it in setOf("shorts", "sandal", "swimwear", "sunglasses", "flip-flops") } -> listOf("summer")
            names.any { it in setOf("coat", "sweater", "boot", "scarf", "jacket", "wool") } -> listOf("autumn", "winter")
            else -> emptyList()
        }
        return ScannedItem(
            box = box,
            category = category,
            subtype = subtype,
            colors = colors,
            pattern = "solid",
            formality = formality,
            seasons = seasons,
            styleTags = emptyList(),
            description = if (names.isEmpty()) "Scanned on device — tap to check the tags."
            else "On-device guess: ${names.take(3).joinToString()}. Tap to correct.",
        )
    }

    private fun classify(labels: List<String>, crop: Bitmap): Pair<String, String> {
        val rules = listOf(
            "dress" to listOf("dress", "gown", "sundress"),
            "shoes" to listOf("shoe", "sneaker", "boot", "footwear", "sandal", "high heels", "loafer", "flip-flops"),
            "outerwear" to listOf("jacket", "coat", "blazer", "parka", "raincoat", "cardigan", "vest"),
            "bottom" to listOf("jeans", "pants", "trousers", "shorts", "skirt", "miniskirt", "leggings", "tights"),
            "accessory" to listOf("hat", "cap", "bag", "handbag", "scarf", "tie", "belt", "sunglasses", "watch", "jewelry", "necklace", "glove"),
            "top" to listOf("shirt", "t-shirt", "sweater", "jersey", "top", "blouse", "sweatshirt", "polo", "hoodie", "tank"),
        )
        for (label in labels) {
            for ((cat, words) in rules) {
                if (words.any { label.contains(it) }) return cat to label
            }
        }
        // No clothing label: guess from shape. Tall and narrow is usually trousers.
        val ratio = crop.height.toFloat() / crop.width
        return when {
            ratio > 1.8f -> "bottom" to "trousers"
            ratio < 0.6f -> "shoes" to "shoes"
            else -> "top" to "top"
        }
    }

    // ---------------------------------------------------------------- body analysis

    override suspend fun analyzeBody(photo: Bitmap, stylePreference: String): BodyReply = withContext(Dispatchers.Default) {
        val detector = PoseDetection.getClient(
            PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE).build(),
        )
        val pose = try { detector.process(InputImage.fromBitmap(photo, 0)).await() } finally { detector.close() }

        fun lm(type: Int): PoseLandmark? = pose.getPoseLandmark(type)?.takeIf { it.inFrameLikelihood > 0.5f }
        val ls = lm(PoseLandmark.LEFT_SHOULDER); val rs = lm(PoseLandmark.RIGHT_SHOULDER)
        val lh = lm(PoseLandmark.LEFT_HIP); val rh = lm(PoseLandmark.RIGHT_HIP)
        val la = lm(PoseLandmark.LEFT_ANKLE); val ra = lm(PoseLandmark.RIGHT_ANKLE)
        if (ls == null || rs == null || lh == null || rh == null) {
            return@withContext BodyReply(error = "I couldn't see your shoulders and hips. Stand facing the camera with your whole body in frame.")
        }
        if (la == null && ra == null) {
            return@withContext BodyReply(error = "Your feet aren't in the photo. Step back so you're in frame from head to feet.")
        }

        val shoulderW = dist(ls.position, rs.position)
        val hipW = dist(lh.position, rh.position)
        val shoulderMid = mid(ls.position, rs.position)
        val hipMid = mid(lh.position, rh.position)
        val ankleY = listOfNotNull(la?.position?.y, ra?.position?.y).average().toFloat()
        val torso = abs(hipMid.y - shoulderMid.y)
        val legs = abs(ankleY - hipMid.y)
        val ratioSH = shoulderW / max(hipW, 1f)   // hip joints sit inside the hips, so ~1.4 is "balanced"
        val ratioLT = legs / max(torso, 1f)

        val shape = when {
            ratioSH > 1.6f -> "inverted triangle (shoulders wider than hips)"
            ratioSH < 1.25f -> "triangle (hips wider than shoulders)"
            else -> "rectangle / balanced (shoulders and hips about even)"
        }
        val proportions = when {
            ratioLT > 1.75f -> "longer legs, shorter torso"
            ratioLT < 1.45f -> "longer torso, shorter legs"
            else -> "balanced torso and legs"
        }
        val fits = when {
            shape.startsWith("inverted") -> listOf("straight or wide-leg trousers", "V-necks", "soft, unstructured shoulders",
                "single-breasted jackets", "lighter or patterned bottoms")
            shape.startsWith("triangle") -> listOf("structured shoulders", "boat or wide necklines", "cropped jackets",
                "straight or bootcut trousers", "darker bottoms, brighter tops")
            else -> listOf("belted or tucked waists", "tailored blazers", "layering", "wrap tops", "slim or straight trousers")
        } + when {
            proportions.startsWith("longer legs") -> listOf("longer tops and untucked layers")
            proportions.startsWith("longer torso") -> listOf("high-rise trousers with tucked tops")
            else -> emptyList()
        }

        val skin = skinSample(photo, pose)
        val (undertone, season, favor, avoid) = colouring(skin)

        BodyReply(
            bodyShape = shape,
            proportions = proportions,
            skinUndertone = undertone,
            colorSeason = season,
            flatteringFits = fits,
            colorsToFavor = favor,
            colorsToAvoid = avoid,
            styleNotes = "Measured on your phone from your pose and skin colour. It's an estimate: lighting changes " +
                "undertone, and loose clothes hide your shape. For a deeper read, switch to Claude or Gemini in Settings.",
        )
    }

    private data class Colouring(val undertone: String, val season: String, val favor: List<String>, val avoid: List<String>)

    private fun colouring(lab: DoubleArray?): Colouring {
        if (lab == null) return Colouring("neutral (couldn't read your face clearly)", "soft",
            listOf("navy", "charcoal", "soft white", "teal", "dusty rose", "taupe", "olive"), listOf("neon colours"))
        val (l, a, b) = Triple(lab[0], lab[1], lab[2])
        val hue = Math.toDegrees(atan2(b, a))
        val undertone = when {
            a < 9 && b > 12 -> "olive"
            hue >= 58 -> "warm"
            hue <= 48 -> "cool"
            else -> "neutral"
        }
        val depth = when { l < 50 -> "deep"; l > 68 -> "light"; else -> "medium" }
        return when (undertone) {
            "warm" -> if (depth == "deep") Colouring("warm", "deep autumn",
                listOf("olive", "rust", "mustard", "camel", "chocolate", "forest green", "terracotta", "cream"),
                listOf("icy pastels", "stark white", "fuchsia"))
            else Colouring("warm", "warm spring",
                listOf("camel", "cream", "coral", "warm green", "golden yellow", "turquoise", "tan", "ivory"),
                listOf("black near the face", "stark white", "icy grey"))
            "olive" -> Colouring("olive", "soft autumn",
                listOf("olive", "khaki", "teal", "terracotta", "camel", "burgundy", "cream"),
                listOf("neon colours", "icy pastels"))
            "cool" -> when (depth) {
                "deep" -> Colouring("cool", "deep winter",
                    listOf("black", "white", "navy", "emerald", "royal blue", "burgundy", "fuchsia", "charcoal"),
                    listOf("beige", "mustard", "orange"))
                else -> Colouring("cool", if (depth == "light") "light summer" else "cool summer",
                    listOf("navy", "soft grey", "lavender", "dusty pink", "light blue", "plum", "white"),
                    listOf("orange", "mustard", "camel"))
            }
            else -> Colouring("neutral", "soft $depth",
                listOf("navy", "charcoal", "soft white", "teal", "dusty rose", "taupe", "olive"),
                listOf("neon colours"))
        }
    }

    /** Average skin colour (CIELAB) from both cheeks, located from the face landmarks. */
    private fun skinSample(bmp: Bitmap, pose: com.google.mlkit.vision.pose.Pose): DoubleArray? {
        val nose = pose.getPoseLandmark(PoseLandmark.NOSE) ?: return null
        val le = pose.getPoseLandmark(PoseLandmark.LEFT_EYE) ?: return null
        val re = pose.getPoseLandmark(PoseLandmark.RIGHT_EYE) ?: return null
        val lear = pose.getPoseLandmark(PoseLandmark.LEFT_EAR)
        val rear = pose.getPoseLandmark(PoseLandmark.RIGHT_EAR)
        val eyeDist = dist(le.position, re.position)
        if (eyeDist < 6f) return null
        val r = max(2, (eyeDist * 0.22f).roundToInt())
        val cheeks = listOfNotNull(
            lear?.let { lerp(nose.position, it.position, 0.4f) },
            rear?.let { lerp(nose.position, it.position, 0.4f) },
        ).ifEmpty { listOf(PointF(nose.position.x, nose.position.y + eyeDist * 0.15f)) }

        var sr = 0.0; var sg = 0.0; var sb = 0.0; var n = 0
        for (c in cheeks) {
            for (y in (c.y.toInt() - r)..(c.y.toInt() + r)) for (x in (c.x.toInt() - r)..(c.x.toInt() + r)) {
                if (x !in 0 until bmp.width || y !in 0 until bmp.height) continue
                val p = bmp.getPixel(x, y)
                val lum = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
                if (lum < 35 || lum > 245) continue // shadows and highlights
                sr += Color.red(p); sg += Color.green(p); sb += Color.blue(p); n++
            }
        }
        if (n < 10) return null
        return rgbToLab((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
    }

    // ---------------------------------------------------------------- outfits

    override suspend fun suggestOutfits(
        items: List<ClosetItem>,
        profile: BodyProfile?,
        occasion: String,
        weather: String,
    ): OutfitReply = withContext(Dispatchers.Default) {
        val target = targetFormality(occasion)
        val w = weather.lowercase()
        val cold = w in setOf("cool", "cold", "rainy", "snowy")
        val hot = w in setOf("hot", "warm")
        val wantedSeasons = when {
            hot -> setOf("summer", "spring")
            w in setOf("cold", "snowy") -> setOf("winter", "autumn")
            cold -> setOf("autumn", "spring", "winter")
            else -> setOf("spring", "autumn", "summer")
        }
        val favor = profile?.colorsToFavor.orEmpty().map { it.lowercase() }
        val avoid = profile?.colorsToAvoid.orEmpty().map { it.lowercase() }

        fun itemScore(i: ClosetItem): Double {
            var s = -abs(i.formality - target) * 1.2
            if (i.seasons.isNotEmpty()) s += if (i.seasons.any { it.lowercase() in wantedSeasons }) 1.0 else -1.5
            val main = i.colors.firstOrNull()?.lowercase().orEmpty()
            if (favor.any { main.contains(it) || it.contains(main) && main.isNotBlank() }) s += 1.0
            if (avoid.any { it.contains(main) && main.isNotBlank() }) s -= 1.0
            return s
        }

        fun colourScore(pieces: List<ClosetItem>): Double {
            val accents = pieces.mapNotNull { it.colors.firstOrNull()?.lowercase() }.filterNot(::isNeutral).distinct()
            return when (accents.size) { 0 -> 1.0; 1 -> 2.0; 2 -> 0.3; else -> -2.0 }
        }

        val tops = items.filter { it.category == "top" }
        val bottoms = items.filter { it.category == "bottom" }
        val dresses = items.filter { it.category == "dress" }
        val shoes = items.filter { it.category == "shoes" }
        val outer = items.filter { it.category == "outerwear" }

        val bases = mutableListOf<List<ClosetItem>>()
        tops.forEach { t -> bottoms.forEach { b -> bases += listOf(t, b) } }
        dresses.forEach { bases += listOf(it) }
        if (bases.isEmpty()) throw AiException("Free mode needs at least a top and a bottom, or a dress. Check item categories in Closet.")

        val rnd = Random(System.currentTimeMillis())
        data class Candidate(val pieces: List<ClosetItem>, val score: Double)
        val candidates = bases.map { base ->
            var pieces = base
            shoes.maxByOrNull { itemScore(it) + colourScore(base + it) }?.let { pieces = pieces + it }
            if (cold || (target >= 4 && !hot)) {
                outer.maxByOrNull { itemScore(it) + colourScore(pieces + it) }?.let { pieces = pieces + it }
            }
            Candidate(pieces, pieces.sumOf { itemScore(it) } / pieces.size * 3 + colourScore(pieces) + rnd.nextDouble() * 0.8)
        }.sortedByDescending { it.score }

        // Pick variety: don't let one piece anchor every outfit.
        val chosen = mutableListOf<Candidate>()
        val uses = mutableMapOf<String, Int>()
        for (c in candidates) {
            if (chosen.size == 4) break
            val core = c.pieces.filter { it.category in setOf("top", "bottom", "dress") }
            if (core.any { (uses[it.id] ?: 0) >= 2 }) continue
            chosen += c
            core.forEach { uses[it.id] = (uses[it.id] ?: 0) + 1 }
        }

        val shapeTip = profile?.flatteringFits?.firstOrNull()
        val outfits = chosen.map { c ->
            val colours = c.pieces.mapNotNull { it.colors.firstOrNull() }.distinct().take(3)
            OutfitIdea(
                name = colours.joinToString(" + ") { it.replaceFirstChar(Char::uppercase) }.ifBlank { "Look" },
                itemIds = c.pieces.map { it.id },
                reason = buildString {
                    append("Formality fits ${occasion.ifBlank { "everyday" }.lowercase()}")
                    append(if (colourScore(c.pieces) >= 1.0) " and the colours work together" else ", with a bolder colour mix")
                    if (favor.isNotEmpty() && c.pieces.any { p -> favor.any { p.colors.firstOrNull()?.lowercase()?.contains(it) == true } })
                        append(", using colours that suit you")
                    append(".")
                },
                stylingTips = when {
                    hot -> "Keep it light: roll the sleeves and skip extra layers."
                    cold && c.pieces.none { it.category == "outerwear" } -> "Add a warm layer; none in your closet matched this look yet."
                    shapeTip != null -> "Works for you: $shapeTip."
                    else -> "Match your belt to your shoes to pull it together."
                },
            )
        }

        val missing = buildList {
            if (shoes.isEmpty()) add("a versatile pair of shoes (white sneakers or dark leather)")
            if (cold && outer.isEmpty()) add("a neutral coat or jacket")
            if (target >= 4 && items.none { it.formality >= 4 }) add("a blazer or a dressy top")
            if (bottoms.none { b -> b.colors.firstOrNull()?.let(::isNeutral) == true }) add("dark jeans or black trousers")
        }.take(3)

        OutfitReply(outfits, missing)
    }

    private fun targetFormality(occasion: String): Int {
        val o = occasion.lowercase()
        return when {
            listOf("wedding", "gala", "formal", "black tie").any { it in o } -> 5
            listOf("work", "office", "interview", "meeting", "business").any { it in o } -> 4
            listOf("date", "dinner", "party", "church").any { it in o } -> 3
            listOf("gym", "workout", "run", "hike", "sport").any { it in o } -> 1
            listOf("weekend", "travel", "casual", "everyday").any { it in o } -> 2
            else -> 2
        }
    }

    // ---------------------------------------------------------------- colour helpers

    private val palette = listOf(
        "black" to intArrayOf(20, 20, 22), "charcoal" to intArrayOf(54, 62, 70), "grey" to intArrayOf(128, 128, 128),
        "light grey" to intArrayOf(195, 195, 195), "white" to intArrayOf(242, 242, 240), "cream" to intArrayOf(240, 230, 205),
        "beige" to intArrayOf(215, 195, 160), "camel" to intArrayOf(193, 154, 107), "brown" to intArrayOf(110, 70, 40),
        "khaki" to intArrayOf(185, 170, 126), "olive" to intArrayOf(107, 107, 46), "green" to intArrayOf(46, 139, 87),
        "forest green" to intArrayOf(34, 85, 51), "navy" to intArrayOf(30, 40, 70), "blue" to intArrayOf(46, 110, 190),
        "light blue" to intArrayOf(150, 190, 230), "denim" to intArrayOf(74, 106, 143), "red" to intArrayOf(190, 40, 40),
        "burgundy" to intArrayOf(110, 25, 40), "pink" to intArrayOf(235, 150, 170), "orange" to intArrayOf(230, 126, 34),
        "mustard" to intArrayOf(212, 160, 23), "yellow" to intArrayOf(240, 200, 40), "purple" to intArrayOf(120, 60, 150),
        "lavender" to intArrayOf(185, 167, 217), "teal" to intArrayOf(19, 141, 144),
    ).map { (name, c) -> name to rgbToLab(c[0], c[1], c[2]) }

    private val neutrals = setOf("black", "white", "grey", "gray", "charcoal", "navy", "beige", "cream", "ivory",
        "camel", "tan", "khaki", "denim", "brown", "taupe", "stone", "light grey")

    private fun isNeutral(c: String) = neutrals.any { c.contains(it) }

    /** Names the one or two main colours in the centre of a garment photo. */
    private fun dominantColors(bmp: Bitmap): List<String> {
        val small = Bitmap.createScaledBitmap(bmp, 48, 48, true)
        val counts = mutableMapOf<String, Int>()
        for (y in 8 until 40) for (x in 8 until 40) {
            val p = small.getPixel(x, y)
            val lab = rgbToLab(Color.red(p), Color.green(p), Color.blue(p))
            val name = palette.minBy { labDist(it.second, lab) }.first
            counts[name] = (counts[name] ?: 0) + 1
        }
        val total = counts.values.sum().toFloat()
        val ranked = counts.entries.sortedByDescending { it.value }
        return ranked.take(2).filterIndexed { i, e -> i == 0 || e.value / total >= 0.2f }.map { it.key }
    }

    // ---------------------------------------------------------------- geometry & colour maths

    private fun dist(a: PointF, b: PointF) = hypot(a.x - b.x, a.y - b.y)
    private fun mid(a: PointF, b: PointF) = PointF((a.x + b.x) / 2, (a.y + b.y) / 2)
    private fun lerp(a: PointF, b: PointF, t: Float) = PointF(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    private fun clamp(r: Rect, bmp: Bitmap): Rect {
        val left = r.left.coerceIn(0, bmp.width - 2)
        val top = r.top.coerceIn(0, bmp.height - 2)
        return Rect(left, top, r.right.coerceIn(left + 1, bmp.width), r.bottom.coerceIn(top + 1, bmp.height))
    }

    private fun normalized(r: Rect, bmp: Bitmap) = listOf(
        r.top * 1000 / bmp.height, r.left * 1000 / bmp.width, r.bottom * 1000 / bmp.height, r.right * 1000 / bmp.width,
    )

    private fun iou(a: Rect, b: Rect): Float {
        val ix = max(0, min(a.right, b.right) - max(a.left, b.left))
        val iy = max(0, min(a.bottom, b.bottom) - max(a.top, b.top))
        val inter = ix.toFloat() * iy
        val union = a.width().toFloat() * a.height() + b.width().toFloat() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }

    private fun labDist(a: DoubleArray, b: DoubleArray) =
        sqrt((a[0] - b[0]).pow(2) + (a[1] - b[1]).pow(2) + (a[2] - b[2]).pow(2))

    private fun rgbToLab(r: Int, g: Int, b: Int): DoubleArray {
        fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
        val rl = lin(r); val gl = lin(g); val bl = lin(b)
        val x = (rl * 0.4124 + gl * 0.3576 + bl * 0.1805) / 0.95047
        val y = (rl * 0.2126 + gl * 0.7152 + bl * 0.0722)
        val z = (rl * 0.0193 + gl * 0.1192 + bl * 0.9505) / 1.08883
        fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
        return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
    }
}
