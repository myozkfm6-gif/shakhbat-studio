package com.shakhbat.scene

/**
 * خمسطعش حلقة صامتة (3 دقائق تقريباً) لشلة أغبياء: برق، وحيد، شبحون، ليمون، قنفذ، زرياب.
 * بكل حلقة يطبون بمشكلة بسبب غبائهم، تكبر المشكلة، ويطلعون منها بالصدفة.
 * بلا كتابة وبلا أسماء على الشاشة، والصوت مؤثرات كرتونية عالمية متناسقة ويا الحركة. كل الأفكار أصلية.
 */
object Episodes {
    const val SECONDS = 180f
    val CAST = listOf("barq", "waheed", "shabhoon", "laymoon", "qunfud", "ziryab")

    private val SIZE = mapOf("barq" to 0.27f, "waheed" to 0.33f, "shabhoon" to 0.29f, "laymoon" to 0.27f, "qunfud" to 0.23f, "ziryab" to 0.28f)

    /** محرك الحلقة: الشلة تمشي سوا، والشي الي يريدونه (أو المشكلة) يفلت منهم كل مرة. */
    class Ep(val s: SceneB, val cast: List<ActB>, val obj: ItemB, val objY: Float) {
        var gx = cast.maxOf { it.x }
        var ox = 0f
        val rng = Sets.Rng(s.id.hashCode().toLong())
        fun gather() = s.sync(*cast.toTypedArray())
        fun others(a: ActB) = cast.filter { it !== a }
        fun pick(k: Int) = cast[(k % cast.size + cast.size) % cast.size]

        /** الشي يفلت لمكان جديد بقفزة/تدحرج. */
        fun escape(t: Float, toX: Float, sound: String = "whistle_up", y: Float = objY) {
            val rolls = obj.kind in setOf("ball", "apple", "box", "cake", "gift", "paint", "fish", "spring")
            obj.key(t, ox, objY); obj.key(t + 1.1f, toX, y, rot = if (rolls) (toX - ox) * 0.6f else 0f, ease = if (rolls) "jump" else "smooth"); s.hit(t, sound); ox = toX
        }
        /** الكل يلحگ (مشي أو ركض) ويوقفون ورا بعض. */
        fun follow(toX: Float, run: Boolean = false) {
            gather()
            for ((i, a) in cast.withIndex()) { val tx = toX - i * 115f; if (run) a.run(tx) else a.walk(tx); if (run) s.dust(a.x - 40f, a.t - 0.3f) }
            if (run) s.hit(cast[0].t - 0.4f, "scramble")
            gx = toX; gather()
        }
        fun laugh(except: ActB? = null, d: Float = 1.6f) { val t = gather(); for (a in cast) if (a !== except) { a.at(t).expr("laugh").bounce(2) }; s.hit(t + 0.2f, "claps") ; gather() }
        fun confused(a: ActB) { val t = a.t; a.expr("surprise").look(if (rng.f() < 0.5f) 1 else -1, 0.3f).idle(1.2f); s.item("bulb", 0, 26f).apply { key(t + 0.6f, a.x, a.h * 1.05f) ; hideAt(t + 1.6f) }; s.hit(t + 0.6f, "ding") }

