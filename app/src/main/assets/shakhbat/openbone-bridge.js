// جسر شخبط ↔ محرر OpenBone الأصلي. ينحقن قبل كود المحرر بدون تعديل ملفاته.
// 1) أي تنزيل (حفظ مشروع، تصدير صورة/فيديو) يروح للتطبيق: المشاريع لمكتبة الغرفة، والوسائط لمعرض الشخابيط والهاتف.
// 2) فتح مشروع أو مثال مرسل من الغرفة.
// 3) طبقة تعريب للواجهة (النصوص الظاهرة فقط؛ المعرفات والملفات ما تتغير). تنطفي من زر اللغة.
(function () {
  "use strict";
  var B = window.ShakhbatBridge;
  if (!B) return;

  function toB64(blob, cb) {
    var r = new FileReader();
    r.onload = function () { var s = String(r.result); cb(s.slice(s.indexOf(",") + 1)); };
    r.onerror = function () { B.error("read failed"); };
    r.readAsDataURL(blob);
  }
  function sendUrl(url, name) {
    fetch(url).then(function (res) { return res.blob(); }).then(function (blob) {
      toB64(blob, function (b64) { B.save(name || "openbone-export", blob.type || "", b64); });
    }).catch(function (e) { B.error(String(e)); });
  }

  // ── التنزيلات ──
  var click = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    if (this.hasAttribute("download") && /^(blob:|data:)/.test(this.href)) { sendUrl(this.href, this.getAttribute("download")); return; }
    return click.apply(this, arguments);
  };
  document.addEventListener("click", function (e) {
    var a = e.target && e.target.closest ? e.target.closest("a[download]") : null;
    if (a && /^(blob:|data:)/.test(a.href)) { e.preventDefault(); sendUrl(a.href, a.getAttribute("download")); }
  }, true);
  var open = window.open;
  window.open = function (url) {
    if (typeof url === "string" && /^blob:/.test(url)) { sendUrl(url, "openbone-export"); return null; }
    if (typeof url === "string" && /^https?:/.test(url)) { B.openLink(url); return null; }
    return open.apply(window, arguments);
  };

  // ── فتح مشروع من الغرفة: نسوي «إسقاط ملف» مثل ما المحرر يستقبله ──
  window.__shakhbatOpen = function (name, b64) {
    try {
      var bin = atob(b64), u = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i);
      var f = new File([u], name, { type: "application/octet-stream" });
      var dt = new DataTransfer(); dt.items.add(f);
      window.dispatchEvent(new DragEvent("drop", { dataTransfer: dt, bubbles: true, cancelable: true }));
      return true;
    } catch (e) { B.error(String(e)); return false; }
  };

  // ── التعريب ──
  var AR = {
    "Cancel": "إلغاء", "Open": "فتح", "Save": "حفظ", "Save as…": "حفظ باسم…", "Export": "تصدير", "Import": "استيراد", "File": "ملف",
    "Edit": "تعديل", "View": "عرض", "Help": "مساعدة", "Undo": "تراجع", "Redo": "إعادة", "Delete": "حذف", "Duplicate": "تكرار",
    "Rename": "إعادة تسمية", "Remove": "إزالة", "Add": "إضافة", "Done": "تم", "Close": "إغلاق", "Copy": "نسخ", "Paste": "لصق",
    "Name": "الاسم", "Animation": "الحركة", "Animations": "الحركات", "New animation": "حركة جديدة", "No animations": "ما بيه حركات",
    "No animations yet": "ما بيه حركات بعد", "Current animation": "الحركة الحالية", "Animate": "تحريك", "Setup": "الإعداد",
    "Setup pose": "الوضعية الأساسية", "Bones": "العظام", "Bone": "عظمة", "Skins": "الأزياء", "Skin": "زي", "Default skin": "الزي الافتراضي",
    "Default": "افتراضي", "Images": "الصور", "Image": "صورة", "Sounds": "الأصوات", "Sound": "صوت", "Audio": "الصوت", "Fonts": "الخطوط",
    "Events": "الأحداث", "Event log": "سجل الأحداث", "No events yet": "ما بيه أحداث بعد", "Constraints": "القيود", "IK constraint": "قيد IK",
    "Path constraint": "قيد مسار", "Physics constraint": "قيد فيزياء", "Particles": "الجزيئات", "Poses": "الوضعيات", "Bindings": "الروابط",
    "Input": "مدخل", "New input": "مدخل جديد", "New state machine": "آلة حالة جديدة", "State": "الحالة", "Add state": "إضافة حالة",
    "Select a state or transition.": "اختار حالة أو انتقال.", "Interactivity": "التفاعل", "Player": "المشغّل", "Playback": "التشغيل",
    "Play once": "تشغيل مرة", "Loop": "تكرار", "Loop forever": "تكرار دائم", "Speed": "السرعة", "Frames": "الإطارات", "No frames": "ما بيه إطارات",
    "Next frame": "الإطار التالي", "Previous frame": "الإطار السابق", "Remove frame": "حذف الإطار", "Add a key": "إضافة مفتاح",
    "Key curve": "منحنى المفتاح", "Ease": "تنعيم", "Linear": "خطي", "Step": "قفزة", "Preview": "معاينة", "Output": "المخرج", "Size": "الحجم",
    "Mode": "الوضع", "Background": "الخلفية", "Display": "العرض", "Show": "إظهار", "Look": "المظهر", "Move": "تحريك", "Pen": "قلم",
    "Brush": "فرشاة", "Strength": "القوة", "Radius": "نصف القطر", "Smoothing": "تنعيم", "Grid size": "حجم الشبكة", "Snap to": "التصاق بـ",
    "Text": "نص", "Notes": "ملاحظات", "Examples": "الأمثلة", "Credits": "الحقوق", "Changelog": "سجل التغييرات", "Keyboard shortcuts": "اختصارات لوحة المفاتيح",
    "Report a problem": "بلّغ عن مشكلة", "Source on GitHub": "المصدر على GitHub", "Connect an AI agent": "ربط وكيل ذكاء اصطناعي",
    "Disconnect": "قطع الاتصال", "Animate from video": "تحريك من فيديو", "Body movement": "حركة الجسم", "Hips stay still": "الورك ثابت",
    "Retarget": "نقل الحركة", "Reverse": "عكس", "Replace": "استبدال", "Mapping": "الربط", "Limits": "الحدود", "Handles": "المقابض",
    "Draw order": "ترتيب الرسم", "Texture atlas": "أطلس الصور", "Texture settings": "إعدادات الصور", "Sprite sheet": "ورقة إطارات",
    "Target bone": "العظمة الهدف", "Constrained bones": "العظام المقيدة", "Bind to bones": "ربط بالعظام", "Paint weights with a brush": "رسم الأوزان بالفرشاة",
    "All": "الكل", "None": "لا شيء", "Skip": "تخطي", "Finish": "إنهاء", "Direct": "مباشر", "Front": "أمام", "Fire": "إطلاق", "Log": "السجل",
    "Page": "صفحة", "Mode:": "الوضع:", "Editing is locked": "التعديل مقفول", "Preview unavailable": "المعاينة غير متاحة",
    "Delete timeline": "حذف الخط الزمني", "Click or drag to seek": "اضغط أو اسحب للتنقل", "Double-click to rename": "ضغطتين لإعادة التسمية",
    "Drag to change": "اسحب للتغيير", "Document": "المستند", "Master": "الرئيسي", "Emission": "الانبعاث", "New event": "حدث جديد",
    "New script": "سكربت جديد", "New empty skin": "زي فارغ جديد", "Extra skins": "أزياء إضافية", "Quick pick": "اختيار سريع",
    "Same name": "نفس الاسم", "Same names": "نفس الأسماء", "Imported": "مستورد", "Into": "إلى", "Start at": "يبدأ من", "On complete": "عند الانتهاء",
    "Exit time": "وقت الخروج", "Blend input": "مدخل المزج", "Key not found.": "المفتاح ما موجود.", "Scale moves": "تكبير الحركة",
    "Settings": "الإعدادات", "Tools": "الأدوات", "Select": "تحديد", "Rotate": "لف", "Scale": "تكبير", "Translate": "إزاحة", "Create": "إنشاء",
    "Weights": "الأوزان", "Mesh": "شبكة", "Slots": "الفتحات", "Slot": "فتحة", "Hierarchy": "الهيكل", "Timeline": "الخط الزمني",
    "Inspector": "الخصائص", "Properties": "الخصائص", "Assets": "الأصول", "Library": "المكتبة", "Project": "المشروع", "New project": "مشروع جديد",
    "Open…": "فتح…", "Save…": "حفظ…", "Export…": "تصدير…", "Import…": "استيراد…", "Play": "تشغيل", "Pause": "إيقاف مؤقت", "Stop": "إيقاف",
    "Auto key": "مفتاح تلقائي", "Onion skin": "قشر البصل", "Ghosts": "الأشباح", "Color": "اللون", "Colour": "اللون", "Opacity": "الشفافية",
    "Visible": "ظاهر", "Hidden": "مخفي", "Locked": "مقفول", "Width": "العرض", "Height": "الارتفاع", "Rotation": "الدوران", "Position": "الموضع",
    "Length": "الطول", "Parent": "الأب", "Children": "الأبناء", "Search": "بحث", "Filter": "تصفية", "Zoom": "تكبير", "Fit": "ملاءمة",
    "Reset": "إعادة ضبط", "Apply": "تطبيق", "OK": "تمام", "Yes": "نعم", "No": "لا", "Back": "رجوع", "Next": "التالي", "Previous": "السابق"
  };
  if (window.__OB_AR) for (var k in window.__OB_AR) if (!AR[k]) AR[k] = window.__OB_AR[k];
  var on = (function () { try { return localStorage.getItem("shakhbat.lang") !== "en"; } catch (e) { return true; } })();
  var orig = new WeakMap();
  function tr(node) {
    if (node.nodeType === 3) {
      var raw = node.nodeValue, t = raw.trim();
      if (!t) return;
      if (on && AR[t]) { if (!orig.has(node)) orig.set(node, raw); node.nodeValue = raw.replace(t, AR[t]); }
      else if (!on && orig.has(node)) { node.nodeValue = orig.get(node); orig.delete(node); }
      return;
    }
    if (node.nodeType !== 1 || node.tagName === "SCRIPT" || node.tagName === "STYLE" || node.isContentEditable) return;
    if (node.tagName === "INPUT" || node.tagName === "TEXTAREA") { // ما نلمس قيم الحقول (أسماء عظام وغيرها)
      var ph = node.getAttribute("placeholder"); if (on && ph && AR[ph]) node.setAttribute("placeholder", AR[ph]); return;
    }
    ["title", "aria-label"].forEach(function (a) {
      var v = node.getAttribute(a), k = "data-sh-" + a;
      if (on && v && AR[v]) { node.setAttribute(k, v); node.setAttribute(a, AR[v]); }
      else if (!on && node.hasAttribute(k)) { node.setAttribute(a, node.getAttribute(k)); node.removeAttribute(k); }
    });
    for (var c = node.firstChild; c; c = c.nextSibling) tr(c);
  }
  var pending = false;
  var mo = new MutationObserver(function (list) {
    if (!on) return;
    list.forEach(function (m) {
      if (m.type === "characterData") tr(m.target);
      else m.addedNodes.forEach(tr);
    });
  });
  function start() {
    tr(document.body);
    mo.observe(document.body, { childList: true, subtree: true, characterData: true });
  }
  window.__shakhbatLang = function (ar) {
    on = !!ar; try { localStorage.setItem("shakhbat.lang", on ? "ar" : "en"); } catch (e) {}
    tr(document.body);
  };
  if (document.body) start(); else document.addEventListener("DOMContentLoaded", start);
  B.ready();
})();

// ── مقاس اللوحة بالموبايل: المحرر مصمم لشاشة عريضة، فنخليه يترتب على عرض أكبر ويتصغر حتى يبين كامل.
// عمودي: عرض 640، أفقي: 900، الشاشات الكبيرة: عرضها الطبيعي. يتعدل وحده عند تدوير الشاشة.
(function () {
  function fit() {
    var m = document.querySelector('meta[name="viewport"]');
    if (!m) return;
    var w = screen.width;
    var c = w >= 900 ? "width=device-width, initial-scale=1.0" : "width=" + (w < 500 ? 640 : 900);
    if (m.getAttribute("content") !== c) m.setAttribute("content", c);
  }
  window.__shakhbatFit = fit;
  document.addEventListener("DOMContentLoaded", fit);
  window.addEventListener("orientationchange", function () { setTimeout(fit, 250); });
  window.addEventListener("resize", function () { setTimeout(fit, 250); });
})();
