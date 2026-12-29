package com.example.data.location

object GeohashEncoder {
    private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"

    /**
     * Encodes coordinates into a base32 geohash string.
     * Precision 7 represents a ~153m x 153m cell, ideal for grouping reads within the same store.
     */
    fun encode(latitude: Double, longitude: Double, precision: Int = 7): String {
        val latRange = doubleArrayOf(-90.0, 90.0)
        val lonRange = doubleArrayOf(-180.0, 180.0)
        val hash = StringBuilder()
        var isEvenBit = true
        var bit = 0
        var charIndex = 0

        while (hash.length < precision) {
            if (isEvenBit) {
                val mid = (lonRange[0] + lonRange[1]) / 2.0
                if (longitude >= mid) {
                    charIndex = (charIndex shl 1) or 1
                    lonRange[0] = mid
                } else {
                    charIndex = charIndex shl 1
                    lonRange[1] = mid
                }
            } else {
                val mid = (latRange[0] + latRange[1]) / 2.0
                if (latitude >= mid) {
                    charIndex = (charIndex shl 1) or 1
                    latRange[0] = mid
                } else {
                    charIndex = charIndex shl 1
                    latRange[1] = mid
                }
            }
            isEvenBit = !isEvenBit
            if (bit < 4) {
                bit++
            } else {
                hash.append(BASE32[charIndex])
                bit = 0
                charIndex = 0
            }
        }
        return hash.toString()
    }
}
