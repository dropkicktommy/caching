package caching.core

/** A QR code in the standard's byte mode at its lowest correction level, which packs a whole invite into the fewest squares. */
class Qr private constructor(val size: Int, private val dark: BooleanArray) {
    operator fun get(x: Int, y: Int) = dark[y * size + x]

    companion object {
        private val ECC = intArrayOf(0, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30)
        private val BLOCKS = intArrayOf(0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25)
        private fun raw(v: Int): Int { var r = (16 * v + 128) * v + 64; if (v >= 2) { val n = v / 7 + 2; r -= (25 * n - 10) * n - 55; if (v >= 7) r -= 36 }; return r / 8 }
        private fun room(v: Int) = raw(v) - ECC[v] * BLOCKS[v]
        private fun mul(a: Int, b: Int): Int { var z = 0; for (i in 7 downTo 0) { z = (z shl 1) xor ((z ushr 7) * 0x11D); z = z xor ((b ushr i and 1) * a) }; return z and 255 }
        private fun divisor(n: Int): IntArray { val r = IntArray(n); r[n - 1] = 1; var root = 1; repeat(n) { for (j in 0 until n) { r[j] = mul(r[j], root); if (j + 1 < n) r[j] = r[j] xor r[j + 1] }; root = mul(root, 2) }; return r }
        private fun remainder(d: IntArray, g: IntArray): IntArray { val r = IntArray(g.size); for (b in d) { val f = b xor r[0]; for (i in 0 until r.size - 1) r[i] = r[i + 1]; r[r.size - 1] = 0; for (i in r.indices) r[i] = r[i] xor mul(g[i], f) }; return r }

        fun of(text: String): Qr { val data = text.toByteArray(); val v = (1..40).firstOrNull { data.size + (if (it < 10) 2 else 3) <= room(it) } ?: throw IllegalArgumentException("Too long for a QR code"); val size = v * 4 + 17
            // The message, then padding to fill the code
            val bits = ArrayList<Boolean>(); fun put(x: Int, n: Int) { for (i in n - 1 downTo 0) bits += (x ushr i and 1) == 1 }
            put(4, 4); put(data.size, if (v < 10) 8 else 16); data.forEach { put(it.toInt() and 255, 8) }; val cap = room(v) * 8; put(0, minOf(4, cap - bits.size)); put(0, (8 - bits.size % 8) % 8); var pad = 0xEC; while (bits.size < cap) { put(pad, 8); pad = pad xor 0xFD }
            val words = IntArray(room(v)) { w -> (0..7).fold(0) { a, i -> a shl 1 or if (bits[w * 8 + i]) 1 else 0 } }
            // Split into blocks, each with its own correction, and interleave them
            val n = BLOCKS[v]; val short = n - raw(v) % n; val len = raw(v) / n; val g = divisor(ECC[v]); var k = 0; val blocks = List(n) { i -> val d = words.copyOfRange(k, k + len - ECC[v] + if (i < short) 0 else 1); k += d.size; d to remainder(d, g) }
            val all = ArrayList<Int>(); for (i in 0..len - ECC[v]) for ((d, _) in blocks) if (i < d.size) all += d[i]; for (i in 0 until ECC[v]) for ((_, e) in blocks) all += e[i]

            val m = BooleanArray(size * size); val fixed = BooleanArray(size * size); fun set(x: Int, y: Int, on: Boolean) { if (x in 0 until size && y in 0 until size) { m[y * size + x] = on; fixed[y * size + x] = true } }
            for (i in 0 until size) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
            for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) for (dy in -4..4) for (dx in -4..4) { val r = maxOf(Math.abs(dx), Math.abs(dy)); set(cx + dx, cy + dy, r != 2 && r != 4) }
            val at = if (v == 1) emptyList() else { val c = v / 7 + 2; val step = if (v == 32) 26 else (v * 4 + c * 2 + 1) / (c * 2 - 2) * 2; listOf(6) + List(c - 1) { size - 7 - it * step }.reversed() }
            for (a in at) for (b in at) if (!(a == 6 && b == 6 || a == 6 && b == size - 7 || a == size - 7 && b == 6)) for (dy in -2..2) for (dx in -2..2) set(a + dx, b + dy, maxOf(Math.abs(dx), Math.abs(dy)) != 1)
            fun format(mask: Int) { val d = 1 shl 3 or mask; var r = d; repeat(10) { r = (r shl 1) xor ((r ushr 9) * 0x537) }; val f = (d shl 10 or r) xor 0x5412; fun bit(i: Int) = (f ushr i and 1) == 1
                for (i in 0..5) set(8, i, bit(i)); set(8, 7, bit(6)); set(8, 8, bit(7)); set(7, 8, bit(8)); for (i in 9..14) set(14 - i, 8, bit(i)); for (i in 0..7) set(size - 1 - i, 8, bit(i)); for (i in 8..14) set(8, size - 15 + i, bit(i)); set(8, size - 8, true) }
            format(0); if (v >= 7) { var r = v; repeat(12) { r = (r shl 1) xor ((r ushr 11) * 0x1F25) }; val f = v shl 12 or r; for (i in 0..17) { val on = (f ushr i and 1) == 1; val a = size - 11 + i % 3; val b = i / 3; set(a, b, on); set(b, a, on) } }

            var i = 0; var right = size - 1; while (right >= 1) { if (right == 6) right = 5; for (vert in 0 until size) for (j in 0..1) { val x = right - j; val up = (right + 1 and 2) == 0; val y = if (up) size - 1 - vert else vert; if (!fixed[y * size + x] && i < all.size * 8) { m[y * size + x] = (all[i ushr 3] ushr (7 - (i and 7)) and 1) == 1; i++ } }; right -= 2 }
            fun flip(mask: Int) { for (y in 0 until size) for (x in 0 until size) if (!fixed[y * size + x] && when (mask) { 0 -> (x + y) % 2; 1 -> y % 2; 2 -> x % 3; 3 -> (x + y) % 3; 4 -> (x / 3 + y / 2) % 2; 5 -> x * y % 2 + x * y % 3; 6 -> (x * y % 2 + x * y % 3) % 2; else -> ((x + y) % 2 + x * y % 3) % 2 } == 0) m[y * size + x] = !m[y * size + x] }
            /** Long runs and big blocks confuse scanners, so the pattern with the fewest wins. */
            fun cost(): Int { var c = 0; for (t in 0..1) for (a in 0 until size) { var run = 0; var last = false; for (b in 0 until size) { val on = if (t == 0) m[a * size + b] else m[b * size + a]; if (b > 0 && on == last) { run++; if (run == 5) c += 3 else if (run > 5) c++ } else run = 1; last = on } }
                for (y in 0 until size - 1) for (x in 0 until size - 1) { val q = m[y * size + x]; if (q == m[y * size + x + 1] && q == m[(y + 1) * size + x] && q == m[(y + 1) * size + x + 1]) c += 3 }; return c + Math.abs(m.count { it } * 20 - size * size * 10) / (size * size) * 10 }
            val best = (0..7).minBy { flip(it); format(it); val c = cost(); flip(it); c }; flip(best); format(best); return Qr(size, m)
        }
    }
}
