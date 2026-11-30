package com.packfare.app.domain

import kotlin.math.cos

/**
 * The "tail": about 78,000 small towns from GeoNames' 1,000+ list, kept in compact arrays instead of
 * as one [Destination] object each (that would cost tens of megabytes of memory). A [Destination] is
 * built only when a search, lookup or list actually needs it.
 *
 * File `/packfare/tail.txt`: first line `#count`, then `name|ISO|lat|lon|airport IATA|km to airport|landmass id|GeoNames id|population|score|rail 0/1`.
 * Tail towns rank after every other place with the same quality of match, best tourism score first.
 */
internal object TailStore {
    private class Data(
        val n: Int,
        val nameOff: IntArray,
        val names: ByteArray,
        val lowOff: IntArray,
        val low: ByteArray,
        val lat: FloatArray,
        val lon: FloatArray,
        val iso: ShortArray,
        val iata: ShortArray,
        val km: ShortArray,
        val landmass: IntArray,
        val gid: IntArray,
        val pop: IntArray,
        val score: ByteArray,
        val rail: ByteArray,
        val isoTable: Array<String>,
        val iataTable: Array<String>,
        /** Town numbers sorted by lowercase name, for binary search. */
        val order: IntArray,
        /** Town numbers per country, A–Z by name. */
        val byIso: Map<String, IntArray>,
    )

    private val data: Data by lazy { load() }

    val size: Int get() = data.n

    private fun load(): Data {
        val stream = TailStore::class.java.getResourceAsStream("/packfare/tail.txt") ?: return empty()
        val lines = stream.bufferedReader(Charsets.UTF_8).readLines()
        if (lines.isEmpty()) return empty()
        val n0 = lines.size - 1
        val nameOff = IntArray(n0 + 1)
        val lowOff = IntArray(n0 + 1)
        val lat = FloatArray(n0)
        val lon = FloatArray(n0)
        val isoIdx = ShortArray(n0)
        val iataIdx = ShortArray(n0)
        val km = ShortArray(n0)
        val lm = IntArray(n0)
        val gid = IntArray(n0)
        val popA = IntArray(n0)
        val scoreA = ByteArray(n0)
        val railA = ByteArray(n0)
        val nb = java.io.ByteArrayOutputStream(n0 * 14)
        val lb = java.io.ByteArrayOutputStream(n0 * 14)
        val isoTable = ArrayList<String>()
        val iataTable = ArrayList<String>().apply { add("") }
        val isoMap = HashMap<String, Int>()
        val iataMap = HashMap<String, Int>().apply { put("", 0) }
        var n = 0
        for (k in 1 until lines.size) {
            val p = lines[k].split('|')
            if (p.size < 7 || World.country(p[1]) == null) continue
            val la = p[2].toFloatOrNull() ?: continue
            val lo = p[3].toFloatOrNull() ?: continue
            nameOff[n] = nb.size()
            lowOff[n] = lb.size()
            nb.write(p[0].toByteArray(Charsets.UTF_8))
            lb.write(p[0].lowercase().toByteArray(Charsets.UTF_8))
            lat[n] = la
            lon[n] = lo
            isoIdx[n] = isoMap.getOrPut(p[1]) { isoTable.add(p[1]); isoTable.size - 1 }.toShort()
            iataIdx[n] = iataMap.getOrPut(p[4]) { iataTable.add(p[4]); iataTable.size - 1 }.toShort()
            km[n] = (p[5].toIntOrNull() ?: -1).toShort()
            lm[n] = p[6].toIntOrNull() ?: 0
            gid[n] = p.getOrElse(7) { "" }.toIntOrNull() ?: 0
            popA[n] = p.getOrElse(8) { "" }.toIntOrNull() ?: 0
            scoreA[n] = (p.getOrElse(9) { "" }.toIntOrNull() ?: 0).toByte()
            railA[n] = if (p.getOrElse(10) { "0" } == "1") 1 else 0
            n++
        }
        nameOff[n] = nb.size()
        lowOff[n] = lb.size()
        val names = nb.toByteArray()
        val low = lb.toByteArray()
        val d0 = Data(n, nameOff, names, lowOff, low, lat, lon, isoIdx, iataIdx, km, lm, gid, popA, scoreA, railA, isoTable.toTypedArray(), iataTable.toTypedArray(), IntArray(0), emptyMap())
        val order = (0 until n).sortedWith { a, b -> cmp(d0, a, b) }.toIntArray()
        val byIso = HashMap<String, IntArray>()
        val groups = HashMap<String, ArrayList<Int>>()
        for (i in order) groups.getOrPut(d0.isoTable[d0.iso[i].toInt()]) { ArrayList() }.add(i)
        for ((k, v) in groups) byIso[k] = v.sortedByDescending { scoreA[it].toInt() }.toIntArray()
        return Data(n, nameOff, names, lowOff, low, lat, lon, isoIdx, iataIdx, km, lm, gid, popA, scoreA, railA, d0.isoTable, d0.iataTable, order, byIso)
    }

    private fun empty() = Data(0, IntArray(1), ByteArray(0), IntArray(1), ByteArray(0), FloatArray(0), FloatArray(0), ShortArray(0),
        ShortArray(0), ShortArray(0), IntArray(0), IntArray(0), IntArray(0), ByteArray(0), ByteArray(0), emptyArray(), arrayOf(""), IntArray(0), emptyMap())

    private fun cmp(d: Data, a: Int, b: Int): Int {
        var i = d.lowOff[a]
        var j = d.lowOff[b]
        val ie = d.lowOff[a + 1]
        val je = d.lowOff[b + 1]
        while (i < ie && j < je) {
            val x = d.low[i].toInt() and 0xFF
            val y = d.low[j].toInt() and 0xFF
            if (x != y) return x - y
            i++; j++
        }
        return (ie - i) - (je - j)
    }

