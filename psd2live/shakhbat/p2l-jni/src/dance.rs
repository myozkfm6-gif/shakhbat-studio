//! رقصات جاهزة لدمى PSD2Live: ملف `.p2ldance` نصي فيه قيم المعاملات فريم بفريم، وزوايا عظمتين لكل ذراع
//! (عضد وساعد)، وحركة الكاميرا. الذراع تنحرك بأوزان على نقاط القطعة نفسها بعد ما المشغل يقيّم الوضعية
//! وقبل الرسم، فالكتف يبقى ملزوگ بالجسم. ما يغيّر المشغل الأصلي: يكتب على نقاط الوضعية المقيّمة فقط.
use std::collections::HashMap;

#[repr(C)]
pub struct Rig {
    _p: [u8; 0],
}
extern "C" {
    fn p2l_parameter_count(rig: *const Rig) -> u32;
    fn p2l_parameter_id(rig: *const Rig, i: u32) -> *const std::ffi::c_char;
    fn p2l_parameter_range(rig: *const Rig, i: u32, min: *mut f32, max: *mut f32, def: *mut f32) -> bool;
    fn p2l_set_parameter(rig: *mut Rig, i: u32, v: f32);
    fn p2l_update(rig: *mut Rig, dt: f32);
    fn p2l_play(rig: *mut Rig, i: i32);
    fn p2l_behaviors(rig: *mut Rig, flags: u32);
    fn p2l_physics_reset(rig: *mut Rig);
    fn p2l_mesh_count(rig: *const Rig) -> u32;
    fn p2l_mesh_id(rig: *const Rig, i: u32) -> *const std::ffi::c_char;
    fn p2l_mesh_vertex_count(rig: *const Rig, i: u32) -> u32;
    fn p2l_mesh_vertices(rig: *const Rig, i: u32) -> *const f32;
    fn p2l_render(rig: *mut Rig, rgba: *mut u8, w: u32, h: u32, transform: *const f32, flags: u32) -> bool;
}
fn cstr(p: *const std::ffi::c_char) -> String {
    if p.is_null() { String::new() } else { unsafe { std::ffi::CStr::from_ptr(p) }.to_string_lossy().into_owned() }
}

type P = (f32, f32);
fn rot(v: P, c: P, deg: f32) -> P {
    let (co, si) = (deg.to_radians().cos(), deg.to_radians().sin());
    let (x, y) = (v.0 - c.0, v.1 - c.1);
    (c.0 + co * x - si * y, c.1 + si * x + co * y)
}
fn ramp(x: f32, a: f32, b: f32) -> f32 { ((x - a) / (b - a)).clamp(0., 1.) }
fn len(v: P) -> f32 { v.0.hypot(v.1) }
fn mean(v: &[f32], ix: &[usize]) -> P {
    let mut s = (0., 0.);
    for &i in ix { s.0 += v[2 * i]; s.1 += v[2 * i + 1]; }
    (s.0 / ix.len() as f32, s.1 / ix.len() as f32)
}
fn nearest(v: &[f32], p: P, k: usize) -> Vec<usize> {
    let mut ix: Vec<usize> = (0..v.len() / 2).collect();
    ix.sort_by(|&a, &b| (v[2 * a] - p.0).hypot(v[2 * a + 1] - p.1).partial_cmp(&(v[2 * b] - p.0).hypot(v[2 * b + 1] - p.1)).unwrap());
    ix.truncate(k);
    ix
}

