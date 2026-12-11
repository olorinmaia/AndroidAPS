package app.aaps.core.interfaces.source

/**
 * The last reading of a sensor that is worn but not in use yet, for example a pre-soak sensor.
 *
 * It is only shown to people. It never goes to the loop, the graph or the database.
 *
 * @param mgdl the glucose value in mg/dL
 * @param timestamp the time of the reading (epoch ms)
 */
data class StandbySensorReading(
    val mgdl: Double,
    val timestamp: Long,
)
