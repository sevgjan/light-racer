package io.github.sevgjan.racer

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Screen width in game pixels. Every screen is this wide and scaled up 10x on the phone. */
const val W = 108

const val OFF: Byte = 0
const val ON: Byte = 1
/** Scenery: dim, so it never looks like something to dodge. */
const val DIM: Byte = 2
/** Only in sprites: draws OFF, but covers what is behind (windows, tyres, slots). */
const val BLK: Byte = 3

/** A sprite. Rows use `#` lit, `+` dim, `x` black and `.` clear. */
class Sprite(val w: Int, val h: Int, val d: ByteArray) {
    operator fun get(x: Int, y: Int): Byte = d[y * w + x]

    /** Adds a one-pixel black edge so dim scenery never melts into what is behind it. */
    fun outlined(): Sprite {
        val ow = w + 2
        val oh = h + 2
        val o = ByteArray(ow * oh)
        for (y in 0 until h) for (x in 0 until w) if (d[y * w + x] != OFF) {
            for (j in 0..2) for (i in 0..2) { val k = (y + j) * ow + x + i; if (o[k] == OFF) o[k] = BLK }
        }
        for (y in 0 until h) for (x in 0 until w) { val v = d[y * w + x]; if (v != OFF) o[(y + 1) * ow + x + 1] = v }
        return Sprite(ow, oh, o)
    }

    /** The cabin (rows above [row]) shifted sideways: the car leans when it steers. */
    /** A car turning: rows above [row] shift by [dx] and the bottom [bottom] rows the other way, the body between stays. */
    fun lean(row: Int, dx: Int, bottom: Int = 2): Sprite {
        val o = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val sx = if (y < row) x - dx else if (y >= h - bottom) x + dx else x
            o[y * w + x] = if (sx in 0 until w) d[y * w + sx] else OFF
        }
        return Sprite(w, h, o)
    }

    companion object {
        fun of(vararg rows: String): Sprite {
            val w = rows[0].length
            require(rows.all { it.length == w }) { "ragged sprite: ${rows.map { it.length }}" }
            val d = ByteArray(w * rows.size)
            rows.forEachIndexed { y, r ->
                r.forEachIndexed { x, c ->
                    d[y * w + x] = when (c) {
                        '#' -> ON; '+' -> DIM; 'x' -> BLK; '.' -> OFF
                        else -> error("bad sprite char $c")
                    }
                }
            }
            return Sprite(w, rows.size, d)
        }

        /** Left halves, mirrored into a symmetric sprite. */
        fun sym(vararg halves: String): Sprite = of(*halves.map { it + it.reversed() }.toTypedArray())
    }
}

class Glyph(val w: Int, val rows: IntArray)

class PixelFont(val glyphs: Map<Char, Glyph>, val height: Int, val space: Int)

/** A 1-bit screen [W] wide and [h] tall. */
class Screen(val h: Int) {
    val pixels = ByteArray(W * h)

    fun clear() = pixels.fill(OFF)

    fun set(x: Int, y: Int, v: Byte) {
        if (x < 0 || y < 0 || x >= W || y >= h) return
        pixels[y * W + x] = if (v == BLK) OFF else v
    }

    operator fun get(x: Int, y: Int): Byte = if (x < 0 || y < 0 || x >= W || y >= h) OFF else pixels[y * W + x]

    fun hline(x0: Int, x1: Int, y: Int, v: Byte = ON) {
        for (x in max(0, x0)..minOf(W - 1, x1)) set(x, y, v)
    }

    fun fill(x: Int, y: Int, w: Int, hh: Int, v: Byte = ON) {
        for (j in 0 until hh) hline(x, x + w - 1, y + j, v)
    }

    fun rect(x: Int, y: Int, w: Int, hh: Int, v: Byte = ON) {
        hline(x, x + w - 1, y, v); hline(x, x + w - 1, y + hh - 1, v)
        for (j in 0 until hh) { set(x, y + j, v); set(x + w - 1, y + j, v) }
    }

    fun dots(x0: Int, x1: Int, y: Int, v: Byte = ON) {
        var x = x0
        while (x <= x1) { set(x, y, v); x += 2 }
    }

    fun blit(s: Sprite, x: Int, y: Int, flip: Boolean = false, top: Int = 0, clip: Int = h, only: Byte = OFF) {
        for (j in 0 until s.h) {
            val yy = y + j
            if (yy < top || yy >= clip) continue
            for (i in 0 until s.w) {
                val v = s.d[j * s.w + if (flip) s.w - 1 - i else i]
                if (v == OFF) continue
                set(x + i, yy, if (only != OFF && v != BLK) only else v)
            }
        }
    }

    /** [s] scaled to [dw] pixels wide, anchored at its bottom centre. Nearest neighbour, like old hardware. */
    fun blitScaled(s: Sprite, cx: Float, by: Float, dw: Float, clip: Int = h, top: Int = 0, flip: Boolean = false) {
        if (dw < 1f) return
        val k = dw / s.w
        val dh = max(1, (s.h * k).roundToInt())
        val dwi = max(1, dw.roundToInt())
        val x0 = (cx - dwi / 2f).roundToInt()
        val y0 = (by - dh).roundToInt()
        for (j in 0 until dh) {
            val yy = y0 + j
            if (yy < top || yy >= clip || yy >= h) continue
            val sy = minOf(s.h - 1, floor(j / k).toInt())
            for (i in 0 until dwi) {
                val sx = minOf(s.w - 1, floor(i / k).toInt())
                val v = s.d[sy * s.w + if (flip) s.w - 1 - sx else sx]
                if (v != OFF) set(x0 + i, yy, v)
            }
        }
    }

