package com.myspace.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FpsTest {
    private val dump = "totalFrames = 900\n" +
        "layerName = SurfaceView[com.game/com.game.Main]#1\ntotalFrames = 120\naverageFPS = 59.8\n" +
        "layerName = com.game/com.game.Main#0\ntotalFrames = 3\naverageFPS = 2.0\n" +
        "layerName = StatusBar#0\ntotalFrames = 500\naverageFPS = 90.0\n"

    @Test fun picksBusiestGameLayer() = assertEquals(59.8, Fps.parse(dump, "com.game")!!, 0.01)

    @Test fun missingGameGivesNull() = assertNull(Fps.parse(dump, "com.other"))
}
