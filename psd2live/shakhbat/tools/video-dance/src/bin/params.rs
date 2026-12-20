extern crate p2l_runtime;
#[path="../ffi.rs"] mod ffi; use ffi::*;
fn main(){ let a:Vec<String>=std::env::args().collect(); let b=std::fs::read(&a[1]).unwrap(); let mut e=vec![0 as std::ffi::c_char;256];
 let r=unsafe{p2l_rig_load(b.as_ptr(),b.len(),e.as_mut_ptr(),256)};
 for i in 0..unsafe{p2l_parameter_count(r)} { let (mut lo,mut hi,mut d)=(0f32,0f32,0f32); unsafe{p2l_parameter_range(r,i,&mut lo,&mut hi,&mut d)}; print!("{} [{} {}] ", s(unsafe{p2l_parameter_id(r,i)}),lo,hi);} }