/// ذراع بعظمتين: وزن العضد (يزيد بالابتعاد عن الكتف) ووزن الساعد (جهة الساعد من الكوع)
pub struct Arm { mesh: u32, wu: Vec<f32>, wf: Vec<f32>, s_i: Vec<usize>, e_i: usize }
impl Arm {
    fn new(r: *mut Rig, mesh: u32, s: P, e: P, h: P) -> Arm {
        let v = verts(r, mesh).to_vec();
        let n = v.len() / 2;
        let (ud, fd) = ((s.0 - e.0, s.1 - e.1), (h.0 - e.0, h.1 - e.1));
        let (lu, lf) = (len(ud), len(fd));
        let (u, f) = ((ud.0 / lu, ud.1 / lu), (fd.0 / lf, fd.1 / lf));
        let axis = (-u.0, -u.1);
        let (mut wu, mut wf) = (vec![0.; n], vec![0.; n]);
        for k in 0..n {
            let p = (v[2 * k], v[2 * k + 1]);
            wu[k] = ramp((p.0 - s.0) * axis.0 + (p.1 - s.1) * axis.1, 8., 48.);
            let q = (p.0 - e.0, p.1 - e.1);
            let side = q.0 * f.0 + q.1 * f.1 - (q.0 * u.0 + q.1 * u.1);
            wf[k] = ramp(side, -6., 14.) * ramp(len(q), 6., 30.).max(ramp(side, 20., 40.));
        }
        Arm { mesh, wu, wf, s_i: nearest(&v, s, 4), e_i: nearest(&v, e, 1)[0] }
    }
    /// th1 يدوّر الذراع كلها من الكتف، th2 يثني الساعد من الكوع (درجات)
    fn pose(&self, r: *mut Rig, th1: f32, th2: f32) {
        let v = verts(r, self.mesh);
        let s = mean(v, &self.s_i);
        let e = (v[2 * self.e_i], v[2 * self.e_i + 1]);
        for k in 0..v.len() / 2 {
            let p = (v[2 * k], v[2 * k + 1]);
            let pu = rot(p, s, th1);
            let pf = rot(rot(p, e, th2), s, th1);
            let o = (p.0 + (pu.0 - p.0) * self.wu[k], p.1 + (pu.1 - p.1) * self.wu[k]);
            let o = (o.0 + (pf.0 - o.0) * self.wf[k], o.1 + (pf.1 - o.1) * self.wf[k]);
            v[2 * k] = o.0;
            v[2 * k + 1] = o.1;
        }
    }
}
fn verts<'a>(r: *mut Rig, mesh: u32) -> &'a mut [f32] {
    let n = unsafe { p2l_mesh_vertex_count(r, mesh) } as usize;
    // نقاط الوضعية المقيّمة (بكسل اللوحة)؛ الكتابة عليها بعد p2l_update وقبل p2l_render تحرّك القطعة بهذا الفريم فقط
    unsafe { std::slice::from_raw_parts_mut(p2l_mesh_vertices(r, mesh) as *mut f32, n * 2) }
}

pub struct Dance {
    pub name: String,
    pub fps: f32,
    frame: (f32, f32),
    foot: P,
    names: Vec<String>,
    params: Vec<Option<u32>>,
    arm_spec: Vec<(String, [f32; 6])>,
    arms: Vec<Arm>,
    rows: Vec<Vec<f32>>,
}

