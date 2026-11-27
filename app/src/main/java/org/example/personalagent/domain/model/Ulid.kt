package org.example.personalagent.domain.model

import java.security.SecureRandom

object Ulid {
    private const val ENCODING = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val TIME_LENGTH = 10
    private const val RANDOM_LENGTH = 16
    private val random = SecureRandom()

    fun newId(epochMillis: Long = System.currentTimeMillis()): String {
        val chars = CharArray(TIME_LENGTH + RANDOM_LENGTH)
        var time = epochMillis
        for (index in TIME_LENGTH - 1 downTo 0) {
            chars[index] = ENCODING[(time and 31L).toInt()]
            time = time ushr 5
        }
        for (index in 0 until RANDOM_LENGTH) {
            chars[TIME_LENGTH + index] = ENCODING[random.nextInt(ENCODING.length)]
        }
        return String(chars)
    }
}