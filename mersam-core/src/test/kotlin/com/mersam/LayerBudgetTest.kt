package com.mersam

import com.mersam.art.*
import com.shakhbat.artist.*
import com.shakhbat.dcp.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ميزانية الطبقات للهاتف، والتصحيح على طبقة مشتركة ما يضيّع أجزاء الشخصيات الثانية. */
class LayerBudgetTest {
    private fun sheet(color: String): Doc {
        val b = BibleBuilder.fromText("ولد شعره أسود قميصه $color اسمه سامي", "c_s", 1).approve(2)
        return Painter.doc(ArtSpec(Subject.Person(b.spec, b), Style.SHEET, b.spec.signatureExpr), 1080, 1080, "t", "d")
    }

    @Test fun sheet_respects_layer_budget_and_validates() {
        val d = sheet("أحمر")
        val layers = d.ops.count { it is Op.NewLayer }
        assertTrue("طبقات كثيرة: $layers", layers <= FromPlan.MAX_LAYERS)
        assertTrue("ورقة الزوايا لازم تتجاوز الحد حتى نختبر المشاركة", d.groups.size > FromPlan.MAX_LAYERS)
        assertEquals("المستند يمر بالتحقق", emptyList<Problem>(), Validator.check(d, emptySet()))
        // كل مجموعة إلها طبقة (جديدة أو مشتركة)
        val lay = Correction.layerOf(d)
        assertTrue(d.groups.filter { it.region != "construct" }.all { lay[it.id] != null })
    }

    @Test fun correction_on_shared_layer_redraws_partners() {
        val old = sheet("أحمر"); val new = sheet("أزرق")
        val lay = Correction.layerOf(old)
        val shared = lay.values.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        assertTrue("لازم توجد طبقة مشتركة", shared.isNotEmpty())
        val fix = Correction.fromNew(old, new, setOf("body"))
        assertNotNull(fix); fix!!
        assertEquals(emptyList<Problem>(), Validator.check(fix, lay.values.toSet()))
        // كل طبقة انمسحت، انعاد رسم كل المجموعات الي عليها (الملموسة والشريكة)
        for (c in fix.ops.filterIsInstance<Op.ClearLayer>()) {
            val onLayer = old.groups.filter { lay[it.id] == c.key }.map { it.id }.toSet()
            val redrawn = fix.ops.filter { it is Op.Stroke || it is Op.Lasso }.map { it.group }.toSet()
            assertTrue("طبقة ${c.key}: انمسحت بس ما انعاد رسم ${onLayer - redrawn}", redrawn.containsAll(onLayer.filter { g -> old.opsOf(g).any { it is Op.Stroke || it is Op.Lasso } }))
        }
        // الطبقات غير الملموسة ما انمسحت
        val bodyLayers = old.groups.filter { it.region == "body" }.mapNotNull { lay[it.id] }.toSet()
        assertTrue(fix.ops.filterIsInstance<Op.ClearLayer>().all { it.key in bodyLayers })
    }
}
