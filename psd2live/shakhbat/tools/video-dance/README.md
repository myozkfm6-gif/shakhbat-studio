# نقل رقصة من فيديو إلى دمية PSD2Live

1. `python extract.py ref.mp4 pose_landmarker_heavy.task pose.json` — هيكل الجسم (MediaPipe) بكل فريم.
2. `python tracks.py` (بنفس المجلد ويا pose.json) — زوايا العضد والساعد لكل إيد، ميلان الراس ولفته، ميلان الجسم → tracks.csv.
3. `DANCE_OUT=out.p2ldance cargo run --release -- ds.p2lrt frames ref tracks.csv` — يطبّق الحركة على الدمية:
   المعاملات من المشغل الأصلي، والذراعين بعظمتين (كتف وكوع) بأوزان على نقاط القطعة نفسها، والقدمين ثابتات بمكانهن.
   يطلّع صور PPM للفيديو، وملف `.p2ldance` الي يتحط بـ `app/src/main/assets/psd2live/dances/` ويتسجّل بـ `P2L_DANCES`.

مشغّل الملف داخل التطبيق: `p2l-jni/src/dance.rs` (نفس كود العظام)، واختباره `p2l-jni/tests/dance.rs`.
الحد الصادق: الدمية واجهة أمامية بدون عظام رجلين، فالرجلين ما ينقلن؛ الإيدين والراس والجسم ينقلن فريم بفريم.

## ستار لان (دمية بهيكل عظمي كامل)
الدمية `star_lan.p2lrt` مصدّرة بأداة PSD2Live نفسها من مشروع `prj/star_lan.psd2live` بحزمة أمثلة PSD2Live (CC0):
`java -jar PSD2Live-*-headless.jar export star_lan.psd2live --target p2lrt --set compress=true --output out`.
الرقصة تتحرك بعظام الدمية الأصلية (ParamArmLA/LB، ParamArmRA/RB، الجذع والركب)، فالأجزاء تبقى متصلة.
1. `grid <rig> L` و `grid <rig> R` يقيسون رؤوس الذراع لكل زوج (عضد، ساعد) بخطوة 5 درجات.
2. `python3 armfit.py <dir>` يحسب زاوية العضد والساعد لكل زوج، ونسبة المطّ (أي وضعية تمطّ الذراع أكثر من 4% تنرفض).
3. `python3 gen_star_lan.py tracks.csv out.p2ldance armtab.json` يختار لكل فريم الوضعية الأقرب للفيديو.
4. `play <rig> <dance> -` يشغّل الملف بنفس مشغّل التطبيق (`p2l-jni/src/dance.rs`) ويطلع فريمات خام لـffmpeg.
