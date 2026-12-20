package com.tendaf6.manager.engine

import com.tendaf6.manager.core.router.TendaSerializers
import com.tendaf6.manager.core.router.WifiScanItemDto
import kotlin.math.abs

data class ChannelScore(
    val channel: Int,
    val score: Double, // Higher = more congested
    val directCount: Int,
)

data class ChannelRecommendation(
    val scores: List<ChannelScore>,
    val bestChannel: Int,
    val scannedCount: Int,
)

object ChannelOptimizer {

    /**
     * Scores 2.4GHz channels (1..11) using overlapping channel interference weights (±4 channels).
     * Recommends the least congested non-overlapping channel among 1, 6, and 11.
     */
    fun analyze(networks: List<WifiScanItemDto>, maxChannel: Int = 11): ChannelRecommendation {
        val scores = (1..maxChannel).map { ch ->
            var interference = 0.0
            var direct = 0
            for (net in networks) {
                val netCh = net.wifiScanChannel.toIntOrNull() ?: continue
                if (netCh == ch) direct++
                val diff = abs(ch - netCh)
                val overlapWeight = when (diff) {
                    0 -> 1.0
                    1 -> 0.78
                    2 -> 0.52
                    3 -> 0.28
                    4 -> 0.12
                    else -> 0.0
                }
                if (overlapWeight > 0.0) {
                    val strength = TendaSerializers.signalDbmToPercent(net.wifiScanSignalStrength) / 100.0
                    interference += overlapWeight * strength.coerceAtLeast(0.1)
                }
            }
            ChannelScore(channel = ch, score = interference, directCount = direct)
        }
        val candidates = scores.filter { it.channel in listOf(1, 6, 11) }.ifEmpty { scores }
        val best = candidates.minByOrNull { it.score }?.channel ?: 1
        return ChannelRecommendation(
            scores = scores,
            bestChannel = best,
            scannedCount = networks.size,
        )
    }
}