    /** Compares the lowercase name of town [a] with [q] (already UTF-8 bytes). */
    private fun cmpTo(d: Data, a: Int, q: ByteArray): Int {
        var i = d.lowOff[a]
        val ie = d.lowOff[a + 1]
        var j = 0
        while (i < ie && j < q.size) {
            val x = d.low[i].toInt() and 0xFF
            val y = q[j].toInt() and 0xFF
            if (x != y) return x - y
            i++; j++
        }
        return (ie - i) - (q.size - j)
    }

    private fun name(d: Data, i: Int) = String(d.names, d.nameOff[i], d.nameOff[i + 1] - d.nameOff[i], Charsets.UTF_8)

    fun get(i: Int): Destination {
        val d = data
        val iso = d.isoTable[d.iso[i].toInt()]
        val c = World.country(iso)!!
        val k = d.km[i].toInt()
        val nm = name(d, i)
        return Destination(
            name = nm,
            region = c.name,
            lat = d.lat[i].toDouble(),
            lon = d.lon[i].toDouble(),
            tier = CostTier.MID,
            rail = d.rail[i].toInt() == 1,
            airport = d.iataTable[d.iata[i].toInt()].ifEmpty { null },
            hub = false,
            iso = c.iso,
            country = c.name,
            costFactor = c.factor,
            airportKm = if (k >= 0) k else null,
            bulk = true,
            landmass = d.landmass[i],
            geonameId = d.gid[i].toLong(),
            pop = d.pop[i],
            score = d.score[i].toInt(),
            permitNote = World.countryNote(c.iso),
        )
    }

    /** First tail town whose lowercase name equals [lower]. */
    fun findExact(lower: String): Destination? {
        val d = data
        if (d.n == 0) return null
        val q = lower.toByteArray(Charsets.UTF_8)
        var lo = 0
        var hi = d.n - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = cmpTo(d, d.order[mid], q)
            if (c == 0) return get(d.order[mid])
            if (c < 0) lo = mid + 1 else hi = mid - 1
        }
        return null
    }

    /** A tail town named "<lower> (...)": the plain name asked for, with a disambiguating suffix. */
    fun findBase(lower: String): Destination? {
        val d = data
        if (d.n == 0) return null
        val q = "$lower (".toByteArray(Charsets.UTF_8)
        var lo = 0
        var hi = d.n
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cmpTo(d, d.order[mid], q) < 0) lo = mid + 1 else hi = mid
        }
        if (lo >= d.n) return null
        val i = d.order[lo]
        val len = d.lowOff[i + 1] - d.lowOff[i]
        if (len < q.size) return null
        for (k in q.indices) if (d.low[d.lowOff[i] + k] != q[k]) return null
        return get(i)
    }

    /** Up to [limit] towns whose name contains [lower]: names that start with it first, then best tourism score. */
    fun search(lower: String, limit: Int): List<Destination> {
        val d = data
        if (d.n == 0 || lower.isEmpty()) return emptyList()
        val q = lower.toByteArray(Charsets.UTF_8)
        // Keep only the best [limit] matches while scanning; the head of the queue is the current worst.
        val cmp = Comparator<Int> { a, b -> rank(d, b, q).compareTo(rank(d, a, q)) }
        val best = java.util.PriorityQueue<Int>(limit + 1, cmp)
        for (i in 0 until d.n) {
            if (indexOf(d.low, d.lowOff[i], d.lowOff[i + 1], q) < 0) continue
            best.add(i)
            if (best.size > limit) best.poll()
        }
        return best.sortedBy { rank(d, it, q) }.map { get(it) }
    }

    /** Smaller is better: starts-with first, then higher score, then shorter name. */
    private fun rank(d: Data, i: Int, q: ByteArray): Long {
        val s = d.lowOff[i]
        var starts = d.lowOff[i + 1] - s >= q.size
        if (starts) for (k in q.indices) if (d.low[s + k] != q[k]) { starts = false; break }
        val len = (d.lowOff[i + 1] - s).toLong()
        return (if (starts) 0L else 1L shl 40) + ((99 - d.score[i].toInt()).toLong() shl 20) + len
    }

    private fun indexOf(h: ByteArray, s: Int, e: Int, q: ByteArray): Int {
        val last = e - q.size
        var i = s
        while (i <= last) {
            if (h[i] == q[0]) {
                var k = 1
                while (k < q.size && h[i + k] == q[k]) k++
                if (k == q.size) return i
            }
            i++
        }
        return -1
    }

    /** The [limit] tail towns closest to a point, with km. */
    fun nearest(lat: Double, lon: Double, limit: Int): List<Pair<Destination, Int>> {
        val d = data
        if (d.n == 0) return emptyList()
        val kx = cos(Math.toRadians(lat)).coerceAtLeast(0.01)
        val best = java.util.PriorityQueue<Pair<Int, Double>>(limit + 1) { a, b -> b.second.compareTo(a.second) }
        for (i in 0 until d.n) {
            val dy = (d.lat[i] - lat)
            val dx = (d.lon[i] - lon) * kx
            val sq = dy * dy + dx * dx
            if (best.size < limit || sq < best.peek().second) {
                best.add(i to sq)
                if (best.size > limit) best.poll()
            }
        }
        return best.sortedBy { it.second }.map { (i, _) ->
            val t = get(i)
            t to FareEstimator.haversineKm(lat, lon, t.lat, t.lon).toInt()
        }
    }

    /** All tail towns of a country, A–Z. */
    fun inCountry(iso: String): List<Destination> = data.byIso[iso]?.map { get(it) } ?: emptyList()
}
