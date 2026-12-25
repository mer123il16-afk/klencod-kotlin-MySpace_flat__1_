package com.myspace.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenTest {
    private val phone = Size(1080, 2400)

    @Test fun fourByThree() = assertEquals(Size(1080, 1440), Screen.preset(phone, 4.0 / 3))

    @Test fun threeByTwo() = assertEquals(Size(1080, 1620), Screen.preset(phone, 1.5))

    @Test fun landscapeTabletKeepsOrientation() =
        assertEquals(Size(1600, 1200), Screen.preset(Size(1920, 1200), 4.0 / 3))

    @Test fun customStaysInsideLimits() {
        assertEquals(Size(648, 1200), Screen.custom(phone, 1, 1))
        assertEquals(Size(1080, 2400), Screen.custom(phone, 500, 500))
    }

    @Test fun scaleKeepsShape() {
        assertEquals(Size(810, 1800), Screen.scale(phone, 75))
        assertEquals(Size(648, 1440), Screen.scale(phone, 10))
    }

    @Test fun densityIsClamped() {
        assertEquals(280, Screen.density(400, 10))
        assertEquals(520, Screen.density(400, 900))
    }

    @Test fun parsesWmOutput() {
        val out = "Physical size: 1080x2400\nOverride size: 1080x1440"
        assertEquals(phone, Screen.parseSize(out, "Physical"))
        assertEquals(Size(1080, 1440), Screen.parseSize(out, "Override"))
        assertNull(Screen.parseSize("Physical size: 1080x2400", "Override"))
        assertEquals(400, Screen.parseDensity("Physical density: 400", "Physical"))
    }
}
