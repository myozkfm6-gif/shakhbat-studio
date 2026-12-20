extern crate p2l_runtime;
mod ffi; use ffi::*;
use std::collections::HashMap;
pub struct Doll { r: *mut H, pidx: HashMap<String,u32>, midx: HashMap<String,u32>, pub w: u32, pub h: u32 }
impl Doll {
    pub fn load(p: &str, w: u32, h: u32) -> Doll {
        let b = std::fs::read(p).unwrap(); let mut e = vec![0 as std::ffi::c_char; 256];
        let r = unsafe { p2l_rig_load(b.as_ptr(), b.len(), e.as_mut_ptr(), 256) }; assert!(!r.is_null());
        let mut pidx = HashMap::new(); for i in 0..unsafe{p2l_parameter_count(r)} { pidx.insert(s(unsafe{p2l_parameter_id(r,i)}), i); }
        let mut midx = HashMap::new(); for i in 0..unsafe{p2l_mesh_count(r)} { midx.insert(s(unsafe{p2l_mesh_id(r,i)}), i); }
        Doll { r, pidx, midx, w, h }
    }
    pub fn set(&mut self, id: &str, v: f32) { let i = self.pidx[id]; unsafe { p2l_set_parameter(self.r, i, v) } }
    pub fn update(&mut self, dt: f32) { unsafe { p2l_update(self.r, dt) } }
    /// rotate + move a mesh's evaluated vertices (canvas px) about a pivot, after the runtime evaluated the pose
    pub fn move_mesh(&mut self, id: &str, pivot: (f32,f32), deg: f32, dx: f32, dy: f32) {
        let i = self.midx[id]; let n = unsafe { p2l_mesh_vertex_count(self.r, i) } as usize;
        let v = unsafe { std::slice::from_raw_parts_mut(p2l_mesh_vertices(self.r, i) as *mut f32, n*2) };
        let (c, sn) = (deg.to_radians().cos(), deg.to_radians().sin());
        for k in 0..n { let x = v[2*k]-pivot.0; let y = v[2*k+1]-pivot.1; v[2*k] = pivot.0 + c*x - sn*y + dx; v[2*k+1] = pivot.1 + sn*x + c*y + dy; }
    }
    /// bend: rotate about the shoulder, then pull the far end by (dx,dy) weighted by distance from the shoulder
    pub fn bend(&mut self, id: &str, pivot: (f32,f32), reach: f32, deg: f32, dx: f32, dy: f32) {
        let i = self.midx[id]; let n = unsafe { p2l_mesh_vertex_count(self.r, i) } as usize;
        let v = unsafe { std::slice::from_raw_parts_mut(p2l_mesh_vertices(self.r, i) as *mut f32, n*2) };
        let (c, sn) = (deg.to_radians().cos(), deg.to_radians().sin());
        for k in 0..n { let x = v[2*k]-pivot.0; let y = v[2*k+1]-pivot.1; let w = ((x*x+y*y).sqrt()/reach).clamp(0.,1.).powf(1.4);
            v[2*k] = pivot.0 + c*x - sn*y + dx*w; v[2*k+1] = pivot.1 + sn*x + c*y + dy*w; }
    }
    pub fn behaviors(&mut self, f: u32) { unsafe { p2l_behaviors(self.r, f) } }
    pub fn render(&mut self, t: [f32;6]) -> Vec<u8> { let mut px = vec![0u8; (self.w*self.h*4) as usize]; unsafe { p2l_render(self.r, px.as_mut_ptr(), self.w, self.h, t.as_ptr(), 0) }; px }
}
pub fn over(px: &[u8], bg: [u8;3]) -> Vec<u8> { // premultiplied RGBA over a flat colour -> RGB
    let mut o = Vec::with_capacity(px.len()/4*3);
    for p in px.chunks(4) { let a = p[3] as u32; for c in 0..3 { o.push((p[c] as u32 + bg[c] as u32 * (255-a) / 255).min(255) as u8); } }
    o
}
fn ppm(path: &str, w: u32, h: u32, rgb: &[u8]) { let mut f = format!("P6\n{w} {h}\n255\n").into_bytes(); f.extend_from_slice(rgb); std::fs::write(path, f).unwrap(); }

