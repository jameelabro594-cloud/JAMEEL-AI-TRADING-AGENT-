package com.agent.trader.model

/** Experimental AI analysis. Not financial advice. */
enum class Signal(val spoken: String) {
    STRONG_UP("Strong up"), UP("Up"), NEUTRAL("Wait"), DOWN("Down"), STRONG_DOWN("Strong down")
}

data class TradingSignal(
    val signal: Signal,
    val confidence: Int,
    val timeframeGuess: String,
    val keyLevels: List<String>,
    val rationale: String,
    val isMock: Boolean = false,
    val time: Long = System.currentTimeMillis()
)
