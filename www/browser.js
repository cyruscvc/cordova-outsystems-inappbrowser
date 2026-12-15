'use strict';
const exec = require('cordova/exec');
let active = false;
const native = (action, args = []) => new Promise((resolve, reject) => exec(resolve, reject, 'BrandedInAppBrowser', action, args));
function normalize(url, brand) {
  const u = new URL(url);
  if (u.protocol !== 'https:' || u.username || u.password) throw new Error('Branded mode requires HTTPS without URL credentials');
  if (!brand || typeof brand.title !== 'string' || !brand.title.trim() || brand.title.length > 80) throw new Error('Title must be 1–80 characters');
  const hex = (v, fallback) => { if (v == null) return fallback; if (!/^#[0-9a-f]{6}$/i.test(v)) throw new Error('Use #RRGGBB colors'); return v; };
  const icon = v => { if (!v) return ''; if (typeof v !== 'string' || v.length > 131072 || !/^[A-Za-z0-9+/]+={0,2}$/.test(v)) throw new Error('Icon must be raw base64, max 128 KiB encoded'); return v; };
  return {url:String(url), origin:u.origin, title:brand.title.trim(), icon:icon(brand.icon), closeIcon:icon(brand.closeIcon), start:hex(brand.start,'#E0EFEE'), end:hex(brand.end,'#F5F8FA'), text:hex(brand.text,'#101820')};
}
function supported() {
  try { return require('cordova/plugin_list').metadata['com.outsystems.plugins.inappbrowser'] === '2.2.2'; } catch (_) { return false; }
}
async function open(url, brand, options, success, error, events, customHeaders) {
  const browser = cordova.plugins.OSInAppBrowser;
  if (!browser || typeof browser.openInWebView !== 'function') { if(error) error({code:'BIAB_MISSING',message:'Official InAppBrowser is required'}); return; }
  if (active) { if(error) error({code:'BIAB_BUSY',message:'A managed browser is already open'}); return; }
  let config;
  try { config = normalize(url, brand); } catch(e) { if(error) error({code:'BIAB_CONFIG',message:e.message}); return; }
  active = true;
  let armed = false, ended = false;
  const cleanup = () => { if(ended) return; ended=true; active=false; if(armed) native('reset').catch(()=>{}); };
  const fail = e => { cleanup(); if(error) error(e); };
  // Preserve supplied options, never weaken isolation for branding. Always keep native fallback controls.
  const opts = Object.assign({}, options || {}, {showToolbar:true,showURL:true,toolbarPosition:0,closeButtonText:'Close',android:Object.assign({},options && options.android,{isIsolated:true})});
  if (brand.enabled !== false && supported()) {
    try { await native('arm',[config]); armed=true; } catch (_) { /* standard browser fallback */ }
  }
  try {
    browser.openInWebView(url, opts, () => {
      if (armed && !ended && cordova.platformId === 'ios') native('attach').catch(()=>{});
      if(success) success();
    }, fail, Object.assign({},events,{onbrowserClosed:()=>{cleanup(); if(events && events.onbrowserClosed) events.onbrowserClosed();}}),customHeaders);
  } catch(e) { fail(e); }
}
module.exports = {open, close:(success,error)=>cordova.plugins.OSInAppBrowser.close(success,error), isSupported:supported, _normalize:normalize};