fn ease(x: f32) -> f32 { let x = x.clamp(0.,1.); x*x*(3.-2.*x) }
fn seg(t: f32, a: f32, b: f32) -> f32 { ease((t-a)/(b-a)) }
fn heart(rgb: &mut [u8], w: u32, h: u32, cx: f32, cy: f32, size: f32, alpha: f32) {
    if size < 2. || alpha <= 0. { return; }
    let r = size as i32 + 2;
    for py in (cy as i32 - r).max(0)..(cy as i32 + r).min(h as i32) { for px in (cx as i32 - r).max(0)..(cx as i32 + r).min(w as i32) {
        let mut cov = 0.; let mut edge = 0.;
        for sy in 0..3 { for sx in 0..3 {
            let x = (px as f32 + (sx as f32+0.5)/3. - cx) / size * 1.25; let y = -((py as f32 + (sy as f32+0.5)/3. - cy) / size * 1.25) + 0.15;
            let f = (x*x + y*y - 1.).powi(3) - x*x*y*y*y;
            if f <= 0. { cov += 1./9.; let x2 = x*1.12; let y2 = (y-0.04)*1.12; if (x2*x2+y2*y2-1.).powi(3) - x2*x2*y2*y2*y2 > 0. { edge += 1./9.; } }
        }}
        if cov > 0. { let o = ((py as u32*w + px as u32)*3) as usize;
            let col = [255.*(1.-edge) + 255.*edge, 59.*(1.-edge)+255.*edge, 107.*(1.-edge)+255.*edge];
            for c in 0..3 { rgb[o+c] = (rgb[o+c] as f32 * (1.-cov*alpha) + col[c]*cov*alpha) as u8; } }
    }}
}

