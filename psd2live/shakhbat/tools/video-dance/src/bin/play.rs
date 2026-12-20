extern crate p2l_runtime;
// play <rig> <dance> <outdir> : يشغّل ملف .p2ldance بنفس مشغّل التطبيق (dance.rs) ويكتب الفريمات بخلفية برتقالية
#[path="../../../../p2l-jni/src/dance.rs"] mod dance;
extern "C" { fn p2l_rig_load(b: *const u8, n: usize, e: *mut std::ffi::c_char, cap: usize) -> *mut dance::Rig; }
fn main(){ let a:Vec<String>=std::env::args().collect(); let b=std::fs::read(&a[1]).unwrap(); let mut e=vec![0 as std::ffi::c_char;256];
 let r=unsafe{p2l_rig_load(b.as_ptr(),b.len(),e.as_mut_ptr(),256)};
 let mut d=dance::Dance::parse(&std::fs::read_to_string(&a[2]).unwrap()).unwrap(); d.bind(r).unwrap();
 let (w,h)=(720u32,1280u32); let mut px=vec![0u8;(w*h*4) as usize];
 for f in 0..d.frames(){ d.step(r,f,&mut px,w,h);
  let mut o=format!("P6 {w} {h} 255\n").into_bytes(); let hl=o.len(); let bg=[255f32,140.,26.];
  for p in px.chunks(4){ let al=p[3] as f32/255.; for c in 0..3 { o.push((p[c] as f32 + bg[c]*(1.-al)).min(255.) as u8); } }
  use std::io::Write; std::io::stdout().write_all(&o[hl..]).unwrap(); } }
