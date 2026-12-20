//! الرقصة الجاهزة «رقصة الفيديو» على دمية ds: تنشغل كل فريماتها، الإيدين تتحرك فعلاً، والقدمين ثابتات بمكانهن.
fn root() -> std::path::PathBuf { std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../../..") }
fn feet(px: &[u8], w: usize, h: usize) -> (f32, usize) {
    let op = |x: usize, y: usize| px[(y * w + x) * 4 + 3] > 128;
    let ymax = (0..h).rev().find(|&y| (0..w).any(|x| op(x, y))).unwrap();
    let xs: Vec<usize> = (ymax.saturating_sub(10)..=ymax).flat_map(|y| (0..w).filter(move |&x| op(x, y))).collect();
    (xs.iter().sum::<usize>() as f32 / xs.len() as f32, ymax)
}
fn diff(a: &[u8], b: &[u8]) -> usize { a.chunks(4).zip(b.chunks(4)).filter(|(p, q)| (p[3] as i32 - q[3] as i32).abs() > 64).count() }
#[test]
fn video_dance_plays_with_planted_feet() {
    let rig = std::fs::read(root().join("app/src/main/assets/psd2live/rigs/ds.p2lrt")).expect("ds rig");
    let text = std::fs::read_to_string(root().join("app/src/main/assets/psd2live/dances/video-dance.p2ldance")).expect("dance");
    let (w, h) = (360u32, 640u32);
    let want = [0usize, 28, 120, 200, 250, 330];
    let (n, frames) = shakhbat_p2l::dance_frames_for_test(&rig, &text, &want, w, h).expect("dance");
    assert_eq!(n, 350, "frame count");
    assert_eq!(frames.len(), want.len());
    for (k, f) in frames.iter().enumerate() {
        let opaque = f.chunks(4).filter(|p| p[3] > 0).count();
        assert!(opaque > (w * h) as usize / 20, "frame {} almost empty: {opaque}", want[k]);
    }
    // الإيدين فوق الراس بالفريم 28: لازم يختلف عن البداية فعلاً
    let moved = diff(&frames[0], &frames[1]);
    eprintln!("pixels changed 0→28: {moved}");
    assert!(moved > 1500, "the arms did not move: {moved}");
    // القدمين بمكانهن طول الرقصة
    let f0 = feet(&frames[0], w as usize, h as usize);
    for (k, f) in frames.iter().enumerate() {
        let p = feet(f, w as usize, h as usize);
        eprintln!("frame {}: feet {:?}", want[k], p);
        assert!((p.0 - f0.0).abs() < 8. && (p.1 as i32 - f0.1 as i32).abs() <= 2, "feet slid at frame {}: {:?} vs {:?}", want[k], p, f0);
    }
}

/// رقصة الفيديو على «ستار لان» بعظامها الحقيقية: كل الفريمات تنرسم، الذراع تنرفع فوق الراس، والقدمين ثابتات
#[test]
fn star_lan_dance_plays_with_planted_feet() {
    let rig = std::fs::read(root().join("app/src/main/assets/psd2live/rigs/star_lan.p2lrt")).expect("star_lan rig");
    let text = std::fs::read_to_string(root().join("app/src/main/assets/psd2live/dances/star_lan-video-dance.p2ldance")).expect("dance");
    let (w, h) = (360u32, 640u32);
    let want = [0usize, 54, 120, 198, 252, 330];
    let (n, frames) = shakhbat_p2l::dance_frames_for_test(&rig, &text, &want, w, h).expect("dance");
    assert_eq!(n, 350, "frame count");
    for (k, f) in frames.iter().enumerate() {
        let opaque = f.chunks(4).filter(|p| p[3] > 0).count();
        assert!(opaque > (w * h) as usize / 25, "frame {} almost empty: {opaque}", want[k]);
    }
    let moved = diff(&frames[0], &frames[1]);
    eprintln!("pixels changed 0→54: {moved}");
    assert!(moved > 1500, "the arms did not move: {moved}");
    let f0 = feet(&frames[0], w as usize, h as usize);
    for (k, f) in frames.iter().enumerate() {
        let p = feet(f, w as usize, h as usize);
        eprintln!("frame {}: feet {:?}", want[k], p);
        assert!((p.0 - f0.0).abs() < 10. && (p.1 as i32 - f0.1 as i32).abs() <= 3, "feet slid at frame {}: {:?} vs {:?}", want[k], p, f0);
    }
}
