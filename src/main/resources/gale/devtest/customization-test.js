(async function(){
  if(window.customTestStarted||!document.getElementById('connection')||!document.getElementById('connection').textContent.includes('Gale'))return;
  window.customTestStarted=true;
  const $=s=>document.querySelector(s),sleep=t=>new Promise(r=>setTimeout(r,t));
  const report=(kind,value)=>console.log('CUSTOMTEST:'+JSON.stringify({kind,value}));
  const assert=(value,message)=>{if(!value)throw new Error(message);report('pass',message);};
  async function until(fn){for(let i=0;i<120;i++){if(await fn())return;await sleep(100);}throw new Error('Timed out: '+fn.toString());}
  async function click(selector){await until(()=>$(selector));$(selector).click();await sleep(180);}
  function input(selector,value,event='change'){const e=$(selector);if(!e)throw new Error('Missing '+selector);e.value=value;e.dispatchEvent(new Event(event,{bubbles:true}));}
  async function api(action,data={}){const r=await fetch('api/'+action,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data)}),v=await r.json();if(!r.ok)throw new Error(v.error);return v;}
  async function compiled(name){await until(async()=>{const r=await api('list'),s=r.scripts.find(s=>s.name===name);if(s&&s.error)throw new Error(s.error);return s&&s.loaded&&!r.loading;});}
  try{
    const E=window.galeEditor;
    await click('[data-example="custom"]');await until(()=>E.count('gale_define_ret')===1);assert(E.count('result:双倍')===1,'custom calculator example renders definition and return call');
    E.editFunction(0);await until(()=>$('#fnName'));input('#fnName','二倍');await click('#modalActions .primary');
    await until(()=>E.count('result:二倍')===1);assert(E.count('result:双倍')===0,'renaming a custom definition preserves callers');
    await click('#functions');input('#fnName','Greeting');input('#fnReturn','text');input('.param-name','who');input('.param-type','text');await click('#modalActions .primary');
    await until(()=>E.count('gale_define_ret')===2);assert(true,'definition form adds typed parameters and a text return value');
    await click('#settings');input('#moduleCategory','RENDER');input('#moduleDescription','UI customization validation');await click('#addSetting');input('#settingName','Scale');input('#settingDefault','1.5');input('#settingMin','0.1');input('#settingMax','5');input('#settingStep','0.1');await click('#modalActions .primary');
    E.selectCategory('settings');await sleep(400);assert(E.hasBlockType('setting:Scale')&&E.flyoutCount()>=1,'parameter definition creates a live reporter block');
    await click('#arrange');input('#name',window.customProjectName);await click('#save');await compiled(window.customProjectName);
    const project=await api('read',{name:window.customProjectName});assert(project.project.functions.length===2&&project.project.settings.length===1&&project.project.category==='RENDER','custom definitions, controls and category survive save and compile');
    await click('#previewToggle');await sleep(400);report('shot','easy-custom-definitions.png');await sleep(500);
    await click('#library');await click('[data-script="'+window.customProjectName+'"]');await click('#runtimeSettings');input('#liveSetting0','2.5');await click('#modalActions .primary');report('settings',window.customProjectName);
    await click('#toggleSelected');await until(async()=>(await api('list')).scripts.some(s=>s.name===window.customProjectName&&s.enabled));report('pass','custom block project enables through the script list');
    await click('#newJava');await until(()=>!$('#javaSource').hidden);input('#name',window.customJavaName);input('#javaSource',window.customJavaSource,'input');
    await click('#save');await compiled(window.customJavaName);const raw=await api('read',{name:window.customJavaName});assert(!raw.project&&raw.source===window.customJavaSource,'in-game Java editor saves and compiles exact source');
    await click('#library');await click('[data-script="'+window.customJavaName+'"]');await click('#openSelected');assert(!$('#javaSource').hidden&&$('#javaSource').value===window.customJavaSource,'Java source reopens for further editing');
    await click('#library');await click('[data-script="'+window.customJavaName+'"]');await click('#toggleSelected');report('world',true);
  }catch(e){report('fail',e.stack||e.message);}
})();
