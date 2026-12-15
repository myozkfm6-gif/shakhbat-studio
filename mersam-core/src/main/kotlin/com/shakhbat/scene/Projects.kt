package com.shakhbat.scene

import com.shakhbat.rig.Mascots

/**
 * عشرين مشروع جاهز يجي ويا الاستوديو. كلها مشاهد بالعظام (مو فيديو جاهز) وتتعدّل:
 * المكان، الوقت، الطقس، الشخصيات وحركاتها، والأصوات.
 */
object Projects {
    private const val RED = 0xFFE8504A.toInt()
    private const val BLUE = 0xFF3D8BE8.toInt()
    private const val YELLOW = 0xFFFFC928.toInt()
    private const val PURPLE = 0xFF8E5BD6.toInt()

    val ALL: List<SceneProject> by lazy { listOf(
        streetWalk(), sunMoon(), cafeDrink(), rainWalk(), parkMorning(), nightGhost(), jumpRace(), marketDay(), beachDay(), schoolLate(),
        danceParty(), storm(), parade(), noomiSleep(), waheedHello(), fasfoorRush(), qunfudSearch(), sunriseStreet(), cloudCryLaugh(), parkBall(),
    ) }

    /** شارع طويل بي عمارات ومحلات ولوحات وعيادة أطباء، بندق ولوز يتمشون (دقيقة). */
    fun streetWalk() = SceneB("street_walk", "تمشاية بالشارع", "بندق ولوز يتمشون بشارع طويل بي عمارات ومحلات ولوحات وعيادة أطباء.", "street", 9000f, 60f).apply {
        camera = "follow:bunduq,luz"
        bed("city", 0f, 60f); bed("birds", 0f, 60f); sounds += "footsteps"
        val b = actor("bunduq", "bunduq", 300f, 0.34f); val l = actor("luz", "luz", 180f, 0.33f)
        b.walk(2200f, 145f).wave(2).walk(2300f).idle(0.5f).look(1, 0.6f).walk(4600f, 145f).nod(2).walk(6800f, 145f).expr("laugh").walk(8400f, 145f).face(-1).wave(3).idle(2f)
        l.walk(2060f, 145f).expr("smile").idle(0.8f).walk(4460f, 145f).talk(2f).idle(0.4f).walk(6660f, 145f).walk(8260f, 145f).face(1).wave(3).idle(2f)
        hit(58.5f, "chime")
    }.build()

    /** شمس نعسانة تغيب بعد 5 ثواني، يطلع القمر فرحان ويصير ليل (20 ثانية). */
    fun sunMoon() = SceneB("sun_moon", "الشمس النعسانة والقمر", "شمس نعسانة تتثاوب وتغيب بعد 5 ثواني، ويطلع قمر سعيد ومبتسم ونشيط، ويصير ليل.", "hills", 1280f, 20f).apply {
        sky = mutableListOf(SkyKey(0f, "sunset"), SkyKey(4.5f, "sunset"), SkyKey(6.5f, "night"))
        bed("birds", 0f, 5f); bed("crickets", 6f, 20f); bed("music_calm", 0f, 20f); hit(5.2f, "whistle_down"); hit(7.2f, "chime"); hit(8.3f, "sparkle")
        val sun = actor("sun", "shamsa", 640f, 0.3f, view = "front", sky = true, y = 330f)
        sun.expr("sleepy").idle(2f).stretch(0.9f).expr("sleep").idle(1.6f).move(640f, 120f, 1.6f).hide(0.4f)
        val moon = actor("moon", "qamar", 760f, 0.26f, view = "front", sky = true, y = 420f)
        moon.hide(0.01f).at(6.6f).appear(0.5f).expr("laugh").bounce(3).move(640f, 400f, 2f).expr("smile").bounce(2).idle(1f).stretch(0.8f).bounce(2)
        val z = item("zzz", BLUE, 22f); z.key(2.8f, 720f, 400f); z.hideAt(5f)
    }.build()

