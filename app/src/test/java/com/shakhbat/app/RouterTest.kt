package com.shakhbat.app

import org.junit.Assert.assertEquals
import org.junit.Test

class RouterTest {
    private fun r(t: String) = Router.route(t, false, "studio")

    @Test fun drawing_requests_go_to_the_artist() {
        for (t in listOf("هلا شخبط، أريد بطريق كيوت لابس نظارة شمسية ووشاح أحمر", "ابدأ", "كبّر عيونه وخلي فمه مفتوح",
                "ارسم قطة نايمة", "سويلي ولد بشعر مجعد", "قنفذ يضحك على غيمة", "ممكن كلب صغير؟"))
            assertEquals(t, Router.Route.ARTIST, r(t))
    }

    @Test fun small_talk_goes_to_the_fast_agent() {
        for (t in listOf("هلو", "شلونك شخبط", "شكراً هواية", "شنو أحسن لون لسما الغروب؟", "منو انت"))
            assertEquals(t, Router.Route.CHAT, r(t))
    }

    @Test fun images_and_animation_always_go_to_the_artist() {
        assertEquals(Router.Route.ARTIST, Router.route("هلو", true, "studio"))
        assertEquals(Router.Route.ARTIST, Router.route("هلو", false, "harrikha"))
    }
}
