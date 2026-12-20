use std::ffi::{c_char, CStr};
#[repr(C)] pub struct H { _p: [u8; 0] }
extern "C" {
    pub fn p2l_rig_load(b: *const u8, n: usize, e: *mut c_char, cap: usize) -> *mut H;
    pub fn p2l_canvas(r: *const H, w: *mut f32, h: *mut f32);
    pub fn p2l_parameter_count(r: *const H) -> u32;
    pub fn p2l_parameter_id(r: *const H, i: u32) -> *const c_char;
    pub fn p2l_parameter_range(r: *const H, i: u32, lo: *mut f32, hi: *mut f32, d: *mut f32) -> bool;
    pub fn p2l_set_parameter(r: *mut H, i: u32, v: f32);
    pub fn p2l_update(r: *mut H, dt: f32);
    pub fn p2l_behaviors(r: *mut H, flags: u32);
    pub fn p2l_render(r: *mut H, rgba: *mut u8, w: u32, h: u32, t: *const f32, flags: u32) -> bool;
    pub fn p2l_mesh_count(r: *const H) -> u32;
    pub fn p2l_mesh_id(r: *const H, i: u32) -> *const c_char;
    pub fn p2l_mesh_vertex_count(r: *const H, i: u32) -> u32;
    pub fn p2l_mesh_vertices(r: *const H, i: u32) -> *const f32;
}
pub fn s(p: *const c_char) -> String { if p.is_null() { String::new() } else { unsafe { CStr::from_ptr(p) }.to_string_lossy().into_owned() } }