    /** بندق ولوز گاعدين يشربون بمقهى بالشارع. */
    fun cafeDrink() = SceneB("cafe_drink", "شاي بالمقهى", "بندق ولوز گاعدين بمقهى بالشارع يشربون ويسولفون.", "cafe", 1600f, 30f).apply {
        camera = "fixed:120"
        bed("cafe", 0f, 30f); bed("city", 0f, 30f)
        val b = actor("bunduq", "bunduq", 760f, 0.32f, props = listOf("cup")); val l = actor("luz", "luz", 1010f, 0.31f, facing = -1, props = listOf("cup"), propColor = BLUE)
        item("chair", size = 110f, front = false).key(0f, 740f); item("chair", size = 110f, front = false).key(0f, 1030f)
        b.wait(0.5f).sit().drink(2).wait(1f).talk(2f).wait(5.5f).expr("laugh").wait(2f).drink(2).wait(6f).nod(2).wait(3f).talk(1.5f).wait(3f)
        l.wait(0.7f).sit().wait(2f).drink(2).wait(1f).talk(2f).wait(4f).expr("laugh").wait(4f).drink(2).wait(6f).expr("smile")
        hit(9.5f, "slurp"); hit(21f, "slurp"); hit(12f, "chime")
    }.build()

    /** بندق ولوز يمشون بمطر قوي بالشماسي، وغيوم بيضة فرحانة فوگهم. */
    fun rainWalk() = SceneB("rain_walk", "تمشاية بالمطر", "بندق ولوز يتمشون بنص مطر قوي بشمسياتهم، والغيوم البيضة فوگهم فرحانة وتمطر.", "street", 4200f, 40f).apply {
        camera = "follow:bunduq,luz"; weather = "heavy_rain"; sky = mutableListOf(SkyKey(0f, "dawn"))
        bed("heavy_rain", 0f, 40f); sounds += "footsteps"; hit(9f, "thunder"); hit(27f, "thunder")
        val b = actor("bunduq", "bunduq", 300f, 0.33f, props = listOf("umbrella"), propColor = RED)
        val l = actor("luz", "luz", 160f, 0.32f, props = listOf("umbrella"), propColor = BLUE)
        b.walk(1600f, 130f).look(1, 0.8f).expr("smile").idle(1f).walk(3000f, 130f).jump(1, 3120f).walk(3900f, 130f).wave(2).idle(2f)
        l.walk(1460f, 130f).idle(1.2f).walk(2860f, 130f).expr("laugh").walk(3760f, 130f).idle(2f)
        for ((i, cx) in listOf(500f, 1500f, 2500f, 3500f).withIndex()) {
            val c = actor("cloud$i", "ghayma", cx, 0.2f, view = "front", sky = true, y = 470f)
            c.expr(if (i % 2 == 0) "laugh" else "smile").wait(3f + i).bounce(2).move(cx + 300f, 480f, 14f).bounce(2).move(cx + 450f, 470f, 10f)
        }
        hit(20f, "splash")
    }.build()

    fun parkMorning() = SceneB("park_morning", "صباح الحديقة", "الشمس تطلع والعصافير تزقزق، وبندق يركض ويلوح للوز.", "park", 2600f, 30f).apply {
        camera = "follow:bunduq"; sky = mutableListOf(SkyKey(0f, "dawn"), SkyKey(6f, "day"))
        bed("birds", 0f, 30f); bed("park", 0f, 30f); bed("music_happy", 3f, 30f); sounds += "footsteps"
        val sun = actor("sun", "shamsa", 900f, 0.22f, view = "front", sky = true, y = 80f)
        sun.expr("sleepy").move(900f, 430f, 5f).expr("laugh").bounce(3).idle(20f)
        val b = actor("bunduq", "bunduq", 200f, 0.32f)
        b.wait(3f).stretch(1f).walk(900f).jump(2, 1300f).run(2000f).face(1).wave(3).idle(2f).walk(2300f)
        val l = actor("luz", "luz", 2350f, 0.31f, facing = -1)
        l.wait(14f).wave(3).bounce(2).idle(3f).expr("laugh")
    }.build()