impl Dance {
    /// يقرأ ملف .p2ldance ويربطه بالدمية: المعاملات بالاسم والأذرع باسم القطعة
    pub fn parse(text: &str) -> Result<Dance, String> {
        let mut d = Dance { names: vec![], name: String::new(), fps: 24., frame: (720., 1280.), foot: (0., 0.), params: vec![], arm_spec: vec![], arms: vec![], rows: vec![] };
        let mut names: Vec<String> = vec![];
        let mut ok = false;
        for line in text.lines() {
            let mut it = line.split_whitespace();
            let Some(k) = it.next() else { continue };
            let nums = |it: std::str::SplitWhitespace| -> Vec<f32> { it.filter_map(|x| x.parse().ok()).collect() };
            match k {
                "p2ldance" => ok = true,
                "name" => d.name = line[4..].trim().to_string(),
                "fps" => d.fps = nums(it).first().copied().unwrap_or(24.),
                "frame" => { let n = nums(it); if n.len() == 2 { d.frame = (n[0], n[1]); } }
                "foot" => { let n = nums(it); if n.len() == 2 { d.foot = (n[0], n[1]); } }
                "arm" => {
                    let mesh = it.next().unwrap_or("").to_string();
                    let n = nums(it);
                    if n.len() != 6 { return Err(format!("سطر ذراع ناقص: {line}")); }
                    d.arm_spec.push((mesh, [n[0], n[1], n[2], n[3], n[4], n[5]]));
                }
                "params" => names = it.map(|s| s.to_string()).collect(),
                "f" => d.rows.push(nums(it)),
                _ => {}
            }
        }
        if !ok { return Err("مو ملف رقصة p2ldance".into()); }
        let want = names.len() + 2 * d.arm_spec.len() + 4;
        if d.rows.is_empty() || d.rows.iter().any(|r| r.len() != want) { return Err(format!("فريمات الرقصة لازم يكون بكل وحدة {want} رقم")); }
        d.params = vec![None; names.len()];
        d.names = names;
        if d.name.is_empty() { d.name = "رقصة".into(); }
        Ok(d)
    }
    /// يربط الرقصة بدمية محمّلة: يوقف المقاطع والسلوكيات، يرجّع المعاملات للافتراضي، ويبني أوزان الأذرع من الوضعية الساكنة
    pub fn bind(&mut self, r: *mut Rig) -> Result<(), String> {
        let mut pidx = HashMap::new();
        for i in 0..unsafe { p2l_parameter_count(r) } {
            pidx.insert(cstr(unsafe { p2l_parameter_id(r, i) }), i);
            let (mut lo, mut hi, mut df) = (0., 0., 0.);
            if unsafe { p2l_parameter_range(r, i, &mut lo, &mut hi, &mut df) } { unsafe { p2l_set_parameter(r, i, df) } }
        }
        self.params = self.names.iter().map(|n| pidx.get(n).copied()).collect();
        let mut midx = HashMap::new();
        for i in 0..unsafe { p2l_mesh_count(r) } { midx.insert(cstr(unsafe { p2l_mesh_id(r, i) }), i); }
        unsafe { p2l_play(r, -1); p2l_behaviors(r, 0); p2l_physics_reset(r); p2l_update(r, 1. / self.fps); }
        self.arms.clear();
        for (mesh, a) in &self.arm_spec {
            let Some(&m) = midx.get(mesh) else { return Err(format!("الدمية ما بيها القطعة {mesh}")); };
            self.arms.push(Arm::new(r, m, (a[0], a[1]), (a[2], a[3]), (a[4], a[5])));
        }
        Ok(())
    }
    pub fn frames(&self) -> usize { self.rows.len() }
    /// فريم واحد: المعاملات، تحديث المشغل (فيزياء الشعر والذيل)، الأذرع، ثم الرسم بالكاميرا داخل w×h
    pub fn step(&self, r: *mut Rig, f: usize, rgba: &mut [u8], w: u32, h: u32) -> bool {
        let row = &self.rows[f.min(self.rows.len() - 1)];
        for (k, p) in self.params.iter().enumerate() { if let Some(i) = p { unsafe { p2l_set_parameter(r, *i, row[k]) } } }
        unsafe { p2l_update(r, 1. / self.fps) };
        let mut c = self.params.len();
        for a in &self.arms { a.pose(r, row[c], row[c + 1]); c += 2; }
        let (ox, oy, tilt, s) = (row[c], row[c + 1], row[c + 2], row[c + 3]);
        let t = tilt.to_radians();
        let (ca, sa) = (t.cos() * s, t.sin() * s);
        let tr = [ca, sa, -sa, ca, ox - (ca * self.foot.0 + sa * self.foot.1), oy - (-sa * self.foot.0 + ca * self.foot.1)];
        let k = (w as f32 / self.frame.0).min(h as f32 / self.frame.1);
        let (dx, dy) = ((w as f32 - self.frame.0 * k) / 2., (h as f32 - self.frame.1 * k) / 2.);
        let tr = [tr[0] * k, tr[1] * k, tr[2] * k, tr[3] * k, tr[4] * k + dx, tr[5] * k + dy];
        for b in rgba.iter_mut() { *b = 0; }
        unsafe { p2l_render(r, rgba.as_mut_ptr(), w, h, tr.as_ptr(), 0) }
    }
}