        // ------------------------------------------------------------ الگاگات
        fun gagSlip(v: ActB) {
            val t0 = gather(); val bx = ox - 160f
            s.item("banana", size = 38f, front = false).apply { key(t0, bx); key(t0 + 1.2f + (bx - v.x) / 150f + 0.3f, bx); key(t0 + 2.4f + (bx - v.x) / 150f, bx + 260f, 0f, rot = 540f, ease = "linear"); hideAt(t0 + 6f) }
            v.walk(bx); val ts = v.t; v.slip(1.3f); s.stars(v, ts + 0.6f); v.dizzy(2f).idle(1.6f)
            for (o in others(v)) o.at(ts + 0.8f).expr("laugh").bounce(2)
            s.hit(ts + 1.8f, "badum"); gather()
        }
        fun gagBonk(a: ActB, b: ActB) {
            gather(); val mid = ox - 200f
            a.run(mid - 220f); b.run(mid + 220f); s.sync(a, b)
            a.face(1); b.face(-1); a.look(1); b.look(-1); a.idle(0.4f); b.idle(0.4f)
            a.run(mid - 40f, 500f); b.run(mid + 40f, 500f); val t = s.sync(a, b)
            s.hit(t, "bonk"); s.burst(mid, a.h * 0.75f, t); a.fall(1.4f); b.fall(1.4f); s.stars(a, t + 0.6f); s.stars(b, t + 0.6f)
            a.dizzy(2f).idle(1.5f); b.dizzy(2f).idle(1.5f); s.hit(t + 2.4f, "wahwah"); gather()
        }
        fun gagBucket(v: ActB) {
            val t0 = gather(); val x = ox - 120f
            val bk = s.item("bucket", 0xFF8C8C96.toInt(), 46f); bk.key(t0, x, 330f)
            val lad = s.item("ladder", size = 40f, front = false); lad.key(t0, x + 70f)
            v.walk(x); val t = v.t; v.look(1, 0.9f).idle(0.6f)
            bk.key(t + 0.6f, x, 330f); bk.key(t + 1.0f, x, v.h * 0.85f, rot = 180f, ease = "fall"); bk.hideAt(t + 1.05f)
            s.hit(t + 0.5f, "whistle_down"); s.hit(t + 1.0f, "splash")
            for (k in 0 until 6) s.item("drop", 0xFF7FC6EE.toInt(), 16f).apply { val dx = (k - 2.5f) * 40f; key(t + 1f, x, v.h * 0.8f); key(t + 1.6f, x + dx * 2.5f, 0f, ease = "jump"); hideAt(t + 1.7f) }
            s.item("puddle", size = 70f, front = false).apply { key(t + 1.2f, x); hideAt(t + 25f) }
            v.at(t + 1f).flat(0.8f).shiver(2f).tremble(1.4f).expr("sad")
            for (o in others(v)) o.at(t + 1.3f).expr("laugh").bounce(2)
            lad.hideAt(t + 25f); gather()
            // اللي ضحك يزلگ بالبركة
            val w = others(v).first(); w.walk(x); val ts = w.t; w.slip(1f); s.hit(ts + 0.3f, "splash"); v.at(ts + 0.5f).expr("laugh").bounce(2); gather()
        }
        fun gagPie(a: ActB, b: ActB) {
            val t0 = gather()
            val pie = s.item("pie", size = 40f); pie.key(t0, a.x + 30f, a.h * 0.5f); pie.key(t0 + 0.7f, b.x, b.h * 0.65f, rot = 360f, ease = "jump"); pie.hideAt(t0 + 0.72f)
            s.hit(t0, "whoosh"); s.hit(t0 + 0.7f, "splat"); a.idle(0.3f).bounce(1)
            s.item("cloud_puff", size = 34f).apply { key(t0 + 0.7f, b.x, b.h * 0.55f); hideAt(t0 + 4.5f) }
            b.at(t0 + 0.7f).tremble(0.8f).expr("angry").idle(1f)
            // يرد الرمية... وتصيب واحد ثالث
            val c = cast.firstOrNull { it !== a && it !== b } ?: a
            val t1 = b.t; a.at(t1).expr("fear").idle(0.2f).jump(1)
            val p2 = s.item("pie", size = 40f); p2.key(t1, b.x, b.h * 0.5f); p2.key(t1 + 0.8f, c.x, c.h * 0.65f, rot = -360f, ease = "jump"); p2.hideAt(t1 + 0.82f)
            s.hit(t1, "whoosh"); s.hit(t1 + 0.8f, "splat"); s.item("cloud_puff", size = 34f).apply { key(t1 + 0.8f, c.x, c.h * 0.55f); hideAt(t1 + 4.5f) }
            c.at(t1 + 0.8f).flat(0.9f).expr("surprise"); s.hit(t1 + 2.2f, "badum"); gather()
        }
        fun gagSpring(v: ActB) {
            val t0 = gather(); val x = ox - 150f
            val sp = s.item("spring", size = 36f, front = false); sp.key(t0, x)
            v.walk(x); val t = v.t; s.hit(t, "boing")
            v.fly(x + 60f, 430f, 0.7f).expr("fear").tremble(0.6f).look(-1, -0.8f).idle(0.3f); s.hit(t + 0.1f, "whistle_up")
            val td = v.t; v.fly(x + 160f, 0f, 0.6f).flat(1.1f); s.hit(td, "whistle_down"); s.hit(td + 0.6f, "thud"); s.dust(x + 160f, td + 0.6f)
            for (o in others(v)) o.at(t + 0.4f).look(1, 0.9f).expr("surprise")
            sp.hideAt(td + 8f)
            // الثاني يجرب حتى «يتعلم»... ونفس النتيجة
            val w = others(v).last(); w.walk(x); val t2 = w.t; s.hit(t2, "boing"); w.fly(x - 80f, 380f, 0.7f).spin(1, 0.5f).fly(x - 200f, 0f, 0.5f).fall(1f)
            s.hit(t2 + 0.1f, "whistle_up"); s.hit(t2 + 1.8f, "thud"); gather()
        }
        fun gagHole(v: ActB) {
            val t0 = gather(); val x = ox - 140f
            val hole = s.item("hole", size = 60f, front = true); hole.key(t0, x)
            v.walk(x); val t = v.t; v.hide(0.3f); s.hit(t, "whistle_down"); s.hit(t + 1.4f, "thud")
            for (o in others(v)) o.at(t + 0.4f).look(-1, -0.6f).expr("surprise").idle(1f)
            val q = others(v).first(); q.walk(x - 60f).look(1, -0.9f).idle(1.2f)
            val tu = q.t; v.at(tu).appear(0.3f).jump(1, x + 140f); s.hit(tu, "pop"); q.at(tu).flat(0.9f); s.hit(tu + 0.1f, "bonk"); s.stars(q, tu + 0.3f)
            hole.hideAt(tu + 6f); gather()
        }
        fun gagBox(hider: ActB, seeker: ActB) {
            val t0 = gather(); val x = ox - 200f
            val box = s.item("box", 0, hider.h * 1.05f); box.key(t0, x)
            hider.walk(x).look(-1).expr("smile").idle(0.4f)
            seeker.sneak(x - 260f).look(1).idle(1f).sneak(x - 60f).look(1, -0.3f).idle(1f)
            val tb = seeker.t; hider.at(tb).jump(1, x).expr("laugh"); s.hit(tb + 0.25f, "boing")
            seeker.at(tb + 0.3f).expr("fear").tremble(1f).run(x - 900f); s.hit(tb + 0.3f, "whistle_up")
            seeker.idle(0.5f).walk(x - 300f)
            hider.at(tb + 1.5f).bounce(2).expr("laugh"); s.hit(tb + 2f, "badum")
            box.key(seeker.t + 0.2f, x); box.hideAt(seeker.t + 1f); gather()
            follow(ox - 140f)
        }
        fun gagBalloon(v: ActB, color: Int) {
            val t0 = gather(); val x = v.x
            val b = s.item("balloon", color, 34f); b.key(t0, x + 20f, v.h * 0.6f)
            v.idle(0.6f).look(1, 0.9f).expr("smile")
            val t = v.t; v.move(x + 120f, 260f, 3f); b.key(t, x + 20f, v.h * 0.6f); b.key(t + 3f, x + 140f, 260f + v.h * 0.6f)
            v.tremble(1f); s.hit(t + 0.2f, "whistle_up")
            for (o in others(v)) o.at(t + 0.5f).look(1, 0.9f).expr("surprise").jump(1)
            val tp = v.t; b.key(tp, x + 140f, 260f + v.h * 0.6f); b.hideAt(tp + 0.02f); s.burst(x + 140f, 260f + v.h * 1.2f, tp); s.hit(tp, "pop")
            v.expr("fear").idle(0.3f).fly(x + 150f, 0f, 0.55f).flat(1.2f); s.hit(tp + 0.3f, "whistle_down"); s.hit(tp + 0.85f, "thud"); s.dust(x + 150f, tp + 0.85f); s.stars(v, tp + 1.2f)
            gather()
        }
        fun gagRock(v: ActB) {
            val t0 = gather(); val x = ox - 120f
            val r = s.item("rock", size = 46f, front = false); r.key(t0, x)
            v.walk(x - 30f).idle(0.2f); val t = v.t; s.hit(t, "bonk"); s.burst(x - 10f, 20f, t, size = 34f)
            v.expr("angry").tremble(0.5f).bounce(4).expr("sad"); s.hit(t + 0.6f, "wobble")
            r.key(v.t, x); r.key(v.t + 1f, x + 30f, 0f, rot = 30f)
            val w = others(v).first(); w.at(t + 0.4f).expr("laugh").bounce(2).walk(x - 30f).idle(0.2f); s.hit(w.t, "bonk"); w.tremble(0.5f).bounce(4).expr("sad")
            s.hit(w.t, "wahwah"); r.hideAt(w.t + 6f); gather()
        }
        fun gagSleep(sleeper: ActB, sneaker: ActB) {
            val t0 = gather()
            sleeper.expr("sleepy").stretch(0.8f).sit().expr("sleep")
            val z = s.item("zzz", 0xFF3D6FD6.toInt(), 22f); z.key(sleeper.t, sleeper.x + 30f, sleeper.h * 0.8f)
            s.bed("snore", sleeper.t, sleeper.t + 9f)
            sneaker.at(t0 + 1.5f).sneak(sleeper.x - 60f).look(1, -0.4f).idle(0.8f)
            val ts = maxOf(sneaker.t, sleeper.t + 3f); s.hit(ts, "squeak")
            sleeper.at(ts).idle(0.1f); z.hideAt(ts)
            sleeper.expr("surprise").jump(1).expr("angry").bounce(1); s.hit(ts + 0.2f, "boing")
            sneaker.at(ts).expr("fear").tremble(0.7f).run(sneaker.x - 500f); s.hit(ts + 0.8f, "whistle_up")
            sleeper.at(sneaker.t).run(sneaker.x + 100f).idle(0.2f); s.hit(sleeper.t, "bonk"); sneaker.at(sleeper.t).fall(1f)
            gather()
        }
        fun gagSpin(v: ActB) {
            gather(); val t = v.t; v.spin(4, 1.6f).dizzy(2.5f).idle(0.4f); s.hit(t, "whoosh"); s.stars(v, t + 1.6f)
            val ts = v.t; v.walk(v.x + 90f, 90f).fall(1f); s.hit(ts + 1f, "thud")
            for (o in others(v)) o.at(t + 1.7f).expr("laugh").spin(2, 1f).dizzy(2f).idle(1f)
            s.hit(t + 1.7f, "whoosh"); gather()
        }
        fun gagCrash(group: List<ActB>) {
            gather(); val x = ox - 100f
            for ((i, a) in group.withIndex()) { a.run(x - i * 30f, 520f) }
            val t = s.sync(*group.toTypedArray())
            s.hit(t, "crash"); s.hit(t + 0.1f, "kaboom"); s.burst(x, 120f, t, dur = 0.6f, size = 90f)
            s.item("dust", size = 70f).apply { key(t, x, 0f, scale = 0.5f); key(t + 1.2f, x, 20f, scale = 1.8f); hideAt(t + 1.25f) }
            for ((i, a) in group.withIndex()) { a.fall(1.6f + i * 0.2f); s.stars(a, t + 0.7f, 2.6f); a.dizzy(2.5f).idle(1f) }
            s.hit(t + 3.4f, "wahwah"); gather()
        }
        fun gagDance(until: Float, music: Boolean = true) {
            val t0 = gather(); if (music) s.bed("music_silly", t0, until)
            for ((i, a) in cast.withIndex()) { a.wait(i * 0.2f); var g = 0; while (a.t < until - 2.5f && g++ < 40) { a.bounce(3).spin(1, 0.5f).expr(if (g % 2 == 0) "laugh" else "smile").jump(1).wave(2).idle(0.3f) } }
            s.hit(until - 1.8f, "tada"); gather()
        }
    }

