package model

import kotlin.test.Test
import kotlin.test.assertEquals

class DeveloperOptionTest {
    @Test
    fun `simple options write one setting`() {
        assertEquals(listOf("settings put system show_touches 1"), DeveloperOption.SHOW_TAPS.commands(true))
        assertEquals(listOf("settings put system pointer_location 0"), DeveloperOption.POINTER_LOCATION.commands(false))
        assertEquals(
            listOf("settings put global always_finish_activities 1"),
            DeveloperOption.DONT_KEEP_ACTIVITIES.commands(true)
        )
    }

    @Test
    fun `debug property options also refresh running apps`() {
        assertEquals(
            listOf("setprop debug.layout true", "service call activity 1599295570"),
            DeveloperOption.LAYOUT_BOUNDS.commands(true)
        )
        assertEquals(
            listOf("setprop debug.hwui.overdraw false", "service call activity 1599295570"),
            DeveloperOption.GPU_OVERDRAW.commands(false)
        )
    }

    @Test
    fun `animation scale sets all three scales`() {
        assertEquals(
            listOf(
                "settings put global window_animation_scale 0.5",
                "settings put global transition_animation_scale 0.5",
                "settings put global animator_duration_scale 0.5",
            ),
            AnimationScale.commands("0.5")
        )
        assertEquals("Off", AnimationScale.label("0"))
        assertEquals("2x", AnimationScale.label("2"))
    }
}
