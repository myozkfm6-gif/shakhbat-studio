//! يحمّل ملف .p2lrt حقيقي (من مسار SHAKHBAT_P2LRT) ويرسمه بالمشغل الأصلي، ويتأكد إن الصورة مو فارغة.
#[test]
fn renders_a_real_rig() {
    let Ok(path) = std::env::var("SHAKHBAT_P2LRT") else {
        eprintln!("SHAKHBAT_P2LRT not set; skipped");
        return;
    };
    let bytes = std::fs::read(&path).expect("read rig");
    let (px, params, clips) = shakhbat_p2l::render_file_for_test(&bytes, 256, 256, 1.0).expect("render");
    let opaque = px.chunks(4).filter(|p| p[3] > 0).count();
    eprintln!("{path}: params={params} clips={clips} opaque={opaque}");
    assert!(params > 0);
    assert!(opaque > 256 * 256 / 50, "almost nothing drawn: {opaque}");
    if let Ok(out) = std::env::var("SHAKHBAT_P2LRT_PPM") {
        let mut f = format!("P6\n256 256\n255\n").into_bytes();
        for p in px.chunks(4) {
            let a = p[3] as u32;
            for c in 0..3 {
                f.push(((p[c] as u32 * a + 255 * (255 - a)) / 255) as u8);
            }
        }
        std::fs::write(out, f).unwrap();
    }
}