// ---------- two-bone arm skinning: the shoulder stays glued to the body ----------
type P = (f32, f32);
fn rot(v: P, c: P, deg: f32) -> P { let (co, si) = (deg.to_radians().cos(), deg.to_radians().sin()); let (x, y) = (v.0 - c.0, v.1 - c.1); (c.0 + co*x - si*y, c.1 + si*x + co*y) }
fn ramp(x: f32, a: f32, b: f32) -> f32 { ((x - a) / (b - a)).clamp(0., 1.) }
fn ang(v: P) -> f32 { v.1.atan2(v.0).to_degrees() }
fn len(v: P) -> f32 { v.0.hypot(v.1) }
struct Arm { mesh: String, wu: Vec<f32>, wf: Vec<f32>, s_i: Vec<usize>, e_i: usize, h_i: Vec<usize> }
fn nearest(v: &[f32], p: P, k: usize) -> Vec<usize> { let n = v.len()/2; let mut ix: Vec<usize> = (0..n).collect(); ix.sort_by(|&a, &b| { let da = (v[2*a]-p.0).hypot(v[2*a+1]-p.1); let db = (v[2*b]-p.0).hypot(v[2*b+1]-p.1); da.partial_cmp(&db).unwrap() }); ix.truncate(k); ix }
fn mean(v: &[f32], ix: &[usize]) -> P { let mut s = (0., 0.); for &i in ix { s.0 += v[2*i]; s.1 += v[2*i+1]; } (s.0 / ix.len() as f32, s.1 / ix.len() as f32) }
impl Doll {
    fn verts(&mut self, id: &str) -> &mut [f32] { let i = self.midx[id]; let n = unsafe { p2l_mesh_vertex_count(self.r, i) } as usize; unsafe { std::slice::from_raw_parts_mut(p2l_mesh_vertices(self.r, i) as *mut f32, n*2) } }
    fn center(&mut self, id: &str) -> P { let v = self.verts(id).to_vec(); let ix: Vec<usize> = (0..v.len()/2).collect(); mean(&v, &ix) }
    fn arm(&mut self, id: &str, s: P, e: P, h: P) -> Arm {
        let v = self.verts(id).to_vec(); let n = v.len()/2;
        let (ud, fd) = ((s.0-e.0, s.1-e.1), (h.0-e.0, h.1-e.1)); let (lu, lf) = (len(ud), len(fd));
        let (u, f) = ((ud.0/lu, ud.1/lu), (fd.0/lf, fd.1/lf)); let axis = (-u.0, -u.1);
        let mut wu = vec![0.; n]; let mut wf = vec![0.; n];
        for k in 0..n { let p = (v[2*k], v[2*k+1]);
            let along = (p.0-s.0)*axis.0 + (p.1-s.1)*axis.1; wu[k] = ramp(along, 8., 48.);
            let q = (p.0-e.0, p.1-e.1); let side = q.0*f.0 + q.1*f.1 - (q.0*u.0 + q.1*u.1);
            wf[k] = ramp(side, -6., 14.) * ramp(len(q), 6., 30.).max(ramp(side, 20., 40.)); }
        Arm { mesh: id.into(), wu, wf, s_i: nearest(&v, s, 4), e_i: nearest(&v, e, 1)[0], h_i: nearest(&v, h, 6) }
    }
    /// pose an arm: th1 turns the whole arm at the shoulder, th2 bends the forearm at the elbow
    fn pose_arm(&mut self, a: &Arm, th1: f32, th2: f32) {
        let v = self.verts(&a.mesh); let s = mean(v, &a.s_i); let e = (v[2*a.e_i], v[2*a.e_i+1]);
        for k in 0..v.len()/2 { let p = (v[2*k], v[2*k+1]);
            let pu = rot(p, s, th1); let pf = rot(rot(p, e, th2), s, th1);
            let o = (p.0 + (pu.0-p.0)*a.wu[k], p.1 + (pu.1-p.1)*a.wu[k]);
            let o = (o.0 + (pf.0-o.0)*a.wf[k], o.1 + (pf.1-o.1)*a.wf[k]);
            v[2*k] = o.0; v[2*k+1] = o.1; }
    }
    /// two-bone IK: angles that put the hand on `t` (current pose), keeping the elbow bending the same way
    fn ik(&mut self, a: &Arm, t: P) -> (f32, f32) {
        let v = self.verts(&a.mesh); let s = mean(v, &a.s_i); let e = (v[2*a.e_i], v[2*a.e_i+1]); let h = mean(v, &a.h_i);
        let (l1, l2) = (len((e.0-s.0, e.1-s.1)), len((h.0-e.0, h.1-e.1)));
        let d = len((t.0-s.0, t.1-s.1)).clamp((l1-l2).abs() + 1., l1 + l2 - 1.);
        let bend = { let c = (e.0-s.0)*(h.1-e.1) - (e.1-s.1)*(h.0-e.0); if c >= 0. { 1. } else { -1. } };
        let a1 = ((l1*l1 + d*d - l2*l2) / (2.*l1*d)).clamp(-1., 1.).acos().to_degrees();
        let base = ang((t.0-s.0, t.1-s.1)); let e_new_ang = base - bend * a1;
        let th1 = e_new_ang - ang((e.0-s.0, e.1-s.1));
        let e2 = rot(e, s, th1); let hf = rot(h, s, th1);
        let th2 = ang((t.0-e2.0, t.1-e2.1)) - ang((hf.0-e2.0, hf.1-e2.1));
        (wrap(th1), wrap(th2))
    }
}
fn wrap(a: f32) -> f32 { let mut a = a; while a > 180. { a -= 360.; } while a < -180. { a += 360.; } a }

// a dance pose: every value is blended between the four sections and the kiss
#[derive(Clone, Copy, Default)]
struct Pose { bz: f32, bx: f32, by: f32, lean: f32, ax: f32, ay: f32, az: f32, bustx: f32, busty: f32, eyes_closed: f32, smile: f32, sing: f32,
    l1: f32, l2: f32, r1: f32, r2: f32, sway: f32, lift: f32, tilt: f32, tail: f32 }
