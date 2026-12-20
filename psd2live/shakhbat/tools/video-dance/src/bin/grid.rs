extern crate p2l_runtime;
#[path="../ffi.rs"] mod ffi; use ffi::*;
// grid <rig> <side L|R> : رؤوس الذراع لكل زوج (عضد، ساعد) بخطوة 10 درجات
fn main(){ let a:Vec<String>=std::env::args().collect(); let b=std::fs::read(&a[1]).unwrap(); let mut e=vec![0 as std::ffi::c_char;256];
 let r=unsafe{p2l_rig_load(b.as_ptr(),b.len(),e.as_mut_ptr(),256)}; unsafe{p2l_behaviors(r,0)};
 let n=unsafe{p2l_parameter_count(r)}; let ids:Vec<String>=(0..n).map(|i| s(unsafe{p2l_parameter_id(r,i)})).collect();
 let pa=ids.iter().position(|x| *x==format!("ParamArm{}A",a[2])).unwrap() as u32; let pb=ids.iter().position(|x| *x==format!("ParamArm{}B",a[2])).unwrap() as u32;
 let mesh=(0..unsafe{p2l_mesh_count(r)}).find(|&i| s(unsafe{p2l_mesh_id(r,i)})==format!("ArtMeshHandwear{}",a[2])).unwrap();
 for av in (-90..=150).step_by(5) { for bv in (-150..=150).step_by(5) {
  unsafe{p2l_set_parameter(r,pa,av as f32); p2l_set_parameter(r,pb,bv as f32); p2l_update(r,0.02); p2l_update(r,0.02)};
  let m=unsafe{p2l_mesh_vertex_count(r,mesh)} as usize; let v=unsafe{std::slice::from_raw_parts(p2l_mesh_vertices(r,mesh),m*2)};
  println!("{av} {bv} {}", v.iter().map(|x| format!("{:.1}",x)).collect::<Vec<_>>().join(" ")); } } }
