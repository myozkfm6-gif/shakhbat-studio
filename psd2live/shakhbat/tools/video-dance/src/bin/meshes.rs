extern crate p2l_runtime;
#[path="../ffi.rs"] mod ffi; use ffi::*;
fn main(){ let a:Vec<String>=std::env::args().collect(); let b=std::fs::read(&a[1]).unwrap(); let mut e=vec![0 as std::ffi::c_char;256];
 let r=unsafe{p2l_rig_load(b.as_ptr(),b.len(),e.as_mut_ptr(),256)}; unsafe{p2l_update(r,0.03)};
 for i in 0..unsafe{p2l_mesh_count(r)} { let n=unsafe{p2l_mesh_vertex_count(r,i)} as usize; let v=unsafe{std::slice::from_raw_parts(p2l_mesh_vertices(r,i),n*2)};
  let (mut x0,mut y0,mut x1,mut y1)=(1e9f32,1e9f32,-1e9f32,-1e9f32); for k in 0..n {x0=x0.min(v[2*k]);x1=x1.max(v[2*k]);y0=y0.min(v[2*k+1]);y1=y1.max(v[2*k+1]);}
  println!("{} {} {:.0} {:.0} {:.0} {:.0}", s(unsafe{p2l_mesh_id(r,i)}), n, x0,y0,x1,y1); } }