    fun nightGhost() = SceneB("night_ghost", "شبحون بالليل", "شبحون يطلع بالليل، يحاول يخوّف قنفذ، بس هو الي يخاف.", "hills", 1600f, 30f).apply {
        sky = mutableListOf(SkyKey(0f, "night")); camera = "fixed:150"
        bed("night", 0f, 30f); bed("music_sneaky", 0f, 18f)
        val g = actor("ghost", "shabhoon", 300f, 0.3f); val q = actor("qunfud", "qunfud", 1050f, 0.25f, facing = -1)
        g.hide(0.01f).wait(1.5f).appear(0.6f).sneak(800f).stretch(1f).expr("angry").bounce(2)
        q.at(g.t - 0.3f).look(-1).expr("surprise").idle(1.4f).jump(1).expr("laugh")
        hit(q.t - 0.6f, "boing")
        g.at(q.t).expr("fear").tremble(1.2f).run(200f).hide(0.3f)
        hit(g.t - 1.6f, "whistle_up")
        q.at(g.t).bounce(3).idle(3f)
        sync(g, q)
    }.build()

    fun jumpRace() = SceneB("jump_race", "سباق النط", "قنفذ وبرق يتسابقون نط فوگ التلال، وليمون يحكم.", "hills", 4200f, 40f).apply {
        camera = "follow:qunfud,barq"; bed("music_chase", 2f, 36f); bed("wind", 0f, 40f)
        val ref = actor("ref", "laymoon", 380f, 0.28f)
        ref.wave(3).idle(1.5f).bounce(1)
        hit(1.6f, "ding"); hit(2.6f, "ding"); hit(3.6f, "bell")
        val q = actor("qunfud", "qunfud", 500f, 0.24f); val br = actor("barq", "barq", 600f, 0.28f)
        q.at(3.6f); br.at(3.6f)
        for (k in 0 until 8) { q.jump(1, q.x + 380f); br.jump(1, br.x + 360f + (k % 3) * 20f) }
        q.slip(1f).expr("sad"); br.jump(2, br.x + 760f).bounce(3).expr("laugh")
        q.run(br.x - 150f).expr("laugh").bounce(2)
        sync(q, br); hit(br.t - 2f, "tada")
    }.build()

    fun marketDay() = SceneB("market_day", "يوم السوق", "بندق ولوز يتجولون بالسوق بين البسطات والمحلات.", "market", 6000f, 60f).apply {
        camera = "follow:bunduq,luz"; bed("market", 0f, 60f); bed("music_happy", 0f, 60f); sounds += "footsteps"
        val b = actor("bunduq", "bunduq", 250f, 0.32f); val l = actor("luz", "luz", 120f, 0.31f)
        b.walk(1500f).look(-1, 0.4f).idle(2f).nod(2).walk(3000f).expr("surprise").idle(1.5f).talk(2f).walk(4500f).idle(2f).walk(5600f).wave(3).idle(3f)
        l.walk(1360f).idle(2.5f).talk(2f).walk(2860f).idle(3f).expr("laugh").walk(4360f).idle(2f).walk(5460f).idle(3f)
        val ap = item("apple", size = 26f); ap.key(16f, 1600f, 130f); ap.key(17f, 1550f, 0f, ease = "fall"); ap.key(18f, 1520f, 0f, rot = 120f); ap.hideAt(24f)
        hit(17f, "bonk")
    }.build()

