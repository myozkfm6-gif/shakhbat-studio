extern crate p2l_runtime;
#[path="../ffi.rs"] mod ffi; use ffi::*;
// probe <rig> <out.ppm> P=V ... : صورة مصغرة بخلفية رمادية لقياس اتجاه كل معامل
fn main(){ let a:Vec<String>=std::env::args().collect(); let b=std::fs::read(&a[1]).unwrap(); let mut e=vec![0 as std::ffi::c_char;256];
 let r=unsafe{p2l_rig_load(b.as_ptr(),b.len(),e.as_mut_ptr(),256)};
 unsafe{p2l_behaviors(r,0)};
 let n=unsafe{p2l_parameter_count(r)}; let ids:Vec<String>=(0..n).map(|i| s(unsafe{p2l_parameter_id(r,i)})).collect();
 for kv in &a[3..] { let (k,v)=kv.split_once('=').unwrap(); let i=ids.iter().position(|x| x==k).expect(k) as u32; unsafe{p2l_set_parameter(r,i,v.parse().unwrap())}; }
 for _ in 0..3 { unsafe{p2l_update(r,0.02)}; }
 let (w,h)=(320u32,380u32); let mut px=vec![0u8;(w*h*4) as usize]; let s=0.25f32; let t=[s,0.,0.,s,0.,60.]; unsafe{p2l_render(r,px.as_mut_ptr(),w,h,t.as_ptr(),0)};
 let mut o=format!("P6 {w} {h} 255\n").into_bytes();
 for p in px.chunks(4){ let al=p[3] as f32/255.; for c in 0..3 { o.push((p[c] as f32 + 200.*(1.-al)).min(255.) as u8); } }
 std::fs::write(&a[2],o).unwrap(); }
