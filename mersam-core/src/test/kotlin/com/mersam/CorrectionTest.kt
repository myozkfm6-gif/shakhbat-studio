package com.mersam

import com.mersam.art.*
import com.shakhbat.artist.*
import com.shakhbat.dcp.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** حفظ مواصفة الرسم، والتصحيح الموضعي الحقيقي: تغيير لون جزء يلمس طبقاته فقط، والباقي يبقى نفسه. */
class CorrectionTest {
    private var n = 0
    private val id = { "c${++n}" }

    @Test fun spec_json_roundtrip() {
        val a = Artist()
        val specs = listOf("ارسم كلب أسود قاعد حزين", "ارسم قطة سكتش بس", "ارسم خلفية غرفة", "ارسم ولد يركض")
            .mapNotNull { (a.respond(it, emptyList(), false, id).action as? Action.Draw)?.spec }
        assertTrue("الطلبات لازم تنفهم: ${specs.size}", specs.size >= 3)
        for (s in specs) assertEquals(s, ArtSpecJson.parse(ArtSpecJson.write(s)))
        val b = BibleBuilder.fromText("ولد شعره أسود قميصه أزرق اسمه سامي", "c_s", 1).approve(2)
        val ps = ArtSpec(Subject.Person(b.spec, b), Style.SHEET, b.spec.signatureExpr)
        val back = ArtSpecJson.parse(ArtSpecJson.write(ps))
        assertEquals(b.spec, (back.subject as Subject.Person).spec)
        assertEquals(b.version, (back.subject as Subject.Person).bible?.version)
    }

    @Test fun recolor_touches_only_its_layers() {
        val a = Artist()
        val d = a.respond("ارسم كلب", emptyList(), false, id).action as Action.Draw
        val old = Painter.doc(d.spec, 800, 800, "t", "p")
        val fix = a.respond("خلي لون الجسم أحمر", emptyList(), true, id)
        val c = fix.action as? Action.Correct ?: throw AssertionError("لازم تصحيح موضعي: ${fix.text}")
        val newSpec = a.last!!
        assertNotEquals(d.spec, newSpec)
        val new = Painter.doc(newSpec, 800, 800, "t", "p")
        val patch = Correction.fromNew(old, new, c.regions)
        assertNotNull("بنية الرسمة نفسها، فالتصحيح لازم يكون موضعي", patch)
        patch!!
        val touched = old.groups.filter { it.region in c.regions }.map { it.id }.toSet()
        assertTrue(patch.ops.all { it.group in touched })
        assertTrue("يمسح ويعيد بس طبقات المنطقة", patch.ops.filterIsInstance<Op.ClearLayer>().size == touched.size)
        assertTrue("التصحيح أصغر من الرسمة كلها", patch.ops.size < old.ops.size)
        assertEquals(emptyList<Problem>(), Validator.check(patch, old.ops.filterIsInstance<Op.NewLayer>().map { it.key }.toSet()))
        // اللون الجديد موجود بأوامر التصحيح
        val red = newSpec.colors.values.toSet()
        assertTrue(patch.ops.any { (it is Op.Lasso && it.color in red) || (it is Op.Brush && it.color in red) })
        // المستند الكامل بعد التصحيح: الطبقات غير الملموسة نفسها بالضبط
        val full = Correction.merged(old, new, c.regions)
        for (g in old.groups.filter { it.id !in touched }) {
            fun body(doc: Doc) = doc.opsOf(g.id).filter { it is Op.Stroke || it is Op.Lasso }.map { o -> if (o is Op.Stroke) o.pts else (o as Op.Lasso).poly.toList() }
            assertEquals("المجموعة ${g.label} ما لازم تتغير", body(old), body(full))
        }
        assertEquals(emptyList<Problem>(), Validator.check(full))
    }

    @Test fun person_shirt_recolor_is_local() {
        val b = BibleBuilder.fromText("ولد شعره أسود قميصه أزرق اسمه سامي", "c_s", 1).approve(2)
        val a = Artist()
        val d = a.respond("ارسم سامي", listOf(b), false, id).action as? Action.Draw ?: throw AssertionError("لازم يرسم سامي")
        val old = Painter.doc(d.spec, 800, 1000, "t", "p")
        val fix = a.respond("غير لون القميص أحمر", listOf(b), true, id)
        val c = fix.action as? Action.Correct ?: throw AssertionError("لازم تصحيح: ${fix.text}")
        val new = Painter.doc(a.last!!, 800, 1000, "t", "p")
        val patch = Correction.fromNew(old, new, c.regions) ?: Correction.ops(old, c.regions)
        assertTrue(patch.ops.isNotEmpty())
        assertTrue("التصحيح ما يعيد كل الرسمة", patch.ops.size < old.ops.size)
    }
}
