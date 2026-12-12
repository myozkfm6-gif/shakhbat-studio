# أدوات مكاري: كيف يتحكم بالمحرك
كلمات: أدوات، أداة، tool، tools، تحكم بالمحرك، أوامر المحرك، أدواتك

## الشرح الفني
مكاري ما يكتفي بوصف الرسم: كل خطوة إنتاج تمر بأداة تنفذ عملية حقيقية وترجع «نجح» أو «فشل» مع السبب. نفس الأدوات يستعملها المخرج الآلي، ومزود الذكاء (إذا يدعم استدعاء الأدوات)، والمستخدم مباشرة بكتابة «أداة اسم مدخل=قيمة».

## الشرح الهندسي
سجل الأدوات (Tools.ALL) فيه 29 أداة: analyze_idea، create_project، create_story، create_scene، create_shot، create_storyboard، create_character، create_model_sheet، create_background، create_canvas، create_layer، draw_sketch، draw_line_art، apply_color، lock_palette، create_rig، create_bone، bind_bone، create_pose، create_keyframe، generate_inbetween، create_animation، add_audio، generate_lipsync، control_camera، render_frame، validate_frame، render_video، export_video. قبل التنفيذ يتحقق من المدخلات الإلزامية وأنواعها وحالة المشروع، وأي استثناء يرجع فشل موصوف بالعربي وينسجل.

## متى تستخدم
كل عملية على المحرك.

## الأدوات
كل السجل. لكل أداة درس مستقل بهذا القسم.

## الخطوات
1. اختار الأداة.
2. جهز المدخلات.
3. نفذ.
4. اقرا النتيجة: إذا فشل، صحح السبب وأعد.

## مثال صحيح
«أداة draw_sketch character=adomi motion=run» ← سكتش بلا تلوين.

## مثال خاطئ
«أداة render_frame» بدون مشروع.

## سبب الخطأ
الأداة تحتاج مشروع حالي.

## الإصلاح
create_project أو create_animation أولاً.

## اختبار الإتقان
كل أداة لها اختبار آلي ينجح بالمدخلات الصحيحة ويفشل برسالة واضحة بالخاطئة.
