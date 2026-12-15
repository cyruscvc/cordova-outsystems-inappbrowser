const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
function load(version,failArm=false,platform='android'){
  const calls=[];let events;
  const official={openInWebView:(url,opts,ok,err,ev)=>{calls.push(['open',opts]);events=ev;ok();},close:ok=>ok()};
  const m={exports:{}};
  vm.runInNewContext(fs.readFileSync(require.resolve('../www/browser.js'),'utf8'),{module:m,URL,cordova:{platformId:platform,plugins:{OSInAppBrowser:official}},require:id=>id==='cordova/exec'?((ok,err,service,action)=>{calls.push([action]);if(action==='arm'&&failArm)err('no');else ok();}):{metadata:{'com.outsystems.plugins.inappbrowser':version}}});
  return {api:m.exports,calls,closed:()=>events.onbrowserClosed()};
}
test('unknown version falls back, keeps isolation and native toolbar',async()=>{const x=load('9.9.9');await x.api.open('https://example.com',{title:'Example'},{android:{isIsolated:false}},()=>{},assert.fail);assert.equal(x.calls[0][0],'open');assert.equal(x.calls[0][1].android.isIsolated,true);assert.equal(x.calls[0][1].showURL,true);x.closed();});
test('native arm failure falls back',async()=>{const x=load('2.2.2',true);await x.api.open('https://example.com',{title:'Example'},null,()=>{},assert.fail);assert.deepEqual(x.calls.map(c=>c[0]),['arm','open']);x.closed();});
test('iOS attaches after open and resets on close',async()=>{const x=load('2.2.2',false,'ios');await x.api.open('https://example.com',{title:'Example'},null,()=>{},assert.fail);x.closed();assert.deepEqual(x.calls.map(c=>c[0]),['arm','open','attach','reset']);});
test('reject unsafe URL and invalid color',()=>{const x=load('2.2.2');assert.throws(()=>x.api._normalize('http://example.com',{title:'Example'}));assert.throws(()=>x.api._normalize('https://example.com',{title:'Example',start:'red'}));});
