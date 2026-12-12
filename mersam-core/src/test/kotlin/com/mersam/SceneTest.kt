package com.mersam

import com.mersam.art.*
import org.junit.Test

class SceneTest {
    @Test fun all_backgrounds_render() {
        val r = FrameRenderer(1280, 720)
        for (b in Backgrounds.ALL) {
            val shot = Shot("s", b.ar, b.id, roles = listOf(Role("adomi", 0.35f, yaw = -25f), Role("makari", 0.62f, yaw = 25f, pose = "think")))
            AwtInk.save(r.render(shot, 0.5f).picture, "bg_${b.id}")
        }
    }

    @Test fun talk_and_walk_shot() {
        val r = FrameRenderer(1280, 720)
        val shot = Shot("s1", "الطريق", "street", roles = listOf(Role("adomi", 0.2f, 0.6f, yaw = -70f, motion = "run", expr = Expr.SCARED), Role("makari", 0.75f, yaw = 30f, motion = "talk")),
            lines = listOf(Line("makari", "أدومي! تأخرت عالمدرسة مرة ثانية!", 0f, 3f)), camera = Camera(1f, 1.2f, 0.3f, 0.5f), seconds = 3f)
        for (t in listOf(0.2f, 1.5f, 2.8f)) AwtInk.save(r.render(shot, t).picture, "shot_walk_${(t * 10).toInt()}")
        val night = Shot("n", "ليل", "bedroom", TimeOfDay.NIGHT, roles = listOf(Role("adomi", 0.32f, pose = "sleep", expr = Expr.SLEEP, ground = "bed")))
        AwtInk.save(r.render(night, 1f).picture, "shot_bed_night")
        AwtInk.save(FrameRenderer(1280, 720, Level.ROUGH).render(shot, 1f).picture, "shot_rough")
    }
}