    private fun ep(id: String, title: String, desc: String, set: String, who: List<String>, obj: String, objColor: Int, objSize: Float, objY: Float = 0f,
                   length: Float = 9000f, sky: List<SkyKey> = listOf(SkyKey(0f, "day")), weather: String = "none", ambience: List<String> = listOf("wind"),
                   body: Ep.() -> Unit): SceneProject {
        val s = SceneB(id, title, desc, set, length, SECONDS)
        s.noText = true; s.sky = sky.toMutableList(); s.weather = weather; s.camera = "follow:" + who.joinToString(",")
        for (a in ambience) s.bed(a, 0f, SECONDS)
        val cast = who.mapIndexed { i, w -> s.actor(w, w, 300f - i * 115f, SIZE[w] ?: 0.27f) }
        val o = s.item(obj, objColor, objSize)
        val e = Ep(s, cast, o, objY)
        e.ox = 900f; o.key(0f, 900f, objY)
        e.body()
        return s.build()
    }

    /** نفس هيكل كل حلقة: يشوفون الشي ← يحاولون ← تتصاعد المصايب ← يطلعون منها بالصدفة ← نهاية مضحكة. */
    private fun Ep.story(gags: List<Ep.() -> Unit>, run: Boolean, finale: Ep.() -> Unit) {
        s.bed("music_happy", 0f, 9f)
        follow(ox - 200f); confused(cast[0]); for (a in cast.drop(1)) a.at(cast[0].t).look(1, 0.2f)
        gather()
        var k = 0
        while (gather() < 140f && k < 40) {
            escape(gather(), ox + 650f + rng.r(0f, 150f), if (k % 2 == 0) "whistle_up" else "boing")
            follow(ox - 200f, run || k % 3 == 1)
            gags[k % gags.size](this)
            k++
        }
        finale()
        gagDance(SECONDS)
    }