macro_rules! lerp_pose { ($a:expr, $b:expr, $w:expr, $($f:ident),*) => { Pose { $($f: $a.$f + ($b.$f - $a.$f) * $w),* } } }
fn mix(a: Pose, b: Pose, w: f32) -> Pose { lerp_pose!(a, b, w, bz, bx, by, lean, ax, ay, az, bustx, busty, eyes_closed, smile, sing, l1, l2, r1, r2, sway, lift, tilt, tail) }
fn add(a: Pose, b: Pose, w: f32) -> Pose { let z = Pose::default(); let d = mix(z, b, w); lerp_pose!(a, Pose { bz: a.bz + d.bz, bx: a.bx + d.bx, by: a.by + d.by, lean: a.lean + d.lean, ax: a.ax + d.ax, ay: a.ay + d.ay, az: a.az + d.az, bustx: a.bustx + d.bustx, busty: a.busty + d.busty, eyes_closed: a.eyes_closed + d.eyes_closed, smile: a.smile + d.smile, sing: a.sing + d.sing, l1: a.l1 + d.l1, l2: a.l2 + d.l2, r1: a.r1 + d.r1, r2: a.r2 + d.r2, sway: a.sway + d.sway, lift: a.lift + d.lift, tilt: a.tilt + d.tilt, tail: a.tail + d.tail }, 1.0, bz, bx, by, lean, ax, ay, az, bustx, busty, eyes_closed, smile, sing, l1, l2, r1, r2, sway, lift, tilt, tail) }
const TAU: f32 = std::f32::consts::TAU;
fn sn(t: f32, period: f32, ph: f32) -> f32 { (TAU * (t / period + ph)).sin() }
fn snap(x: f32) -> f32 { x.signum() * x.abs().powf(0.55) } // snappy swing for the hair toss

// right hand (image left) resting on the hip
const R_HIP: (f32, f32) = (-14., -32.);

/// 1) هز الكتوف — fast shoulder shimmy, one hand on the hip, the raised hand turning at the wrist
fn shimmy(t: f32) -> Pose { let f = sn(t, 1./7., 0.);
    Pose { bz: 3.5*f, bustx: 0.9*f, busty: 0.3*sn(t, 1./7., 0.25), bx: 5.*sn(t, 1.5, 0.), ax: 6.*sn(t, 1.5, 0.), az: 7.*sn(t, 1.5, 0.1) + 1.5*f, ay: 3.,
        eyes_closed: 0.35, smile: 1., sing: 0.25*sn(t, 0.5, 0.).max(0.), l1: -6. + 3.*sn(t, 1.5, 0.), l2: 14.*sn(t, 0.5, 0.), r1: R_HIP.0, r2: R_HIP.1,
        sway: 10.*sn(t, 1.5, 0.), lift: -4.*sn(t, 0.25, 0.).abs(), tilt: 0.6*f, tail: 0.6*sn(t, 0.5, 0.), ..Default::default() } }
/// 2) الهچع — big side-to-side head tosses, the hair flying, eyes shut, arms open
fn hachaa(t: f32) -> Pose { let s = snap(sn(t, 1.0, 0.));
    Pose { az: 26.*s, ax: 16.*s, ay: -4. + 6.*sn(t, 0.5, 0.).abs(), bz: 8.*s, bx: 4.*s, bustx: 0.5*s, busty: 0.4*sn(t, 0.5, 0.),
        eyes_closed: 0.92, smile: 1., sing: 0.2, l1: -10. - 6.*s, l2: 10. + 10.*s, r1: 10. + 8.*s, r2: 8.,
        sway: 16.*s, lift: -10.*sn(t, 0.5, 0.).abs(), tilt: 3.*s, tail: 0.9*s, ..Default::default() } }