    fun width(text: String, font: PixelFont, scale: Int = 1): Int {
        var n = 0
        for (c in text.uppercase()) n += if (c == ' ') font.space else (font.glyphs[c]?.w?.plus(1) ?: 0)
        return (n - 1) * scale
    }

    /** Draws [text]; returns the x just past it. */
    fun text(text: String, x: Int, y: Int, font: PixelFont = Font3, v: Byte = ON, scale: Int = 1): Int {
        var cx = x
        for (c in text.uppercase()) {
            if (c == ' ') { cx += font.space * scale; continue }
            val g = font.glyphs[c] ?: continue
            for (j in g.rows.indices) for (i in 0 until g.w) {
                if (g.rows[j] and (1 shl (g.w - 1 - i)) != 0) {
                    for (a in 0 until scale) for (b in 0 until scale) set(cx + i * scale + b, y + j * scale + a, v)
                }
            }
            cx += (g.w + 1) * scale
        }
        return cx
    }

    fun textCentered(text: String, y: Int, font: PixelFont = Font3, v: Byte = ON, scale: Int = 1, cx: Int = W / 2): Int =
        text(text, cx - width(text, font, scale) / 2, y, font, v, scale)

    fun textRight(text: String, right: Int, y: Int, font: PixelFont = Font3, v: Byte = ON) =
        text(text, right - width(text, font) + 1, y, font, v)

    /** Text on a black box with a lit frame: readable over anything. */
    fun banner(lines: List<String>, y: Int, font: PixelFont = Font3) {
        val lh = font.height + 2
        val bw = lines.maxOf { width(it, font) } + 10
        val bh = lines.size * lh + 5
        val x = W / 2 - bw / 2
        fill(x, y, bw, bh, OFF); rect(x, y, bw, bh)
        lines.forEachIndexed { i, l -> textCentered(l, y + 3 + i * lh, font) }
    }

    /** Pushes everything into the background: lit becomes dim, dim goes out. Used under the pause menu. */
    fun fade() {
        for (i in pixels.indices) pixels[i] = when (pixels[i]) { ON -> DIM; DIM -> OFF; else -> OFF }
    }
}

private fun hexFont(height: Int, space: Int, spec: String): PixelFont {
    val map = HashMap<Char, Glyph>()
    for (e in spec.split('|')) {
        val c = e[0]
        val hex = e.substring(2)
        map[c] = Glyph(5, IntArray(height) { hex.substring(it * 2, it * 2 + 2).toInt(16) })
    }
    return PixelFont(map, height, space)
}

/** 5x7, in the style of an LCD character generator: banners, the clock, titles. */
val Font5 = hexFont(
    7, 4,
    "0 0E11131519110E|1 040C040404040E|2 0E11010204081F|3 1F02040201110E|4 02060A121F0202|5 1F101E0101110E|" +
        "6 0608101E11110E|7 1F010204080808|8 0E11110E11110E|9 0E11110F01020C|A 0E1111111F1111|B 1E11111E11111E|" +
        "C 0E11101010110E|D 1C12111111121C|E 1F10101E10101F|F 1F10101E101010|G 0E11101711110F|H 1111111F111111|" +
        "I 0E04040404040E|J 0702020202120C|K 11121418141211|L 1010101010101F|M 111B1515111111|N 11111915131111|" +
        "O 0E11111111110E|P 1E11111E101010|Q 0E11111115120D|R 1E11111E141211|S 0F10100E01011E|T 1F040404040404|" +
        "U 1111111111110E|V 11111111110A04|W 1111111515150A|X 11110A040A1111|Y 1111110A040404|Z 1F01020408101F|" +
        "! 04040404040004|- 0000001F000000|. 00000000000C0C|: 000C0C000C0C00|+ 0004041F040400|/ 00010204081000",
).let { f -> PixelFont(f.glyphs + mapOf(' ' to Glyph(5, IntArray(7))), 7, 4) }

/** 3x5 status-bar font; M, N and W are wider. */
val Font3: PixelFont = run {
    val map = HashMap<Char, Glyph>()
    "0 75557|1 26227|2 71747|3 71317|4 55711|5 74717|6 74757|7 71222|8 75757|9 75717|A 25755|B 65656|C 34443|D 65556|E 74647|F 74644|G 34553|H 55755|I 72227|J 11152|K 55655|L 44447|O 25552|P 65644|Q 25563|R 65655|S 34216|T 72222|U 55557|V 55552|X 55255|Y 55222|Z 71247|: 02020|. 00002|- 00700|/ 11244|! 22202|+ 02720"
        .split('|').forEach { e -> map[e[0]] = Glyph(3, IntArray(5) { e[2 + it] - '0' }) }
    map['M'] = Glyph(5, intArrayOf(17, 27, 21, 17, 17))
    map['N'] = Glyph(4, intArrayOf(9, 13, 11, 9, 9))
    map['W'] = Glyph(5, intArrayOf(17, 17, 21, 27, 17))
    PixelFont(map, 5, 3)
}
