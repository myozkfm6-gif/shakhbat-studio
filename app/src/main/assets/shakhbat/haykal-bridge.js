// جسر شخبط ↔ محرر «هيكل» (مبني على Rigby2D). ينحقن قبل كود المحرر بدون تعديل ملفاته.
// 1) أي تنزيل (حفظ مشروع .rigby، تصدير صورة/فيديو/ZIP) يروح للتطبيق.
// 2) فتح مشروع مرسل من الغرفة: «إسقاط ملف» مثل ما يستقبله المحرر بالمتصفح.
// 3) الروابط الخارجية تنفتح بمتصفح الهاتف.
// 4) مقاس اللوحة بالموبايل: المحرر مصمم لشاشة عريضة، فنرتبه على عرض أكبر ويتصغر حتى يبين كامل.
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
      toB64(blob, function (b64) { B.save(name || "haykal-export", blob.type || "", b64); });
    }).catch(function (e) { B.error(String(e)); });
  }

  var click = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    if (this.hasAttribute("download") && /^(blob:|data:)/.test(this.href)) { sendUrl(this.href, this.getAttribute("download")); return; }
    if (/^https?:/.test(this.href) && this.target === "_blank") { B.openLink(this.href); return; }
    return click.apply(this, arguments);
  };
  document.addEventListener("click", function (e) {
    var a = e.target && e.target.closest ? e.target.closest("a[download], a[target=_blank]") : null;
    if (!a) return;
    if (a.hasAttribute("download") && /^(blob:|data:)/.test(a.href)) { e.preventDefault(); sendUrl(a.href, a.getAttribute("download")); }
    else if (/^https?:/.test(a.href)) { e.preventDefault(); B.openLink(a.href); }
  }, true);
  var open = window.open;
  window.open = function (url) {
    if (typeof url === "string" && /^blob:/.test(url)) { sendUrl(url, "haykal-export"); return null; }
    if (typeof url === "string" && /^https?:/.test(url)) { B.openLink(url); return null; }
    return open.apply(window, arguments);
  };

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

  // استيراد PSD (شخصية من مكتبة الشخصيات): المحرر يفتح منتقي ملفات، فنسلمه الملف بدل المنتقي.
  var pendingPick = null;
  var inputClick = HTMLInputElement.prototype.click;
  HTMLInputElement.prototype.click = function () {
    if (this.type === "file" && pendingPick) {
      var f = pendingPick; pendingPick = null;
      var dt = new DataTransfer(); dt.items.add(f);
      this.files = dt.files;
      var self = this;
      setTimeout(function () { self.dispatchEvent(new Event("change")); }, 0);
      return;
    }
    return inputClick.apply(this, arguments);
  };
  window.__shakhbatImportPsd = function (name, b64) {
    try {
      var app = window.__shakhbatApp;
      if (!app || !app.importPsd) { B.error("importPsd unavailable"); return false; }
      var bin = atob(b64), u = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i);
      pendingPick = new File([u], name, { type: "image/vnd.adobe.photoshop" });
      Promise.resolve(app.importPsd()).then(function () { B.ready(); }, function (e) { B.error(String(e)); });
      return true;
    } catch (e) { B.error(String(e)); return false; }
  };

  window.addEventListener("error", function (e) { if (e && e.message) B.error(String(e.message)); });

  function fit() {
    var m = document.querySelector('meta[name="viewport"]');
    if (!m) return;
    var w = screen.width;
    var c = w >= 900 ? "width=device-width, initial-scale=1.0" : "width=" + (w < 500 ? 700 : 1000);
    if (m.getAttribute("content") !== c) m.setAttribute("content", c);
  }
  document.addEventListener("DOMContentLoaded", function () { fit(); B.ready(); });
  window.addEventListener("orientationchange", function () { setTimeout(fit, 200); });
  window.addEventListener("resize", fit);
  window.__shakhbatFit = fit;
})();