/// 3) الچوبي — stomping hops on the beat, side steps, both arms swinging together
fn chobi(t: f32) -> Pose { let beat = (t / 0.5).fract(); let hop = (std::f32::consts::PI * beat).sin().powi(2); let land = (1. - beat * 4.).max(0.);
    let step = { let k = (t / 2.0).fract(); if k < 0.5 { -1. + 4.*k } else { 3. - 4.*k } }; // triangle: steps left then right
    let arm = sn(t, 1.0, 0.);
    Pose { lift: -46.*hop, by: -7.*land + 3.*hop, lean: 5., ay: 6.*hop - 3., az: 7.*arm, ax: 10.*step, bz: 5.*arm, bx: 7.*step, busty: hop*1.6 - 0.8, bustx: 0.3*arm,
        eyes_closed: 0.3, smile: 1., sing: 0.45*hop, l1: 8.*arm, l2: -10. + 18.*arm, r1: 10.*arm, r2: 16.*arm,
        sway: 70.*step, tilt: 2.*arm, tail: 1.0*arm, ..Default::default() } }
/// 4) الردح بالمنديل — slow hip figure-eight, rolling head, the raised hand twirling like a handkerchief
fn radh(t: f32) -> Pose { let a = sn(t, 2.0, 0.); let b = sn(t, 2.0, 0.25);
    Pose { bx: 10.*a, bz: 9.*b, az: 14.*sn(t, 2.0, 0.5), ax: 14.*a, ay: 4.*b, bustx: 0.6*a, busty: 0.3*b, lean: 2.*b,
        eyes_closed: 0.6, smile: 1., sing: 0.15*sn(t, 1.0, 0.).max(0.), l1: -10. + 4.*a, l2: 6. + 16.*sn(t, 0.66, 0.), r1: R_HIP.0, r2: R_HIP.1,
        sway: 34.*a, lift: -8.*b.abs(), tilt: 3.*b, tail: 0.8*a, ..Default::default() } }