    fun beachDay() = SceneB("beach_day", "يوم الساحل", "لوز وبندق يلعبون كرة على الساحل ويا صوت الموج.", "beach", 2400f, 45f).apply {
        camera = "pan:0:1100"; bed("waves", 0f, 45f); bed("wind", 0f, 45f); bed("music_happy", 0f, 45f)
        val b = actor("bunduq", "bunduq", 400f, 0.32f); val l = actor("luz", "luz", 900f, 0.31f, facing = -1)
        val ball = item("ball", RED, 46f)
        var t = 1f; var from = 460f; var to = 860f
        repeat(6) { k -> ball.key(t, from, 120f); ball.key(t + 1.3f, to, 120f, ease = "jump"); hit(t, "boing"); t += 1.6f; val tmp = from; from = to; to = tmp; if (k == 5) Unit }
        ball.key(t + 0.5f, 1500f, 0f, ease = "fall"); ball.key(t + 3f, 2100f, 0f, rot = 720f)
        b.bounce(4).idle(2f).bounce(4).at(t).expr("surprise").run(1700f).run(2000f).jump(1).wave(3).expr("laugh").idle(3f)
        l.bounce(4).idle(2f).bounce(4).at(t + 1f).walk(1500f).expr("laugh").bounce(3).idle(3f)
        hit(t + 0.6f, "splash")
    }.build()

    fun schoolLate() = SceneB("school_late", "تأخرنا عالمدرسة", "الجرس دگ، وبندق يركض يلحگ، يزلگ ويگوم ويوصل.", "school", 2400f, 30f).apply {
        camera = "follow:bunduq"; sky = mutableListOf(SkyKey(0f, "dawn"), SkyKey(5f, "day"))
        bed("birds", 0f, 30f); bed("music_chase", 1.5f, 22f); hit(1f, "bell")
        val b = actor("bunduq", "bunduq", 150f, 0.32f)
        b.expr("surprise").idle(1.2f).run(1000f).slip(1f).expr("sad").run(1900f).idle(1f).expr("laugh").bounce(2).wave(3).idle(3f)
        val ban = item("banana", size = 40f); ban.key(0f, 1000f); ban.key(b.t - 8f, 1000f); ban.hideAt(b.t - 4f)
        val l = actor("luz", "luz", 2050f, 0.31f, facing = -1)
        l.at(14f).wave(3).bounce(2).idle(5f).expr("laugh")
        hit(26f, "bell")
    }.build()

    fun danceParty() = SceneB("dance_party", "حفلة رقص", "خوخة وزرياب وبنفسج ونجمة يرقصون بالغرفة.", "room", 1280f, 40f).apply {
        bed("music_happy", 0f, 40f); hit(39f, "tada"); hit(38f, "claps")
        val cast = listOf("khoukha" to 260f, "ziryab" to 520f, "banafsaj" to 780f, "nijma" to 1030f)
        for ((i, p) in cast.withIndex()) {
            val a = actor(p.first, p.first, p.second, 0.28f, facing = if (i % 2 == 0) 1 else -1)
            a.wait(i * 0.3f)
            repeat(4) { a.bounce(4).spin(1, 0.6f).expr(if (it % 2 == 0) "laugh" else "smile").bounce(2).jump(1).wave(2).idle(0.6f) }
        }
        for (k in 0 until 6) { val n = item("note", PURPLE, 26f); n.key(2f + k * 6f, 300f + k * 140f, 200f); n.key(5f + k * 6f, 340f + k * 140f, 380f, scale = 1.3f); n.hideAt(5.1f + k * 6f) }
    }.build()

    fun storm() = SceneB("storm", "العاصفة", "عاصفة ورعد؛ غيوم يزعل ويبچي، والكل يرتجف، وبعدين تطلع الشمس.", "hills", 1600f, 30f).apply {
        weather = "heavy_rain"; sky = mutableListOf(SkyKey(0f, "dawn"))
        bed("heavy_rain", 0f, 30f); bed("wind", 0f, 30f); hit(4f, "thunder"); hit(12f, "thunder"); hit(20f, "thunder")
        val c = actor("cloud", "ghaym", 640f, 0.24f, view = "front", sky = true, y = 440f); c.expr("sad").shiver(3f).idle(8f).expr("angry").bounce(3).idle(8f).expr("smile")
        val k = actor("kubba", "kubba", 400f, 0.3f); k.tremble(3f).idle(1f).tremble(3f).run(200f).tremble(3f).idle(10f)
        val t = actor("tamata", "tamata", 900f, 0.27f, facing = -1); t.expr("angry").idle(4f).bounce(3).expr("sad").tremble(3f).idle(10f)
    }.build()

