# نقل رقصة من فيديو إلى دمية PSD2Live

1. `python extract.py ref.mp4 pose_landmarker_heavy.task pose.json` — هيكل الجسم (MediaPipe) بكل فريم.
2. `python tracks.py` (بنفس المجلد ويا pose.json) — زوايا العضد والساعد لكل إيد، ميلان الراس ولفته، ميلان الجسم → tracks.csv.
3. `DANCE_OUT=out.p2ldance cargo run --release -- ds.p2lrt frames ref tracks.csv` — يطبّق الحركة على الدمية:
   المعاملات من المشغل الأصلي، والذراعين بعظمتين (كتف وكوع) بأوزان على نقاط القطعة نفسها، والقدمين ثابتات بمكانهن.
   يطلّع صور PPM للفيديو، وملف `.p2ldance` الي يتحط بـ `app/src/main/assets/psd2live/dances/` ويتسجّل بـ `P2L_DANCES`.

مشغّل الملف داخل التطبيق: `p2l-jni/src/dance.rs` (نفس كود العظام)، واختباره `p2l-jni/tests/dance.rs`.
الحد الصادق: الدمية واجهة أمامية بدون عظام رجلين، فالرجلين ما ينقلن؛ الإيدين والراس والجسم ينقلن فريم بفريم.