fn main() {
    let a: Vec<String> = std::env::args().collect();
    if a.get(3).map(|s| s == "ref").unwrap_or(false) { return ref_main(&a); }
    let (w, h) = (720u32, 1280u32); let fps = 30.; let frames = 450;
    let mut d = Doll::load(&a[1], w, h); d.behaviors(0);
    let out = &a[2]; let bg = [255u8, 140, 26];
    let only: Option<Vec<usize>> = a.get(3).map(|s| s.split(',').map(|x| x.parse().unwrap()).collect());
    d.update(1. / fps);
    let arm_l = d.arm("ArtMeshHandwearL", (722., 412.), (748., 548.), (818., 425.));
    let arm_r = d.arm("ArtMeshHandwearR", (578., 418.), (518., 558.), (405., 628.));
    let mouth_rest = (630., 340.);
    let mut prev_l = (0f32, 0f32);
    for f in 0..frames {
        let t = f as f32 / fps;
        // section weights (cross-fades of 0.4 s)
        let w1 = 1. - seg(t, 2.9, 3.3); let w2 = seg(t, 2.9, 3.3) * (1. - seg(t, 6.0, 6.4));
        let w3 = seg(t, 6.0, 6.4) * (1. - seg(t, 9.0, 9.4)); let w4 = seg(t, 9.0, 9.4) * (1. - seg(t, 12.0, 12.4));
        let z = Pose::default();
        let mut p = z; for (wk, pk) in [(w1, shimmy(t)), (w2, hachaa(t)), (w3, chobi(t)), (w4, radh(t))] { if wk > 0. { p = add(p, pk, wk); } }
        let kiss = seg(t, 12.0, 12.4);
        // the kiss: calm body, right hand on the hip
        let calm = Pose { smile: 1., r1: R_HIP.0, r2: R_HIP.1, ay: 2., az: -8., ..Default::default() };
        p = add(p, calm, kiss);
        d.set("ParamBodyAngleZ", p.bz.clamp(-10., 10.)); d.set("ParamBodyAngleX", p.bx.clamp(-10., 10.)); d.set("ParamBodyAngleY", p.by.clamp(-10., 10.));
        d.set("ParamBodyLean", p.lean.clamp(-10., 10.));
        d.set("ParamAngleX", p.ax); d.set("ParamAngleZ", p.az - 10. * seg(t, 12.5, 13.0) * (1. - seg(t, 13.5, 14.0)));
        d.set("ParamAngleY", p.ay + 4. * seg(t, 13.5, 13.9));
        d.set("ParamBustX", p.bustx.clamp(-1., 1.)); d.set("ParamBustY", p.busty.clamp(-1., 1.));
        d.set("ParamBreath", 0.5 + 0.5 * sn(t, 3., 0.));
        let blink = { let b = (t / 2.7).fract() * 2.7; if b < 0.12 { 1. - (b / 0.06 - 1.).abs() } else { 0. } };
        let wink = seg(t, 12.7, 13.0) * (1. - seg(t, 14.6, 15.0));
        let open = (1. - blink) * (1. - p.eyes_closed.clamp(0., 1.));
        d.set("ParamEyeLOpen", open * (1. - wink)); d.set("ParamEyeROpen", open * (1. - 0.25 * seg(t, 12.5, 13.0) * (1. - seg(t, 13.5, 13.9))));
        d.set("ParamEyeLSmile", (p.smile * (1. - kiss) + wink).min(1.)); d.set("ParamEyeRSmile", (p.smile * (1. - kiss) + 0.8 * seg(t, 13.6, 14.0)).min(1.));
        d.set("ParamBrowLY", 0.3 * p.smile * (1. - kiss) + 0.3 * seg(t, 13.6, 14.0)); d.set("ParamBrowRY", 0.3 * p.smile * (1. - kiss) + 0.3 * seg(t, 13.6, 14.0));
        let pucker = seg(t, 12.4, 12.9) * (1. - seg(t, 13.45, 13.7));
        d.set("ParamMouthForm", 1. - pucker);
        d.set("ParamMouthOpenY", p.sing * (1. - kiss) + 0.35 * seg(t, 13.5, 13.75) * (1. - seg(t, 14.2, 14.6)));
        d.set("ParamMouthFunnel", pucker); d.set("ParamMouthPuckerWiden", -pucker);
        d.set("ParamCheek", 0.4 + 0.6 * seg(t, 12.4, 13.0));
        for (k, ph) in [("ParamPartAnimalTail11", 0.), ("ParamPartAnimalTail12", 0.12), ("ParamPartAnimalTail13", 0.24)] { d.set(k, (p.tail * (1. - 0.6*kiss) + 0.3 * kiss * sn(t, 1.2, -ph)).clamp(-1., 1.)); }
        d.update(1. / fps);   // the runtime evaluates the pose and runs hair/cloth physics
        // arms: the dance angles; for the kiss the left hand goes to the lips (IK), then throws the kiss out
        let (mut l1, mut l2) = (p.l1, p.l2);
        let to_mouth = seg(t, 12.4, 12.95) * (1. - seg(t, 13.45, 13.75));
        if to_mouth > 0. {
            let m = d.center("ArtMeshMouth"); let m = if m.0.is_finite() { m } else { mouth_rest };
            let (i1, i2) = d.ik(&arm_l, (m.0 + 18., m.1 + 14.));
            l1 += (i1 - l1) * to_mouth; l2 += (i2 - l2) * to_mouth;
        }
        let throw_out = seg(t, 13.45, 13.75) * (1. - seg(t, 14.5, 15.0));
        l1 += -14. * throw_out; l2 += 34. * throw_out;
        prev_l = (l1, l2);
        d.pose_arm(&arm_l, l1, l2); d.pose_arm(&arm_r, p.r1, p.r2);
        if let Some(o) = &only { if !o.contains(&f) { continue; } }
        // camera: hops, sways and tilts with the dance
        let s = 0.98; let ang_ = p.tilt.to_radians(); let (ca, sa) = (ang_.cos() * s, ang_.sin() * s);
        let foot = (650., 1190.); let (ox, oy) = (w as f32 / 2. + p.sway, 1240. + p.lift);
        let tr = [ca, sa, -sa, ca, ox - (ca*foot.0 + sa*foot.1), oy - (-sa*foot.0 + ca*foot.1)];
        let px_ = d.render(tr);
        let mut rgb = over(&px_, bg);
        let mm = d.center("ArtMeshMouth");
        let mo = (tr[0]*mm.0 + tr[2]*mm.1 + tr[4], tr[1]*mm.0 + tr[3]*mm.1 + tr[5]);
        for (i, start) in [13.62f32, 13.82, 14.05].iter().enumerate() {
            let k = (t - start) / 1.3; if k <= 0. || k >= 1. { continue; }
            let dir = [(1.0f32, -0.55f32), (0.6, -1.0), (1.3, -0.15)][i];
            let x = mo.0 + 30. + dir.0 * 260. * k; let y = mo.1 + dir.1 * 240. * k + 18. * (k * 9.).sin();
            heart(&mut rgb, w, h, x, y, 18. + 70. * k * (1. - 0.3 * i as f32), (1. - ((k - 0.7) / 0.3).max(0.)).min(k * 6.));
        }
        ppm(&format!("{out}/f{f:04}.ppm"), w, h, &rgb);
    }
    let _ = prev_l;
}