    val ALL: List<SceneProject> by lazy { listOf(
        ep("ep01_ball", "الكرة الهاربة", "كرة تتدحرج والشلة تلحگها؛ زلگات وتصادم وحفرة، وبالأخير الكرة ترجع وحدها وتطب على روسهم.", "park",
            listOf("barq", "waheed", "qunfud"), "ball", 0xFFE8504A.toInt(), 44f, ambience = listOf("park", "birds")) {
            story(listOf<Ep.() -> Unit>({ gagSlip(pick(1)) }, { gagBonk(pick(0), pick(2)) }, { gagHole(pick(2)) }, { gagSpring(pick(0)) }, { gagRock(pick(1)) }), run = true) {
                val t = gather(); for ((i, a) in cast.withIndex()) { obj.key(t + i * 0.7f, a.x, a.h * 1.1f, ease = "jump"); s.hit(t + i * 0.7f, "bonk"); a.at(t + i * 0.7f).flat(0.6f) }
                obj.key(t + 2.6f, cast.last().x - 300f, 0f, ease = "jump"); s.hit(t + 3f, "badum")
            }
        },
        ep("ep02_paint", "صبغ الحايط", "يريدون يصبغون حايط، والسطل والدرج يطيحون عليهم واحد ورا الثاني.", "street",
            listOf("waheed", "laymoon", "ziryab"), "paint", 0xFF3D8BE8.toInt(), 40f, ambience = listOf("city")) {
            story(listOf<Ep.() -> Unit>({ gagBucket(pick(0)) }, { gagSlip(pick(2)) }, { gagPie(pick(1), pick(0)) }, { gagSpring(pick(1)) }), run = false) {
                gagCrash(cast); s.item("cloud_puff", size = 50f).apply { key(gather(), cast[0].x, 120f); hideAt(gather() + 5f) }
            }
        },
        ep("ep03_cake", "الكعكة", "كعكة كبيرة لازم توصل سالمة… والشلة ما تعرف تمشي.", "room",
            listOf("ziryab", "qunfud", "barq", "shabhoon"), "cake", 0xFFF59AB8.toInt(), 46f, length = 1280f * 4, ambience = listOf("cafe")) {
            story(listOf<Ep.() -> Unit>({ gagPie(pick(0), pick(2)) }, { gagSlip(pick(1)) }, { gagSleep(pick(3), pick(2)) }, { gagBonk(pick(1), pick(3)) }), run = false) {
                val t = gather(); obj.key(t, ox, 0f); obj.key(t + 1.2f, cast[0].x, cast[0].h * 0.9f, ease = "jump"); s.hit(t + 1.2f, "splat"); cast[0].at(t + 1.2f).flat(1.2f); s.hit(t + 2.5f, "badum")
            }
        },
        ep("ep04_umbrella", "شمسية وحدة", "مطر قوي وشمسية وحدة للكل، والهوا يطيّرها كل شوي.", "street",
            listOf("barq", "laymoon", "shabhoon"), "umbrella", 0xFFE8504A.toInt(), 46f, objY = 200f, weather = "heavy_rain", sky = listOf(SkyKey(0f, "dawn")), ambience = listOf("heavy_rain", "wind")) {
            s.hit(20f, "thunder"); s.hit(80f, "thunder"); s.hit(130f, "thunder")
            story(listOf<Ep.() -> Unit>({ gagSlip(pick(1)) }, { gagBalloon(pick(2), 0xFFE8504A.toInt()) }, { gagBonk(pick(0), pick(1)) }, { gagSpin(pick(0)) }), run = true) {
                for (a in cast) a.shiver(3f); s.hit(gather(), "thunder"); val t = gather(); obj.key(t, ox, 200f); obj.key(t + 2f, cast[1].x, cast[1].h * 1.2f, ease = "fall")
                cast[1].at(t + 2f).expr("laugh").bounce(3)
            }
        },
        ep("ep05_beach", "يوم الساحل", "سمكة تقفز من البحر والشلة تحاول تلزمها.", "beach",
            listOf("qunfud", "waheed", "ziryab"), "fish", 0xFFFF8C42.toInt(), 40f, objY = 20f, ambience = listOf("waves", "wind")) {
            story(listOf<Ep.() -> Unit>({ gagBucket(pick(1)) }, { gagHole(pick(0)) }, { gagSlip(pick(2)) }, { gagSpring(pick(1)) }), run = true) {
                val t = gather(); s.hit(t, "splash"); for (a in cast) a.at(t).tremble(1f).shiver(2f); obj.key(t + 1f, ox + 400f, 300f, ease = "jump"); s.hit(t + 1f, "blub")
            }
        },
        ep("ep06_night", "مين الشبح؟", "بالليل الكل خايف من الشبح… والشبح نفسه أخوف واحد بيهم.", "hills",
            listOf("shabhoon", "barq", "qunfud", "laymoon"), "bulb", 0xFFFFE04D.toInt(), 30f, objY = 120f, sky = listOf(SkyKey(0f, "night")), ambience = listOf("night")) {
            s.bed("music_sneaky", 9f, 140f)
            story(listOf<Ep.() -> Unit>({ gagBox(pick(0), pick(1)) }, { gagBonk(pick(2), pick(3)) }, { gagHole(pick(1)) }, { gagSleep(pick(3), pick(0)) }), run = false) {
                val t = gather(); s.sky.add(SkyKey(t, "night")); s.sky.add(SkyKey(t + 3f, "dawn")); for (a in cast) a.at(t).expr("surprise").tremble(1f).expr("laugh")
                s.hit(t + 1f, "chime")
            }
        },
        ep("ep07_balloon", "البالون", "بالون أحمر يرفع واحد منهم للسما، والباقي يحاولون ينزلوه بطرق غبية.", "park",
            listOf("qunfud", "ziryab", "waheed"), "balloon", 0xFFE8504A.toInt(), 30f, ambience = listOf("park", "birds")) {
            story(listOf<Ep.() -> Unit>({ gagBalloon(pick(0), 0xFFE8504A.toInt()) }, { gagSpring(pick(1)) }, { gagBalloon(pick(2), 0xFF3D8BE8.toInt()) }, { gagBonk(pick(0), pick(1)) }, { gagRock(pick(2)) }), run = false) {
                gagCrash(cast)
            }
        },
        ep("ep08_apple", "التفاحة الأخيرة", "تفاحة وحدة بالسوق، وكلهم يريدوها، وكل واحد يوگع الثاني.", "market",
            listOf("laymoon", "barq", "waheed", "ziryab"), "apple", 0, 30f, ambience = listOf("market")) {
            story(listOf<Ep.() -> Unit>({ gagBonk(pick(0), pick(1)) }, { gagSlip(pick(2)) }, { gagPie(pick(3), pick(1)) }, { gagCrash(cast.take(3)) }, { gagSpin(pick(3)) }), run = true) {
                val t = gather(); obj.key(t, ox, 0f); obj.key(t + 1f, ox + 40f, 0f, scale = 0.3f); obj.hideAt(t + 1.4f); s.hit(t + 0.3f, "crunch"); s.hit(t + 1.6f, "gulp")
                val q = s.actor("qunfud", "qunfud", ox + 140f, 0.23f, facing = -1); q.at(t).expr("laugh").bounce(3); for (a in cast) a.at(t + 1.5f).expr("surprise"); s.hit(t + 2.5f, "badum")
            }
        },
        ep("ep09_kite", "الطيارة الورق", "طيارة ورق تفلت بالهوا، والشلة تلحگها فوگ التلال.", "hills",
            listOf("ziryab", "qunfud", "barq"), "kite", 0xFF8E5BD6.toInt(), 40f, objY = 260f, ambience = listOf("wind", "birds")) {
            story(listOf<Ep.() -> Unit>({ gagSpring(pick(0)) }, { gagHole(pick(1)) }, { gagBalloon(pick(2), 0xFFFFC928.toInt()) }, { gagSlip(pick(0)) }), run = true) {
                val t = gather(); obj.key(t, ox, 260f); obj.key(t + 2f, cast[2].x, cast[2].h, ease = "fall"); s.hit(t + 2f, "rip"); cast[2].at(t + 2f).tremble(0.8f).expr("sad"); s.hit(t + 3f, "wahwah")
            }
        },
        ep("ep10_snack", "نومة الحارس", "واحد نايم جنب الكيكة، والباقين يحاولون ياخذوها بدون ما يگعد.", "room",
            listOf("waheed", "shabhoon", "laymoon", "qunfud"), "cake", 0xFFF59AB8.toInt(), 44f, length = 1280f * 4, sky = listOf(SkyKey(0f, "night")), ambience = listOf("crickets")) {
            s.bed("music_sneaky", 9f, 145f)
            story(listOf<Ep.() -> Unit>({ gagSleep(pick(0), pick(1)) }, { gagSleep(pick(0), pick(2)) }, { gagSlip(pick(3)) }, { gagBox(pick(2), pick(0)) }), run = false) {
                val t = gather(); obj.key(t, ox, 0f); obj.key(t + 1f, cast[0].x, cast[0].h, ease = "jump"); s.hit(t + 1f, "splat"); cast[0].at(t + 1f).flat(1f).expr("laugh"); s.hit(t + 2f, "claps")
            }
        },
        ep("ep11_box", "الصندوق الثقيل", "صندوق ثقيل لازم ينشال لآخر الشارع… والغباء يخلي الطريق أطول.", "street",
            listOf("waheed", "barq", "ziryab"), "box", 0, 70f, ambience = listOf("city")) {
            story(listOf<Ep.() -> Unit>({ gagBox(pick(1), pick(2)) }, { gagRock(pick(0)) }, { gagSlip(pick(2)) }, { gagBonk(pick(0), pick(1)) }), run = false) {
                val t = gather(); obj.key(t, ox, 0f); obj.key(t + 1f, ox, 0f, scale = 1.2f); s.hit(t + 1f, "creak"); s.item("spring", size = 40f).apply { key(t + 1.1f, ox, 70f, scale = 0.2f); key(t + 1.4f, ox, 70f, scale = 1.4f) }
                s.hit(t + 1.1f, "boing"); for (a in cast) a.at(t + 1.2f).fall(1.2f)
            }
        },
        ep("ep12_spring", "النطاط", "زنبرك بساحة المدرسة يخلي كل واحد يطير لمكان غلط.", "school",
            listOf("qunfud", "laymoon", "shabhoon"), "spring", 0, 40f, ambience = listOf("birds")) {
            story(listOf<Ep.() -> Unit>({ gagSpring(pick(0)) }, { gagSpring(pick(1)) }, { gagHole(pick(2)) }, { gagBonk(pick(0), pick(2)) }, { gagSpin(pick(1)) }), run = false) {
                s.hit(gather(), "bell"); gagCrash(cast)
            }
        },
        ep("ep13_bubble", "الفقاعة", "فقاعة صابون عملاقة، يلحگوها ويلعبون… لحد ما تنفجر بوجوههم.", "park",
            listOf("ziryab", "shabhoon", "barq"), "bubble", 0, 40f, objY = 140f, ambience = listOf("park", "birds")) {
            story(listOf<Ep.() -> Unit>({ gagSlip(pick(0)) }, { gagSpin(pick(1)) }, { gagBalloon(pick(2), 0xFF4FC3F7.toInt()) }, { gagBonk(pick(0), pick(1)) }), run = false) {
                val t = gather(); obj.key(t, ox, 140f); obj.key(t + 1.5f, cast[1].x, cast[1].h * 0.6f, scale = 2f); obj.hideAt(t + 1.55f); s.hit(t + 1.55f, "pop"); s.burst(cast[1].x, cast[1].h * 0.6f, t + 1.55f)
                for (a in cast) a.at(t + 1.6f).tremble(0.6f).expr("surprise")
            }
        },
        ep("ep14_gift", "الهدية", "هدية غامضة، كل واحد يريد يفتحها أول… والمفاجأة ما ينتظرها أحد.", "cafe",
            listOf("laymoon", "waheed", "qunfud", "shabhoon"), "gift", 0xFF3D8BE8.toInt(), 46f, ambience = listOf("cafe", "city")) {
            story(listOf<Ep.() -> Unit>({ gagBonk(pick(0), pick(1)) }, { gagPie(pick(2), pick(3)) }, { gagBox(pick(3), pick(0)) }, { gagSlip(pick(1)) }), run = false) {
                val t = gather(); s.hit(t, "drum_roll"); obj.key(t + 1.5f, ox, 0f); obj.hideAt(t + 1.6f)
                s.item("spring", size = 44f).apply { key(t + 1.6f, ox, 0f, scale = 0.2f); key(t + 1.9f, ox, 0f, scale = 1.5f) }; s.hit(t + 1.6f, "boing"); s.burst(ox, 80f, t + 1.6f)
                for (a in cast) a.at(t + 1.7f).fall(1.4f)
            }
        },
        ep("ep15_race", "أغبى سباق", "سباق لآخر التلال: كل واحد يغش… وكلهم يخسرون إلا الي ما ركض أصلاً.", "hills",
            listOf("barq", "waheed", "ziryab", "qunfud", "shabhoon"), "balloon", 0xFFFFC928.toInt(), 30f, length = 12000f, ambience = listOf("wind", "birds")) {
            s.bed("music_chase", 9f, 140f)
            story(listOf<Ep.() -> Unit>({ gagSlip(pick(0)) }, { gagHole(pick(1)) }, { gagSpring(pick(2)) }, { gagRock(pick(3)) }, { gagBonk(pick(0), pick(4)) }), run = true) {
                val l = s.actor("laymoon", "laymoon", ox + 80f, 0.27f, facing = -1); val t = gather(); l.at(t).expr("sleepy").stretch(1f).expr("laugh").bounce(3); s.hit(t + 1f, "tada")
                for (a in cast) a.at(t + 1f).expr("surprise").fall(1f)
            }
        },
    ) }
}
