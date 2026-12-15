package com.mersam

import com.shakhbat.rig.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RigOpsTest {
    @Test fun everyOperationReturnsEnvelopeAndUndoes() {
        val doc = RigDocument(CharacterBuilder.build(Cast.BUNDUQ))
        val guard = TransformGuard.record(doc.data)
        val r1 = doc.run("add_bone", mapOf("name" to "sword_grip", "parent" to "handL", "x" to 18.0, "length" to 40.0, "label" to "مقبض"))
        assertEquals(r1.error, "ok", r1.status); assertNotNull(r1.undoToken)
        assertTrue(r1.toMap().keys.containsAll(listOf("operation_id", "status", "affected_objects", "validation_report", "undo_token", "error")))
        assertEquals("ok", doc.run("set_limit", mapOf("bone" to "head", "min" to -20.0, "max" to 20.0)).status)
        assertEquals("ok", doc.run("set_attachment", mapOf("slot" to "mouth", "attachment" to "O")).status)
        assertEquals("ok", doc.run("add_key", mapOf("animation" to "test", "bone" to "head", "prop" to "rotate", "time" to 0.5, "a" to 12.0, "curve" to "ease")).status)
        assertEquals("ok", doc.run("apply_motion", mapOf("animation" to "test", "motion" to "wave", "params" to mapOf("side" to "R"))).status)
        assertEquals("ok", doc.run("set_parent", mapOf("bone" to "hair", "parent" to "face")).status)
        // أخطاء واضحة بلا تغيير
        val bad = doc.run("set_attachment", mapOf("slot" to "mouth", "attachment" to "غير موجود"))
        assertEquals("failed", bad.status); assertTrue(bad.error!!.contains("المتاح"))
        assertEquals("failed", doc.run("remove_bone", mapOf("bone" to "head")).status)
        assertEquals("failed", doc.run("set_parent", mapOf("bone" to "body", "parent" to "head")).status)
        assertEquals("failed", doc.run("run_python", mapOf("code" to "import os")).status)
        // التراجع يرجع الأصل بالضبط
        while (doc.canUndo()) doc.undo()
        assertEquals(emptyList<String>(), TransformGuard.diff(guard, doc.data))
        // الإعادة
        doc.redo(); assertTrue("sword_grip" in doc.data.boneIndex)
    }

    @Test fun reparentKeepsWorldPosition() {
        val doc = RigDocument(CharacterBuilder.build(Cast.LUZ))
        val before = Skeleton(doc.data).apply { updateWorld() }.bone("hair").world
        assertEquals("ok", doc.run("set_parent", mapOf("bone" to "hair", "parent" to "root")).status)
        val after = Skeleton(doc.data).apply { updateWorld() }.bone("hair").world
        assertEquals(before.tx, after.tx, 0.01f); assertEquals(before.ty, after.ty, 0.01f); assertEquals(before.rotation, after.rotation, 0.01f)
        // الأوزان بقيت صحيحة بعد إعادة الترتيب
        assertTrue(doc.data.validate().isEmpty())
    }

    @Test fun bibleVersionsAndCorrections() {
        var b = RigBible(Cast.LUZ).approve()
        b = b.revise(Cast.LUZ.copy(accent = 0xFFFF0000.toInt()), "تجربة لون").addCorrection(Correction("c1", "البرعم دائماً يميل لليمين", "المستخدم", "لوز فقط", 0L))
        assertTrue(b.rules.any { it.contains("البرعم") })
        b = b.editCorrection("c1", "البرعم يميل لليسار").deleteCorrection("c1")
        assertTrue(b.corrections.isEmpty())
        b = b.rollback()
        assertEquals(Cast.LUZ.accent, b.design.accent)
        assertTrue(b.toJson().contains("rigBible"))
        println(RigBible(Cast.BUNDUQ).summaryAr())
    }
}
