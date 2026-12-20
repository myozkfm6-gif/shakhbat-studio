//! أياتسوري على الأندرويد: غلاف eframe حول المحرر الأصلي، منقول من apps/ayatsuri/src/main.rs بنفس الترتيب
//! (السمة، معالج أخطاء الـ GPU، الـ MSAA، الراسم، الحفظ الطارئ). الفرق: يبدأ من android_main، والمجلدات
//! (الإعدادات والسجل والكاش) توجه لمجلد التطبيق الداخلي لأن الأندرويد ما بيه HOME.
#![cfg(target_os = "android")]

use ayatsuri_editor::EditorUi;
use winit::platform::android::activity::AndroidApp;

struct App {
    editor: EditorUi,
}

impl eframe::App for App {
    fn logic(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        self.editor.guard_close(ctx);
    }

    fn ui(&mut self, ui: &mut egui::Ui, eframe_frame: &mut eframe::Frame) {
        ayatsuri_pen::attach(eframe_frame);
        let frame = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            self.editor.ui(ui);
        }));
        if frame.is_err() {
            self.editor.on_crash();
            ui.ctx().request_repaint();
        }
        self.editor.apply_gpu_drops(eframe_frame.wgpu_render_state());
    }

    fn raw_input_hook(&mut self, ctx: &egui::Context, raw_input: &mut egui::RawInput) {
        self.editor.pen_input(ctx, raw_input);
    }
}

impl Drop for App {
    fn drop(&mut self) {
        ayatsuri_pen::stop();
        if std::thread::panicking() {
            self.editor.emergency_save();
        } else {
            self.editor.clean_exit();
        }
    }
}

/// مثل gpu_options بتطبيق سطح المكتب: أكبر خامة يسمح بيها الجهاز.
fn gpu_options() -> eframe::egui_wgpu::WgpuConfiguration {
    use eframe::egui_wgpu::{WgpuSetup, wgpu};
    let mut config = eframe::egui_wgpu::WgpuConfiguration::default();
    if let WgpuSetup::CreateNew(create) = &mut config.wgpu_setup {
        let base: std::sync::Arc<_> = create.device_descriptor.clone();
        create.device_descriptor = std::sync::Arc::new(move |adapter: &wgpu::Adapter| {
            let mut desc = base(adapter);
            let side = adapter.limits().max_texture_dimension_2d;
            desc.required_limits.max_texture_dimension_2d =
                side.max(desc.required_limits.max_texture_dimension_2d);
            log::info!("GPU: {} takes textures up to {} px", adapter.get_info().name, desc.required_limits.max_texture_dimension_2d);
            desc
        });
    }
    config
}

/// الأندرويد ما بيه HOME ولا XDG: نوجهها لمجلد التطبيق الداخلي قبل ما المحرر يقرأها.
fn point_folders_at(app: &AndroidApp) {
    let Some(base) = app.internal_data_path() else { return };
    let set = |k: &str, sub: &str| {
        let p = base.join(sub);
        let _ = std::fs::create_dir_all(&p);
        // SAFETY: قبل تشغيل أي خيط ثاني يقرأ البيئة.
        unsafe { std::env::set_var(k, p) };
    };
    set("HOME", "home");
    set("XDG_CONFIG_HOME", "config");
    set("XDG_STATE_HOME", "state");
    set("XDG_DATA_HOME", "data");
    set("XDG_CACHE_HOME", "cache");
}

/// خط عربي (Noto Sans Arabic، OFL) مقصوص للحروف العربية والمسافة بس: egui يشكّل الحروف بـ harfrust ويرتبها
/// من اليمين لليسار داخل المقطع العربي، واللاتيني والأرقام تبقى بخط المحرر الأصلي فتنكتب من اليسار لليمين.
fn add_arabic_font(ctx: &egui::Context) {
    use egui::epaint::text::{FontInsert, FontPriority, InsertFontFamily};
    let data = egui::FontData::from_static(include_bytes!("../fonts/NotoSansArabic-Shakhbat.ttf"));
    ctx.add_font(FontInsert::new(
        "shakhbat-arabic",
        data,
        vec![
            InsertFontFamily { family: egui::FontFamily::Proportional, priority: FontPriority::Highest },
            InsertFontFamily { family: egui::FontFamily::Monospace, priority: FontPriority::Lowest },
        ],
    ));
}

#[unsafe(no_mangle)]
fn android_main(app: AndroidApp) {
    android_logger::init_once(android_logger::Config::default().with_max_level(log::LevelFilter::Info).with_tag("ayatsuri"));
    point_folders_at(&app);
    let options = eframe::NativeOptions {
        android_app: Some(app),
        wgpu_options: gpu_options(),
        ..Default::default()
    };
    let result = eframe::run_native(
        "ayatsuri2d",
        options,
        Box::new(move |cc| {
            ayatsuri_editor::theme::install(&cc.egui_ctx);
            add_arabic_font(&cc.egui_ctx);
            let mut editor = EditorUi::new();
            if let Some(rs) = &cc.wgpu_render_state {
                rs.device.on_uncaptured_error(std::sync::Arc::new(|e: eframe::wgpu::Error| {
                    let oom = matches!(e, eframe::wgpu::Error::OutOfMemory { .. });
                    ayatsuri_editor::gpu_error(oom, &e.to_string());
                }));
                let wanted = ayatsuri_editor::startup_msaa();
                let samples = ayatsuri_render::supported_samples(&rs.adapter, &rs.device, wanted);
                let renderer = ayatsuri_render::GpuRenderer::with_samples(&rs.device, &rs.queue, rs.target_format, samples);
                rs.renderer.write().callback_resources.insert(renderer);
                editor.set_gpu_available(true);
            }
            Ok(Box::new(App { editor }))
        }),
    );
    if let Err(e) = result {
        log::error!("ayatsuri: eframe stopped: {e}");
    }
}