    /** استعراض كل الشخصيات العشرين (3 دقائق). */
    fun parade() = SceneB("parade", "استعراض الشخصيات", "كل شخصيات الاستوديو العشرين يمرّون واحد ورا الثاني بالشارع ويلوّحون.", "street", 9600f, 180f).apply {
        camera = "pan:0:8320"; bed("music_happy", 0f, 180f); bed("city", 0f, 180f); hit(176f, "tada"); hit(177f, "claps")
        for ((i, m) in Mascots.ALL.withIndex()) {
            val x0 = 200f + i * 460f
            val a = actor(m.id, m.id, x0, 0.27f)
            a.wait(i * 0.4f)
            var guard = 0
            while (a.t < 170f && guard++ < 30) { a.walk(a.x + 140f, 70f).wave(2).bounce(2).expr(if (guard % 2 == 0) "laugh" else "smile").idle(1.5f) }
        }
    }.build()

    fun noomiSleep() = SceneB("noomi_sleep", "نومي النعسانة", "نومي تغفى بالغرفة وتشخر، والليل يجي.", "room", 1280f, 20f).apply {
        sky = mutableListOf(SkyKey(0f, "sunset"), SkyKey(6f, "night"))
        bed("snore", 4f, 20f); bed("crickets", 6f, 20f); bed("music_calm", 0f, 20f)
        val n = actor("noomi", "noomi", 640f, 0.32f)
        n.expr("sleepy").stretch(1f).idle(1f).sit().expr("sleep").idle(16f)
        val z = item("zzz", BLUE, 26f); z.key(4f, 700f, 240f); z.hideAt(20f)
    }.build()

    fun waheedHello() = SceneB("waheed_hello", "وحيد يسلم", "وحيد يطلع ويلوح ويهز راسه ويضحك.", "hills", 1280f, 20f).apply {
        bed("wind", 0f, 20f); bed("music_happy", 0f, 20f)
        val w = actor("waheed", "waheed", 200f, 0.34f)
        w.walk(640f).wave(3).idle(2f).nod(2).expr("laugh").bounce(3).idle(1f).wave(2).idle(2f).jump(1).idle(2f)
    }.build()

    fun fasfoorRush() = SceneB("fasfoor_rush", "فسفور المستعجل", "فسفور دايماً مستعجل، يركض ويرجع لأنه نسى شي.", "street", 4000f, 25f).apply {
        camera = "follow:fasfoor"; bed("city", 0f, 25f); bed("music_chase", 0f, 25f)
        val f = actor("fasfoor", "fasfoor", 200f, 0.3f)
        f.run(2600f).expr("surprise").idle(0.8f).run(800f).idle(0.6f).nod(1).run(3600f).expr("laugh").bounce(3)
        dust(2600f, 6.2f); hit(6.3f, "squeak"); hit(f.t - 1.2f, "ding")
    }.build()

    fun qunfudSearch() = SceneB("qunfud_search", "قنفذ يدوّر", "قنفذ يدوّر بالحديقة على تفاحة ويلگاها بالأخير.", "park", 2400f, 30f).apply {
        camera = "follow:qunfud"; bed("birds", 0f, 30f); bed("music_sneaky", 0f, 24f)
        val q = actor("qunfud", "qunfud", 200f, 0.25f)
        q.sneak(600f).look(1, -0.6f).idle(1.5f).sneak(1000f).look(-1, -0.6f).idle(1.5f).no(2).sneak(1600f).expr("surprise").idle(0.5f).jump(1).expr("laugh").bounce(3)
        val ap = item("apple", size = 30f); ap.key(0f, 1680f)
        hit(q.t - 2f, "sparkle"); hit(q.t - 1f, "tada")
    }.build()

