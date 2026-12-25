package com.myspace.games

/** يقرأ FPS طبقة اللعبة من ناتج SurfaceFlinger timestats. */
object Fps {
    fun parse(dump: String, pkg: String): Double? = dump.split("layerName = ")
        .drop(1)
        .filter { it.substringBefore('\n').contains(pkg) }
        .mapNotNull { block ->
            val frames = Regex("totalFrames = (\\d+)").find(block)?.groupValues?.get(1)?.toLongOrNull()
            val fps = Regex("averageFPS = ([0-9.]+)").find(block)?.groupValues?.get(1)?.toDoubleOrNull()
            if (frames != null && frames > 0 && fps != null) frames to fps else null
        }
        .maxByOrNull { it.first }?.second
}