fn w180(a: f32) -> f32 { wrap(a) }
fn w90(a: f32) -> f32 { let a = wrap(a); if a > 90. { a - 180. } else if a < -90. { a + 180. } else { a } }
/// copy a dance from a reference video: tracks.csv holds, per frame, the arm/head/body angles read by MediaPipe
fn ref_main(a: &[String]) {
    let (w, h) = (720u32, 1280u32); let fps = 24.;
    let rows: Vec<Vec<f32>> = std::fs::read_to_string(&a[4]).unwrap().lines().map(|l| l.split_whitespace().map(|x| x.parse().unwrap()).collect()).collect();
    let only: Option<Vec<usize>> = a.get(5).map(|s| s.split(',').map(|x| x.parse().unwrap()).collect());
    let sx: f32 = std::env::var("SX").ok().and_then(|v| v.parse().ok()).unwrap_or(1.);   // sign checks for the head/body
    let mut d = Doll::load(&a[1], w, h); d.behaviors(0); let out = &a[2]; let bg = [255u8, 140, 26];
    d.update(1. / fps);
    let arm_l = d.arm("ArtMeshHandwearL", (722., 412.), (748., 548.), (818., 425.));
    let arm_r = d.arm("ArtMeshHandwearR", (578., 418.), (518., 558.), (405., 628.));
    let (lu0, lf0) = (ang((26., 136.)), ang((70., -123.))); let (ru0, rf0) = (ang((-60., 140.)), ang((-113., 70.)));
    let n = rows.len();
    let names = ["ParamAngleZ","ParamAngleX","ParamAngleY","ParamBodyAngleZ","ParamBodyAngleX","ParamBodyAngleY","ParamBreath","ParamEyeLOpen","ParamEyeROpen","ParamEyeLSmile","ParamEyeRSmile","ParamMouthForm","ParamMouthOpenY","ParamCheek","ParamBustY","ParamPartAnimalTail11","ParamPartAnimalTail12","ParamPartAnimalTail13"];
    let mut file = String::new();
    file += "p2ldance 1\n# رقصة منقولة من فيديو مرجعي بالهيكل (MediaPipe)، فريم بفريم\nname رقصة الفيديو\nfps 24\nframe 720 1280\nfoot 650 1190\n";
    file += "arm ArtMeshHandwearL 722 412 748 548 818 425\narm ArtMeshHandwearR 578 418 518 558 405 628\n";
    file += &format!("params {}\n", names.join(" "));
    let mut vals: Vec<f32> = Vec::new();
    for f in 0..n {
        let mut cur: std::collections::HashMap<&str, f32> = std::collections::HashMap::new();
        macro_rules! set { ($k:expr, $v:expr) => {{ let v: f32 = $v; cur.insert($k, v); d.set($k, v); }} }
        let r = &rows[f]; let t = f as f32 / fps;
        // columns: shot lu lf ru rf roll yaw pitch sroll syaw turn dx dy lean
        let (lu, lf, ru, rf, roll, yaw, pitch, sroll, syaw, turn, dx, dy, lean) = (r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], r[10], r[11], r[12], r[13]);
        let headz = w90(roll); let bodyz = w90(sroll);
        set!("ParamAngleZ", (-headz * sx).clamp(-30., 30.));
        set!("ParamAngleX", (yaw * 42. * sx).clamp(-30., 30.));
        set!("ParamAngleY", (-(pitch - 0.15) * 40.).clamp(-20., 20.));
        set!("ParamBodyAngleZ", (-bodyz * 0.8 * sx).clamp(-10., 10.));
        set!("ParamBodyAngleX", (turn.min(0.7) / 0.7 * 10. * syaw.signum() * sx).clamp(-10., 10.));
        set!("ParamBodyAngleY", (-dy * 60.).clamp(-10., 10.));
        set!("ParamBreath", 0.5 + 0.5 * sn(t, 3., 0.));
        let laugh = seg(t, 12.6, 13.0);
        let blink = { let b = (t / 3.1).fract() * 3.1; if b < 0.12 { 1. - (b / 0.06 - 1.).abs() } else { 0. } };
        let open = (1. - blink) * (1. - 0.75 * laugh);
        set!("ParamEyeLOpen", open); set!("ParamEyeROpen", open);
        set!("ParamEyeLSmile", 0.5 + 0.5 * laugh); set!("ParamEyeRSmile", 0.5 + 0.5 * laugh);
        set!("ParamMouthForm", 1.);
        set!("ParamMouthOpenY", 0.15 + laugh * (0.55 + 0.3 * sn(t, 0.22, 0.).abs()));
        set!("ParamCheek", 0.4 + 0.5 * laugh);
        set!("ParamBustY", (dy * 8.).clamp(-1., 1.));
        let tail = (bodyz / 10.).clamp(-1., 1.);
        for (k, ph) in [("ParamPartAnimalTail11", 0.), ("ParamPartAnimalTail12", 0.12), ("ParamPartAnimalTail13", 0.24)] { d.set(k, (0.5 * tail + 0.4 * sn(t, 1.2, -ph)).clamp(-1., 1.)); }
        d.update(1. / fps);
        let rec: Vec<f32> = names.iter().map(|k| *cur.get(*k).unwrap_or(&0.)).collect();
        let l1 = w180(lu - lu0); let l2 = w180(lf - lf0 - l1);
        let r1 = w180(ru - ru0); let r2 = w180(rf - rf0 - r1);
        d.pose_arm(&arm_l, l1, l2); d.pose_arm(&arm_r, r1, r2);
        let s = 0.80; let tilt_deg = (-lean).clamp(-12., 12.) * 0.7; let tilt = tilt_deg.to_radians(); let (ca, sa) = (tilt.cos() * s, tilt.sin() * s);
        let foot = (650., 1190.); let (ox, oy) = (w as f32 / 2., 1190.); let _ = (dx, dy); // واقفة بمكانها: بدون تنقّل يمين ويسار ولا نطّ
        file += "f"; for v in rec.iter().chain([l1, l2, r1, r2, ox, oy, tilt_deg, s].iter()) { file += &format!(" {:.3}", v); } file += "\n";
        vals.clear();
        if std::env::var("DBG").is_ok() && f % 25 == 0 { let c = d.center("ArtMeshFootwear"); let b = d.center("ArtMeshTopwear"); eprintln!("{f} foot {:.0},{:.0} top {:.0},{:.0}", c.0, c.1, b.0, b.1); }
        if let Some(o) = &only { if !o.contains(&f) { continue; } }
        let tr = [ca, sa, -sa, ca, ox - (ca*foot.0 + sa*foot.1), oy - (-sa*foot.0 + ca*foot.1)];
        let px_ = d.render(tr); let rgb = over(&px_, bg);
        ppm(&format!("{out}/f{f:04}.ppm"), w, h, &rgb);
    }
    if let Ok(p) = std::env::var("DANCE_OUT") { std::fs::write(p, file).unwrap(); }
}