    fun sunriseStreet() = SceneB("sunrise_street", "شروق على الشارع", "الشمس تطلع على الشارع والضوايات تنطفي والمدينة تصحى.", "street", 2600f, 25f).apply {
        camera = "pan:0:1300"; sky = mutableListOf(SkyKey(0f, "night"), SkyKey(5f, "dawn"), SkyKey(13f, "day"))
        bed("crickets", 0f, 7f); bed("birds", 6f, 25f); bed("city", 10f, 25f); hit(6f, "chime")
        val s = actor("sun", "shamsa", 1100f, 0.22f, view = "front", sky = true, y = 40f)
        s.expr("sleepy").at(4f).move(1500f, 420f, 8f).expr("laugh").bounce(3)
        val b = actor("bunduq", "bunduq", 1300f, 0.3f); b.at(14f).stretch(1f).wave(3).walk(1900f)
    }.build()

    fun cloudCryLaugh() = SceneB("cloud_cry_laugh", "الغيمة الي تبچي وتضحك", "غيمة حزينة تبچي مطر، وليمون يضحكها، فتضحك وتطلع الشمس.", "hills", 1280f, 25f).apply {
        sky = mutableListOf(SkyKey(0f, "dawn"), SkyKey(12f, "day")); bed("rain", 0f, 12f); bed("birds", 12f, 25f); bed("music_calm", 12f, 25f)
        val c = actor("cloud", "ghayma", 640f, 0.24f, view = "front", sky = true, y = 420f)
        c.expr("sad").shiver(2f).idle(8f).expr("laugh").bounce(4).idle(6f)
        for (k in 0 until 24) { val d = item("drop", BLUE, 16f); val t0 = k * 0.45f; val x = 560f + (k * 37 % 160); d.key(t0, x, 400f); d.key(t0 + 0.8f, x, 0f, ease = "fall"); d.hideAt(t0 + 0.81f) }
        val l = actor("laymoon", "laymoon", 300f, 0.28f); l.wait(4f).walk(560f).look(1, 0.8f).bounce(3).spin(1, 0.6f).wave(3).expr("laugh").idle(4f)
        hit(10.5f, "boing"); hit(12f, "tada")
    }.build()

    fun parkBall() = SceneB("park_ball", "كرة بالحديقة", "بندق ولوز يتبادلون الكرة بالحديقة، والكرة تطير وتضرب راس بندق.", "park", 1600f, 35f).apply {
        bed("park", 0f, 35f); bed("birds", 0f, 35f); bed("music_happy", 0f, 35f)
        val b = actor("bunduq", "bunduq", 450f, 0.32f); val l = actor("luz", "luz", 1000f, 0.31f, facing = -1)
        val ball = item("ball", YELLOW, 44f)
        var t = 1f
        repeat(5) { k -> val (f, to) = if (k % 2 == 0) 500f to 950f else 950f to 500f; ball.key(t, f, 110f); ball.key(t + 1.4f, to, 110f, ease = "jump"); hit(t, "boing"); t += 1.8f }
        ball.key(t, 500f, 110f); ball.key(t + 0.6f, 480f, 300f, ease = "rise"); ball.key(t + 1.4f, 470f, 230f, ease = "fall"); ball.key(t + 2.2f, 300f, 0f, ease = "fall"); ball.key(t + 3f, 220f, 0f, rot = -300f)
        b.bounce(4).idle(1f).bounce(4).at(t + 1.4f).flat(1f).expr("laugh").idle(3f)
        l.bounce(4).idle(1f).bounce(4).at(t + 1.6f).expr("laugh").bounce(4).idle(3f)
        hit(t + 1.4f, "bonk"); burst(470f, 230f, t + 1.4f)
    }.build()
}
