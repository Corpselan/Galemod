'use strict';
(function () {
  const $ = id => document.getElementById(id);
  const embedded = new URLSearchParams(window.location.search).has('embedded');
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const copy = x => JSON.parse(JSON.stringify(x));
  const colors = {events:'#FFBF00',control:'#FFAB19',client:'#4C97FF',render:'#9966FF',variables:'#FF8C1A',operators:'#59C059',sensing:'#5CB1D6',custom:'#FF6680',settings:'#0FBD8C',apiGale:'#0DA57A',b4client:'#4C6FFF',b4render:'#B05CD6',b4world:'#3E9E4F',b4entity:'#E0743A',b4input:'#C79B1A',b4packet:'#D65CA0',b4util:'#7A8AA6',augEvents:'#E6A800',hooks:'#FF8C42',java:'#5B67A5',packets:'#C2185B',system:'#00A3A3'};
  const categoryNames = {events:'事件',control:'控制',client:'客户端',render:'渲染',variables:'变量 / 列表',operators:'运算',sensing:'感知',custom:'我的积木',settings:'脚本参数',apiGale:'Gale 函数',b4client:'B4 客户端',b4render:'B4 渲染',b4world:'B4 世界',b4entity:'B4 实体 / 物品',b4input:'B4 按键 / 模块',b4packet:'B4 数据包',b4util:'B4 工具 / 其他',augEvents:'Aug 引擎事件',hooks:'钩子 / 事件',java:'Java / 游戏对象',packets:'数据包管理',system:'模块 / 命令 / 计时'};
  const eventNames = {enable:'当脚本启用',disable:'当脚本关闭',tick:'每个游戏刻',render:'当绘制 HUD',key:'当按下按键',chat:'当收到聊天',join:'当进入世界'};
  Object.assign(eventNames,{packetSend:'当发出数据包',packetReceive:'当收到数据包',update:'当玩家更新',postUpdate:'玩家更新之后',motion:'发送移动之前',input:'当更新移动输入',attack:'当攻击实体',mouse:'当鼠标输入',screen:'当打开界面',worldRender:'当绘制世界',leave:'当离开世界'});
  Object.assign(eventNames,{load:'当脚本加载',tickPost:'游戏刻结束时',frame:'每一帧',flag:'被反作弊标记',bedwarsAlert:'床战警报',blockBreakAnim:'方块破坏进度',entityJoin:'实体进入世界',entityStatus:'实体状态变化',explosion:'发生爆炸',irc:'收到 IRC 消息',knockback:'受到击退',locraw:'收到 locraw',serverConnect:'连接服务器',serverDisconnect:'断开服务器',command:'当输入脚本命令',moduleEnable:'当子模块开启',moduleDisable:'当子模块关闭',hook:'当钩住的方法被调用'});
  const augEventNames={augClick:'Aug 点击（左右键、连点）',augLeftClick:'Aug 左键点击',augMoveInput:'Aug 移动输入',augMotion:'Aug 发送移动包前',augMove:'Aug 移动 / 跳跃',augMoveEntity:'Aug 实体位移',augUpdate:'Aug 玩家更新',augSilentSlot:'Aug 静默切换物品栏',augMouseMove:'Aug 鼠标移动',augRayCast:'Aug 准星射线',augOrientCamera:'Aug 摄像机朝向',augSprint:'Aug 疾跑',augSlowDown:'Aug 减速（用物品）',augSafeWalk:'Aug 边缘防掉',augStep:'Aug 上台阶',augSwing:'Aug 挥手',augAttackEntity:'Aug 攻击实体',augAttackSlowdown:'Aug 攻击减速',augAIMoveSpeed:'Aug 移动速度',augBlockBoundingBox:'Aug 方块碰撞箱',augTick:'Aug 游戏刻（各阶段）',augRender:'Aug 绘制（各阶段）',augPacket:'Aug 数据包（收发）',augPacketDelay:'Aug 数据包延迟',augLoadWorld:'Aug 加载世界',augClickGui:'Aug 打开点击界面',augDownloadTerrain:'Aug 下载地形',augGuiScale:'Aug 界面缩放',augWindowResize:'Aug 窗口大小'};
  Object.keys(augEventNames).forEach(k=>{eventNames[k]='当 '+augEventNames[k];});
  // field: [key, label, type, default]. Values may contain nested reporter nodes.
  const defs = {
    print:{cat:'client',label:'输出本地消息',fields:[['text','','value','Hello, Gale!']]},
    sprint:{cat:'client',label:'设置疾跑',fields:[['value','','value',true]]},
    hud:{cat:'render',label:'绘制文字',fields:[['text','','value','Hello, Gale!'],['x','X','value',12],['y','Y','value',12],['color','颜色','value','#ffffff']]},
    if:{cat:'control',label:'如果',fields:[['condition','','value',true]],body:true,otherwise:true},
    repeat:{cat:'control',label:'重复',fields:[['count','次数','value',10]],body:true},
    until:{cat:'control',label:'重复直到',fields:[['condition','','value',false]],body:true},
    set:{cat:'variables',label:'设置变量',fields:[['name','','plain','counter'],['value','为','value',0]]},
    change:{cat:'variables',label:'改变变量',fields:[['name','','plain','counter'],['value','增加','value',1]]},
    get:{cat:'variables',label:'变量',reporter:true,fields:[['name','','plain','counter']]},
    listAdd:{cat:'variables',label:'添加到列表',fields:[['name','','plain','items'],['value','内容','value','hello']]},
    listClear:{cat:'variables',label:'清空列表',fields:[['name','','plain','items']]},
    listItem:{cat:'variables',label:'列表项',reporter:true,fields:[['name','','plain','items'],['index','第','value',1]]},
    listSize:{cat:'variables',label:'列表长度',reporter:true,fields:[['name','','plain','items']]},
    sense:{cat:'sensing',label:'获取',reporter:true,fields:[['name','','sense','health']]},
    add:{cat:'operators',label:'＋',reporter:true,fields:[['a','','value',1],['b','','value',1]]},
    sub:{cat:'operators',label:'−',reporter:true,fields:[['a','','value',1],['b','','value',1]]},
    mul:{cat:'operators',label:'×',reporter:true,fields:[['a','','value',1],['b','','value',1]]},
    div:{cat:'operators',label:'÷',reporter:true,fields:[['a','','value',1],['b','','value',1]]},
    mod:{cat:'operators',label:'取余',reporter:true,fields:[['a','','value',10],['b','','value',3]]},
    eq:{cat:'operators',label:'＝',reporter:true,fields:[['a','','value',1],['b','','value',1]]},
    lt:{cat:'operators',label:'＜',reporter:true,fields:[['a','','value',1],['b','','value',10]]},
    gt:{cat:'operators',label:'＞',reporter:true,fields:[['a','','value',10],['b','','value',1]]},
    and:{cat:'operators',label:'并且',reporter:true,fields:[['a','','value',true],['b','','value',true]]},
    or:{cat:'operators',label:'或者',reporter:true,fields:[['a','','value',true],['b','','value',false]]},
    not:{cat:'operators',label:'不成立',reporter:true,fields:[['value','','value',true]]},
    join:{cat:'operators',label:'连接文字',reporter:true,fields:[['a','','value','Hello, '],['b','','value','Gale!']]},
    contains:{cat:'operators',label:'包含文字',reporter:true,fields:[['a','','value','Hello'],['b','','value','ell']]}
  };
  Object.assign(defs,{
    rect:{cat:'render',label:'绘制矩形',fields:[['x','X','value',20],['y','Y','value',20],['width','宽','value',160],['height','高','value',55],['color','颜色','value','#cc151b2c']]},
    rounded:{cat:'render',label:'绘制圆角面板',fields:[['x','X','value',20],['y','Y','value',20],['width','宽','value',160],['height','高','value',55],['radius','圆角','value',8],['color','颜色','value','#cc151b2c']]},
    gradient:{cat:'render',label:'绘制渐变',fields:[['x','X','value',20],['y','Y','value',20],['width','宽','value',160],['height','高','value',8],['color','上色','value','#a28aff'],['bottom','下色','value','#467eb8']]},
    circle:{cat:'render',label:'绘制圆形',fields:[['x','X','value',40],['y','Y','value',40],['radius','半径','value',12],['color','颜色','value','#a28aff']]},
    scaledText:{cat:'render',label:'绘制缩放文字',fields:[['text','文字','value','Gale'],['x','X','value',30],['y','Y','value',30],['scale','大小','value',1.3],['color','颜色','value','#ffffff']]},
    argument:{cat:'custom',label:'自定义积木参数',reporter:true,fields:[['name','名称','plain','value']]},
    event:{cat:'sensing',label:'事件字段',reporter:true,fields:[['name','字段','plain','yaw']]},
    editEvent:{cat:'client',label:'修改当前事件',fields:[['name','字段','plain','cancelled'],['value','为','value',true]]},
    module:{cat:'client',label:'设置模块开关',fields:[['name','模块','value','HUD'],['value','启用','value',true]]},
    note:{cat:'control',colour:'#A0A4AE',label:'备注',fields:[['text','','plain','']],doc:'不执行任何东西，只是写给人看的说明（转换脚本时没法变成积木的代码会放在这里）'},
    noteValue:{cat:'operators',colour:'#A0A4AE',label:'备注值',reporter:true,fields:[['text','','plain','']],doc:'空值，带一段说明（转换时没法变成积木的表达式）'},
    return:{cat:'control',label:'结束 / 返回',fields:[['value','值','value','']],doc:'在事件里：结束这次事件。在我的积木里：返回这个值'},
    choose:{cat:'operators',label:'如果',reporter:true,fields:[['condition','','value',true],['a','那么','value',1],['b','否则','value',0]],doc:'条件成立给第一个值，不成立给第二个值（Java 的 ? :）'},
    plus:{cat:'operators',label:'＋（Java）',reporter:true,fields:[['a','','value',1],['b','','value',1]],doc:'像 Java 的 +：都是数字就相加，有文字就连接'},
    math:{cat:'operators',label:'数学',reporter:true,fields:[['fn','','choice','abs',['abs','floor','ceil','round','sqrt','pow','min','max','sin','cos','tan','asin','acos','atan','atan2','toRadians','toDegrees','hypot','signum','log','exp','random','neg','int','long','idiv','imod','iadd','isub','imul','and','or','xor','not','shl','shr','ushr','rotl','rotr']],['a','','value',0],['b','','value',0]],doc:'数学函数和 Java 的 int 运算（int 开头的按 32 位整数算，会像 Java 一样溢出）'},
    b4setting:{cat:'settings',label:'B4 参数值',reporter:true,fields:[['name','名字','value','']],doc:'按名字读这个脚本的参数：选项给序号（Raven B4 的 getButton / getSlider）'}
  });
  const senses={health:'生命值',name:'玩家名称',x:'X 坐标',y:'Y 坐标',z:'Z 坐标',speed:'移动速度',onGround:'在地面',moving:'正在移动',sneaking:'正在潜行',ticks:'已运行刻数',fps:'FPS',key:'按键名称',chat:'聊天内容',inWorld:'在世界中'};
  const node = (op,args,body) => Object.assign({op:op,args:args || Object.fromEntries(defs[op].fields.map(f => [f[0],copy(f[3])]))},defs[op].body?{body:body || []}:{},defs[op].otherwise?{otherwise:[]}:{});
  const sense = name => node('sense',{name:name});
  const expr = (op,a,b) => node(op,{a:a,b:b});
  const stack = (event,body,x,y) => ({event:event,body:body || [],x:x || 35,y:y || 35});
  Object.assign(senses,{maxHealth:'最大生命',armor:'护甲值',yaw:'朝向 yaw',pitch:'朝向 pitch',screenWidth:'屏幕宽度',screenHeight:'屏幕高度',hasTarget:'准星有目标',targetName:'目标名称',targetHealth:'目标生命',targetMaxHealth:'目标最大生命',targetDistance:'目标距离'});
  const blank = () => ({version:1,title:'MyScript',category:'SCRIPTS',description:'Gale 自定义积木脚本',settings:[],functions:[],stacks:[]});
  let project=blank(),name='MyScript',revision='',loadedName='',saved='',category='events',history=[],future=[],zoom=1,source='',scripts=[],selected='',editing=false,draftActive=false;
  let previewTimer,previewSerial=0,toastTimer,pending=null,drag=null,hover=null,refreshing=false;
  let javaMode=false,javaSource='',dynamicDefs=[],modalResolve=null;
  const typeNames={void:'无返回值',number:'数字',text:'文字',boolean:'真假',any:'任意值'};
  let lastSnapshot='';
  // ===================================================================== Blockly workspace (Scratch-style blocks)
  // The project stays in Gale's own format (stacks / functions / settings, read by the Java generator); the Blockly
  // workspace is how it is edited. projectToWorkspace draws a project, workspaceToProject reads the edits back.
  const BL=window.Blockly;
  let ws=null,syncTimer=null,loadingWorkspace=false,blockSearch='';
  const BOOL_OPS=new Set(['and','or','not','eq','lt','gt','contains','api:util:isNull','api:util:moduleOn','api:java:isInstance']);
  const isObj=v=>v!==null&&typeof v==='object';
  const pct=s=>String(s).replace(/%/g,'%%');
  function isBoolean(op){
    if(BOOL_OPS.has(op))return true;
    const d=defs[op];if(!d)return false;
    if(d.returns==='boolean'||d.returns==='Boolean')return true;
    return false;
  }
  function shadowFor(v){
    if(typeof v==='number')return {type:'gale_number',fields:{NUM:v}};
    if(typeof v==='boolean')return {type:'gale_bool',fields:{BOOL:String(v)}};
    return {type:'gale_text',fields:{TEXT:v==null?'':String(v)}};
  }
  function defineBase(){
    if(!BL||BL.Blocks.gale_number)return;
    BL.Blocks.gale_number={init(){this.jsonInit({message0:'%1',args0:[{type:'field_number',name:'NUM',value:0}],output:'Number',colour:'#FFFFFF'});}};
    BL.Blocks.gale_text={init(){this.jsonInit({message0:'%1',args0:[{type:'field_input',name:'TEXT',text:''}],output:'String',colour:'#FFFFFF'});}};
    BL.Blocks.gale_bool={init(){this.jsonInit({message0:'%1',args0:[{type:'field_dropdown',name:'BOOL',options:[['真','true'],['假','false']]}],output:'Boolean',colour:'#FFFFFF'});}};
    Object.keys(eventNames).forEach(e=>{BL.Blocks['event:'+e]={init(){this.jsonInit({message0:pct(eventNames[e]),nextStatement:null,colour:colors.events,tooltip:'事件 · 从这里开始一组积木'});}};});
    const define=ret=>({init(){
      const json={message0:'定义 %1 %2',args0:[{type:'field_label_serializable',name:'NAME',text:''},{type:'field_label_serializable',name:'SIG',text:''}],message1:'%1',args1:[{type:'input_statement',name:'body'}],colour:colors.custom,tooltip:'右键 → 编辑这个积木'};
      if(ret){json.message2='返回 %1';json.args2=[{type:'input_value',name:'result'}];}
      this.jsonInit(json);
    },customContextMenu(options){
      const fnName=this.getFieldValue('NAME');
      options.unshift({text:'编辑这个积木…',enabled:true,callback:()=>{const i=(project.functions||[]).findIndex(f=>f.name===fnName);if(i>=0)guard(()=>functionForm(i))();}});
    }});
    BL.Blocks.gale_define=define(false);
    BL.Blocks.gale_define_ret=define(true);
  }
  function defineBlock(op){
    const d=defs[op];if(!d||!BL)return;
    const args=[],msg=[pct(d.label)];
    d.fields.forEach(f=>{
      if(f[1])msg.push(pct(f[1]));
      msg.push('%'+(args.length+1));
      if(f[2]==='plain')args.push({type:'field_input',name:f[0],text:f[3]==null?'':String(f[3])});
      else if(f[2]==='sense')args.push({type:'field_dropdown',name:f[0],options:Object.keys(senses).map(k=>[senses[k],k])});
      else if(f[2]==='choice')args.push({type:'field_dropdown',name:f[0],options:f[4].map(o=>[o,o])});
      else args.push({type:'input_value',name:f[0]});
    });
    const json={message0:msg.join(' '),args0:args,colour:d.colour||colors[d.cat]||'#888888',inputsInline:true,tooltip:d.doc||''};
    let line=1;
    if(d.body){json['message'+line]='%1';json['args'+line]=[{type:'input_statement',name:'body'}];line++;}
    if(d.otherwise){json['message'+line]='否则';line++;json['message'+line]='%1';json['args'+line]=[{type:'input_statement',name:'otherwise'}];line++;}
    if(d.reporter)json.output=isBoolean(op)?'Boolean':null;else{json.previousStatement=null;json.nextStatement=null;}
    BL.Blocks[op]={init(){this.jsonInit(json);}};
  }
  function defineAll(){if(!BL)return;defineBase();Object.keys(defs).forEach(defineBlock);}
  // ---- toolbox: Scratch-style column of category dots, each opening a flyout
  function shadows(op){const d=defs[op],inputs={};d.fields.forEach(f=>{if(f[2]==='value')inputs[f[0]]={shadow:shadowFor(f[3])};});return inputs;}
  const item=op=>({kind:'block',type:op,inputs:shadows(op)});
  const opsOf=c=>Object.keys(defs).filter(op=>defs[op].cat===c);
  function toolboxJson(){
    const base=['events','augEvents','control','client','render','variables','operators','sensing','custom','settings'];
    const api=['hooks','java','packets','system','apiGale','b4client','b4render','b4world','b4entity','b4input','b4packet','b4util'];
    const cat=(id,contents)=>({kind:'category',name:categoryNames[id],colour:colors[id],toolboxitemid:id,contents:contents.length?contents:[{kind:'label',text:'（这里还没有积木）'}]});
    const contents=base.map(id=>{
      if(id==='events')return cat(id,Object.keys(eventNames).filter(e=>!augEventNames[e]).map(e=>({kind:'block',type:'event:'+e})));
      if(id==='augEvents')return cat(id,Object.keys(augEventNames).map(e=>({kind:'block',type:'event:'+e})));
      if(id==='custom')return cat(id,[{kind:'button',text:'＋ 定义我的积木',callbackKey:'galeAddFunction'}].concat(opsOf(id).map(item)));
      if(id==='settings')return cat(id,[{kind:'button',text:'配置脚本参数',callbackKey:'galeSettings'}].concat(opsOf(id).map(item)));
      return cat(id,opsOf(id).map(item));
    });
    contents.push({kind:'sep'});
    api.forEach(id=>contents.push(catalogLoaded?cat(id,opsOf(id).map(item)):cat(id,[{kind:'label',text:'API 积木加载中…'}])));
    contents.push({kind:'sep'});
    contents.push({kind:'category',name:'搜索',colour:'#8a8a8a',toolboxitemid:'search',custom:'GALE_SEARCH'});
    return {kind:'categoryToolbox',contents:contents};
  }
  function searchResults(){
    const q=blockSearch.trim().toLowerCase(),out=[];
    if(!q)return [{kind:'label',text:'在工作区上方的搜索框输入关键字'}];
    Object.keys(eventNames).forEach(e=>{if(eventNames[e].includes(q)||e.toLowerCase().includes(q))out.push({kind:'block',type:'event:'+e});});
    Object.keys(defs).forEach(op=>{if(out.length<150&&(defs[op].label+' '+op).toLowerCase().includes(q))out.push(item(op));});
    return out.length?out:[{kind:'label',text:'没有匹配的积木'}];
  }
  // a category row: a colored dot over the name (instead of Blockly's color stripe)
  function registerCategoryLook(){
    if(!BL||!BL.ToolboxCategory||BL.galeCategoryLook)return;BL.galeCategoryLook=true;
    class GaleCategory extends BL.ToolboxCategory{
      addColourBorder_(colour){this.rowDiv_.style.setProperty('--cat',colour);}
      createIconDom_(){const s=document.createElement('span');s.className='galeCatDot';return s;}
      setSelected(selected){if(selected)this.rowDiv_.classList.add('galeCatSelected');else this.rowDiv_.classList.remove('galeCatSelected');this.rowDiv_.setAttribute('aria-selected',String(!!selected));}
    }
    try{BL.registry.register(BL.registry.Type.TOOLBOX_ITEM,BL.ToolboxCategory.registrationName,GaleCategory,true);}catch(e){console.warn('category look',e);}
  }
  function ensureWorkspace(){
    if(ws||!BL)return ws;
    defineAll();registerCategoryLook();
    // Ctrl+Z / Ctrl+Shift+Z go to the editor's own history (it also covers forms and settings)
    try{BL.ShortcutRegistry.registry.unregister(BL.ShortcutItems.names.UNDO);BL.ShortcutRegistry.registry.unregister(BL.ShortcutItems.names.REDO);}catch(e){}
    const theme=BL.Theme.defineTheme('galeScratch',{base:BL.Themes.Classic,startHats:true,
      fontStyle:{family:'"Helvetica Neue",Helvetica,Arial,"Microsoft YaHei",sans-serif',weight:'500',size:12},
      componentStyles:{workspaceBackgroundColour:'#F9F9F9',toolboxBackgroundColour:'#FFFFFF',toolboxForegroundColour:'#575E75',flyoutBackgroundColour:'#F2F2F7',flyoutForegroundColour:'#575E75',flyoutOpacity:1,scrollbarColour:'#CECDCE',scrollbarOpacity:.8,insertionMarkerColour:'#000000',insertionMarkerOpacity:.2,cursorColour:'#d0d0d0'}});
    ws=BL.inject($('blocklyArea'),{renderer:'zelos',theme:theme,toolbox:toolboxJson(),media:'blockly/media/',sounds:false,trashcan:true,
      zoom:{controls:true,wheel:true,startScale:.8,maxScale:2,minScale:.4,scaleSpeed:1.12},move:{scrollbars:true,drag:true,wheel:false},
      grid:{spacing:40,length:2,colour:'#dddee6',snap:false},comments:false,collapse:true,disable:false});
    ws.registerToolboxCategoryCallback('GALE_SEARCH',searchResults);
    // like Scratch: the block list stays open beside the workspace, one category always shown
    const flyout=ws.getToolbox()&&ws.getToolbox().getFlyout();if(flyout)flyout.autoClose=false;
    ws.addChangeListener(e=>{
      if(e.type!==BL.Events.TOOLBOX_ITEM_SELECT)return;
      if(e.newItem){const id=Object.keys(categoryNames).find(k=>categoryNames[k]===e.newItem||k===e.newItem);if(id)category=id;return;}
      if(!blockSearch.trim())setTimeout(()=>selectCategory(category||'events'),0);
    });
    setTimeout(()=>selectCategory(category||'events'),0);
    ws.registerButtonCallback('galeAddFunction',()=>guard(()=>functionForm())());
    ws.registerButtonCallback('galeSettings',()=>guard(projectSettings)());
    ws.addChangeListener(e=>{
      if(loadingWorkspace||e.isUiEvent)return;
      if(e.type===BL.Events.BLOCK_DELETE&&e.oldJson&&/^gale_define/.test(e.oldJson.type))deletedDefinition(e.oldJson);
      clearTimeout(syncTimer);syncTimer=setTimeout(syncFromWorkspace,80);
    });
    ws.addChangeListener(e=>{if(e.type===BL.Events.VIEWPORT_CHANGE)$('zoomLabel').textContent=Math.round(ws.scale*100)+'%';});
    if(window.ResizeObserver)new ResizeObserver(()=>{if(ws)BL.svgResize(ws);}).observe($('blocklyArea'));
    return ws;
  }
  function refreshToolbox(){if(ws){try{ws.updateToolbox(toolboxJson());selectCategory(blockSearch.trim()?'search':(category||'events'));}catch(e){console.warn('toolbox',e);}}}
  function selectCategory(id){if(!ws)return;const tb=ws.getToolbox();const it=tb&&tb.getToolboxItemById(id);if(it){tb.setSelectedItem(it);if(tb.refreshSelection)tb.refreshSelection();}}
  // ---- project → workspace
  function nodeState(n){
    const d=defs[n.op];if(!d)return null;
    const st={type:n.op,fields:{},inputs:{}};const args=n.args||{};
    d.fields.forEach(f=>{const v=args[f[0]];
      if(f[2]==='plain'||f[2]==='sense'||f[2]==='choice')st.fields[f[0]]=v==null?'':String(v);
      else{const inp={shadow:shadowFor(isObj(v)?f[3]:v)};if(isObj(v)){const c=nodeState(v);if(c)inp.block=c;}st.inputs[f[0]]=inp;}
    });
    if(d.body&&n.body&&n.body.length)st.inputs.body={block:chainState(n.body)};
    if(d.otherwise&&n.otherwise&&n.otherwise.length)st.inputs.otherwise={block:chainState(n.otherwise)};
    return st;
  }
  function chainState(list){let first=null,prev=null;(list||[]).forEach(n=>{const s=nodeState(n);if(!s)return;if(!first)first=s;else prev.next={block:s};prev=s;});return first;}
  const typeDefault=t=>t==='number'?0:t==='boolean'?false:'';
  function signature(f){return (f.parameters||[]).map(p=>p.name+':'+typeNames[p.type]).join(' ');}
  function projectToWorkspace(){
    if(!ensureWorkspace())return;
    loadingWorkspace=true;BL.Events.disable();
    try{
      ws.clear();
      const states=[];
      project.stacks.forEach(s=>{const st={type:'event:'+s.event,x:Number(s.x)||0,y:Number(s.y)||0};const b=chainState(s.body);if(b)st.next={block:b};states.push(st);});
      (project.functions||[]).forEach((f,i)=>{
        const st={type:f.returnType==='void'?'gale_define':'gale_define_ret',x:f.x==null?650:f.x,y:f.y==null?35+i*260:f.y,fields:{NAME:f.name,SIG:signature(f)},inputs:{}};
        const b=chainState(f.body);if(b)st.inputs.body={block:b};
        if(f.returnType!=='void'){const inp={shadow:shadowFor(isObj(f.result)?typeDefault(f.returnType):f.result)};if(isObj(f.result)){const c=nodeState(f.result);if(c)inp.block=c;}st.inputs.result=inp;}
        states.push(st);
      });
      (Array.isArray(project.loose)?project.loose:[]).forEach(st=>{if(st&&BL.Blocks[st.type])states.push(st);});
      states.forEach(st=>{try{BL.serialization.blocks.append(st,ws,{recordUndo:false});}catch(e){console.warn('block',st.type,e);}});
    }finally{BL.Events.enable();loadingWorkspace=false;}
    updateStatus();
  }
  // ---- workspace → project
  function literal(b){if(b.type==='gale_number')return Number(b.getFieldValue('NUM'))||0;if(b.type==='gale_bool')return b.getFieldValue('BOOL')==='true';return String(b.getFieldValue('TEXT')==null?'':b.getFieldValue('TEXT'));}
  function inputValue(b,key,def){const t=b.getInputTargetBlock(key);if(!t)return def==null?'':def;return t.isShadow()?literal(t):blockNode(t);}
  function blockNode(b){
    const d=defs[b.type];const n={op:b.type,args:{}};if(!d)return n;
    d.fields.forEach(f=>{n.args[f[0]]=f[2]==='value'?inputValue(b,f[0],f[3]):(b.getFieldValue(f[0])==null?'':String(b.getFieldValue(f[0])));});
    if(d.body)n.body=chain(b.getInputTargetBlock('body'));
    if(d.otherwise)n.otherwise=chain(b.getInputTargetBlock('otherwise'));
    return n;
  }
  function chain(b){const out=[];for(;b;b=b.getNextBlock())if(!b.isShadow()&&defs[b.type]&&!defs[b.type].reporter)out.push(blockNode(b));return out;}
  function workspaceToProject(){
    const stacks=[],loose=[],seen=new Set();
    ws.getTopBlocks(true).forEach(b=>{
      const xy=b.getRelativeToSurfaceXY(),x=Math.round(xy.x),y=Math.round(xy.y);
      if(b.type.startsWith('event:')){stacks.push({event:b.type.slice(6),body:chain(b.getNextBlock()),x:x,y:y});return;}
      if(/^gale_define/.test(b.type)){const f=(project.functions||[]).find(g=>g.name===b.getFieldValue('NAME'));if(f){seen.add(f.name);f.body=chain(b.getInputTargetBlock('body'));if(f.returnType!=='void')f.result=inputValue(b,'result',typeDefault(f.returnType));f.x=x;f.y=y;}return;}
      // blocks not under an event: kept as they are (they do not run), like loose blocks in Scratch
      if(!b.isShadow())loose.push(BL.serialization.blocks.save(b,{addCoordinates:true}));
    });
    project.stacks=stacks;project.loose=loose;
    return seen;
  }
  function deletedDefinition(json){
    const n=json.fields&&json.fields.NAME;if(!n)return;
    setTimeout(()=>{if(!ws||ws.getTopBlocks(false).some(b=>/^gale_define/.test(b.type)&&b.getFieldValue('NAME')===n))return;
      const i=(project.functions||[]).findIndex(f=>f.name===n);if(i<0)return;
      // the definition went to the trash: its calls go too (one undo brings everything back)
      remember();deleteFunction(i);render();changed();toast('已删除自定义积木“'+n+'”和它的调用');},120);
  }
  function syncFromWorkspace(){
    syncTimer=null;if(!ws||loadingWorkspace||javaMode)return;
    if(ws.isDragging&&ws.isDragging()){syncTimer=setTimeout(syncFromWorkspace,120);return;}
    const before=lastSnapshot;workspaceToProject();
    const after=JSON.stringify({project:project,name:name,javaMode:javaMode,javaSource:javaSource});
    if(after!==before){if(before){history.push(before);if(history.length>80)history.shift();}future=[];lastSnapshot=after;changed();}
    updateStatus();
  }
  function flushWorkspace(){if(syncTimer){clearTimeout(syncTimer);syncFromWorkspace();}}
  function updateStatus(){
    const count=ws?ws.getAllBlocks(false).filter(b=>!b.isShadow()).length:0;
    $('empty').hidden=count>0;$('blockCount').textContent=count+' blocks';
    if(ws)$('zoomLabel').textContent=Math.round(ws.scale*100)+'%';
  }
  // hooks for the in-game tests (Blockly draws SVG, so they ask the workspace instead of the DOM)
  window.galeEditor={
    workspace:()=>ws,
    selectCategory:selectCategory,
    count:type=>ws?ws.getAllBlocks(false).filter(b=>b.type===type).length:0,
    attached:type=>ws?ws.getAllBlocks(false).filter(b=>b.type===type&&b.getRootBlock().type.startsWith('event:')).length:0,
    flyoutCount:()=>{const f=ws&&ws.getToolbox()&&ws.getToolbox().getFlyout();return f&&f.isVisible()?f.getWorkspace().getTopBlocks(false).length:0;},
    flyoutPoint:type=>{const f=ws.getToolbox().getFlyout();const b=f.getWorkspace().getTopBlocks(true).find(x=>x.type===type);if(!b)return null;const r=b.getSvgRoot().getBoundingClientRect();return [Math.round(r.left+14),Math.round(r.top+14)];},
    blockRect:type=>{const b=ws.getAllBlocks(true).find(x=>x.type===type);if(!b)return null;const r=b.getSvgRoot().getBoundingClientRect();return [Math.round(r.left),Math.round(r.top),Math.round(r.right),Math.round(r.bottom)];},
    areaPoint:(fx,fy)=>{const r=$('blocklyArea').getBoundingClientRect();return [Math.round(r.left+r.width*fx),Math.round(r.top+r.height*fy)];},
    hasBlockType:type=>!!(BL&&BL.Blocks[type]),
    editFunction:i=>guard(()=>functionForm(i))()
  };
  function syncDefinitions(p=project){
    dynamicDefs.forEach(k=>delete defs[k]);dynamicDefs=[];
    (p.functions||[]).forEach(f=>{
      const fields=(f.parameters||[]).map(a=>[a.name,a.name,'value',a.type==='number'?0:a.type==='boolean'?false:'']);
      const call='custom:'+f.name;defs[call]={cat:'custom',label:'运行 '+f.name,fields:fields};dynamicDefs.push(call);
      if(f.returnType!=='void'){const result='result:'+f.name;defs[result]={cat:'custom',label:f.name+' 的结果',reporter:true,fields:fields,returns:f.returnType};dynamicDefs.push(result);}
    });
    (p.settings||[]).forEach(s=>{const k='setting:'+s.name;defs[k]={cat:'settings',label:s.name,reporter:true,fields:[],returns:s.type};dynamicDefs.push(k);});
    fallbackApiDefs(p);
  }
  // ---- every API of the client as blocks (catalog from the game): reporter 'api:KEY', action 'do:KEY'
  let catalogLoaded=false;
  function b4Category(cls){
    const root=cls.split('.')[0];
    if(root==='client')return 'b4client';
    if(root==='render'||root==='gl'||root==='Image')return 'b4render';
    if(root==='world'||root==='Block'||root==='TileEntity')return 'b4world';
    if(['Entity','PlayerState','NetworkPlayer','Vec3','ItemStack'].includes(root))return 'b4entity';
    if(['keybinds','modules','inventory','config'].includes(root))return 'b4input';
    if(/^[CS][0-9A-F]{2}$/.test(root)||root==='CPacket'||root==='SPacket')return 'b4packet';
    return 'b4util';
  }
  const defaultFor=t=>/^(int|long|double|float|short|byte|Integer|Long|Double|Float)$/.test(t)?0:/^(boolean|Boolean)$/.test(t)?false:'';
  function addApi(key,label,cat,fields,reporter,action,doc){
    if(reporter)defs['api:'+key]={cat:cat,label:label,reporter:true,fields:fields,doc:doc,api:true};
    if(action)defs['do:'+key]={cat:cat,label:label,fields:fields,doc:doc,api:true};
  }
  function usageFields(usage){
    const out=[];const re=/<([^>]*)>|\[([^\]]*)\]/g;let m;
    while((m=re.exec(usage||''))&&out.length<16){
      let label=m[1]!==undefined?m[1]:m[2],def='';
      if(m[2]!==undefined){const i=label.indexOf('=');if(i>=0){def=label.slice(i+1);label=label.slice(0,i);}label+='（可选）';}
      if(/^-?\d+(\.\d+)?$/.test(def))def=Number(def);else if(def==='true'||def==='false')def=def==='true';
      out.push(['a'+out.length,label,'value',def]);
    }
    return out;
  }
  function applyCatalog(c){
    (c.gale||[]).forEach(f=>addApi(f.key,f.name,'apiGale',usageFields(f.usage),true,true,(f.usage?f.usage+' · ':'')+(f.doc||'')));
    (c.more||[]).forEach(u=>addApi(u.key,u.label,u.group,u.params.map((p,i)=>['a'+i,p,'value','']),u.reporter,u.action,u.doc));
    (c.util||[]).forEach(u=>addApi(u.key,u.label,'b4util',u.params.map((p,i)=>['a'+i,p,'value',/第几项/.test(p)?1:'']),true,['util:setSetting','util:call','util:setField'].includes(u.key),u.doc));
    (c.b4||[]).forEach(e=>{
      const fields=e.params.map((t,i)=>['a'+i,(e.target&&i===0)?t+' 对象':t,'value',(e.target&&i===0)?'':defaultFor(t)]);
      const label=e.kind==='new'?'new '+e.cls:e.cls+'.'+e.name;
      const sig=e.kind==='field'?'字段 · '+e.returns:'('+e.params.slice(e.target?1:0).join(', ')+') → '+e.returns;
      addApi(e.key,label,b4Category(e.cls),fields,e.returns!=='void',e.kind==='static'||e.kind==='method',sig);
      if(defs['api:'+e.key])defs['api:'+e.key].returns=e.returns;
    });
    catalogLoaded=true;
  }
  let catalogData=null;
  async function loadCatalog(){try{catalogData=(await api('catalog')).catalog;applyCatalog(catalogData);}catch(e){toast('API 积木加载失败：'+e.message,true);}}
  // ---- a script you already have (Java or Raven B4) opened as blocks
  function blocksName(base){let n=String(base||'Script').replace(/\.java$/i,'').replace(/[^A-Za-z0-9_]/g,'_');if(!/^[A-Za-z]/.test(n))n='S'+n;n=n.slice(0,42)+'Blocks';let i=2,c=n;while(scripts.some(s=>s.name===c))c=n+(i++);return c;}
  async function convertToBlocks(source,base){
    if(!window.GaleConvert)throw new Error('转换器没有加载');
    if(!catalogData)await loadCatalog();
    if(/decrypt - "/.test(source))throw new Error('这是加密的脚本，没法转换');
    const target=blocksName(base);
    let result;try{result=GaleConvert.convert(source,target,catalogData||{},defs);}catch(e){throw new Error('转换失败：'+e.message);}
    const p=validateProject(result.project);
    if(!await discard())return;
    javaMode=false;javaSource='';project=p;name=target;revision='';loadedName='';saved='';history=[];future=[];visibleEditor();
    if(ws)setTimeout(()=>{ws.cleanUp();const top=ws.getTopBlocks(true)[0];if(top){const xy=top.getRelativeToSurfaceXY();ws.scroll(-xy.x*ws.scale+40,-xy.y*ws.scale+30);}},80);
    const notes=(JSON.stringify(p).match(/"op":"note(Value)?"/g)||[]).length,count=(JSON.stringify(p).match(/"op":/g)||[]).length;
    const kind=result.kind==='b4'?'Raven B4 脚本':'Java 脚本';
    await modal('已转成积木','<p>'+esc(kind)+' 已转成 '+count+' 块积木（'+p.stacks.length+' 个事件、'+p.functions.length+' 个我的积木、'+p.settings.length+' 个参数）。还没保存，检查后点“保存脚本”。</p>'
      +(notes?'<p>有 '+notes+' 处没法变成积木，留成了灰色的“备注”积木，原来的代码写在里面。</p>':'')
      +(result.warnings.length?'<p>注意：</p><div class="convert-warnings">'+result.warnings.map(w=>'<div>'+esc(w)+'</div>').join('')+'</div>':''),[{label:'知道了',value:true,primary:true}]);
  }
  let b4Scripts=[];
  // an API block of a project opened before the catalog arrived (or no longer in it): a plain block with its values
  function fallbackApiDefs(p){
    walk(p,n=>{if(typeof n.op!=='string'||defs[n.op]||!/^(api|do):/.test(n.op)||!n.args)return;
      const keys=Object.keys(n.args).filter(k=>/^a\d+$/.test(k)).sort((a,b)=>a.slice(1)-b.slice(1));
      defs[n.op]={cat:'b4util',label:n.op.replace(/^(api|do):(gale:|b4m?:|b4new:|b4f:|util:)?/,''),reporter:n.op.startsWith('api:'),fields:keys.map(k=>[k,'','value','']),api:true};dynamicDefs.push(n.op);});
  }
  const draftKey='gale.easy.draft.v1';
  const get = path => path.reduce((o,k)=>o[k],project);
  const pathAttr = path => esc(JSON.stringify(path));
  const parsePath = el => JSON.parse(el.dataset.path);
  const rawSnapshot = () => JSON.stringify({project:project,name:name,javaMode:javaMode,javaSource:javaSource});
  function snapshot(){if(typeof flushWorkspace==='function')flushWorkspace();return rawSnapshot();}
  function toast(message,error){$('toast').textContent=message;$('toast').className='visible'+(error?' error':'');clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('toast').className='',error?7000:3200);}
  async function api(action,data){
    if(typeof window.mcefQuery==='function')return new Promise((resolve,reject)=>{
      window.mcefQuery({request:JSON.stringify({protocol:'gale.easy',version:1,action:action,body:data || {}}),persistent:false,onSuccess:response=>{try{resolve(JSON.parse(response));}catch(e){reject(e);}},onFailure:(code,message)=>reject(new Error(message))});
    });
    const r=await fetch('api/'+action,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data || {})});
    let result;try{result=await r.json();}catch(e){throw new Error('无法连接游戏内的脚本服务');}
    if(!r.ok || result.error)throw new Error(result.error || '请求失败');return result;
  }
  function guard(fn){return function(){Promise.resolve().then(()=>fn.apply(this,arguments)).catch(e=>toast(e.message,true));};}
  function remember(before){history.push(before || snapshot());if(history.length>80)history.shift();future=[];}
  function restore(s){const state=JSON.parse(s);project=state.project;name=state.name;javaMode=!!state.javaMode;javaSource=state.javaSource||'';$('name').value=name;editorMode();render();changed();}
  function changed(){
    lastSnapshot=rawSnapshot();
    $('saveState').textContent=snapshot()===saved?'已保存':'草稿 · 未保存';
    $('undo').disabled=!history.length;$('redo').disabled=!future.length;
    try{localStorage.setItem(draftKey,JSON.stringify({project:project,name:name,revision:revision,loadedName:loadedName,javaMode:javaMode,javaSource:javaSource}));}catch(e){}
    clearTimeout(previewTimer);previewTimer=setTimeout(updatePreview,240);
  }
  function mutate(fn){remember();fn();render();changed();}
  function editorMode(){$('editor').classList.toggle('java-mode',javaMode);$('javaSource').hidden=!javaMode;$('javaSource').value=javaSource;['functions','settings','previewToggle','examples'].forEach(k=>$(k).disabled=javaMode);}
  function visibleEditor(){editing=true;draftActive=true;$('welcome').hidden=true;$('editor').hidden=false;$('name').value=name;editorMode();render();changed();if(ws)setTimeout(()=>BL.svgResize(ws),0);}
  function modal(title,content,actions){
    if(modalResolve){modalResolve(false);modalResolve=null;}$('modalContent').onclick=null;
    $('modalContent').innerHTML='<h2>'+esc(title)+'</h2>'+content;$('modalActions').innerHTML='';$('modal').hidden=false;
    return new Promise(resolve=>{modalResolve=resolve;actions.forEach(a=>{const b=document.createElement('button');b.textContent=a.label;if(a.primary)b.className='primary';b.onclick=()=>{$('modal').hidden=true;if(modalResolve===resolve)modalResolve=null;resolve(a.value);};$('modalActions').appendChild(b);});});
  }
  async function discard(){return !draftActive || snapshot()===saved || await modal('离开当前草稿？','<p>尚未保存到脚本目录的修改会被替换。你也可以先取消，保存或下载项目。</p>',[{label:'取消',value:false},{label:'继续',value:true,primary:true}]);}
  async function newProject(){if(!await discard())return;javaMode=false;javaSource='';project=blank();name='MyScript';revision='';loadedName='';saved='';history=[];future=[];visibleEditor();}
  async function newJava(){if(!await discard())return;javaMode=true;project=blank();name='CustomScript';javaSource='import gale.easy.GaleScript;\nimport gale.easy.ScriptSetting;\nimport java.util.*;\n\npublic final class CustomScript extends GaleScript {\n    @Override public List<ScriptSetting> settings() {\n        return Arrays.asList(ScriptSetting.text("Message", "Hello, Gale!"));\n    }\n    @Override public void onEnable() {\n        print(setting("Message"));\n    }\n    @Override public void onRender() {\n        hud("My HUD", 20, 20, "#a28aff");\n    }\n}\n';revision='';loadedName='';saved='';history=[];future=[];visibleEditor();}
  function examplesHTML(){return '<div class="example-grid">'+[['hud','玩家仪表盘','HUD 文字、生命值、速度和 FPS'],['sprint','智能疾跑','移动、地面和潜行条件'],['counter','计数与列表','重复、列表与持久变量'],['custom','可复用计算器','我的积木 · 参数 · 返回值'],['panel','自定义 HUD 面板','滑块 · 颜色 · 圆角 · 动态生命条']].map(e=>'<button data-example="'+e[0]+'"><span class="example-icon purple">'+(e[0]==='hud'?'Aa':e[0]==='sprint'?'↗':'#')+'</span><div><strong>'+e[1]+'</strong><small>'+e[2]+'</small></div></button>').join('')+'</div>';}
  function showExamples(){modal('从示例开始',examplesHTML(),[{label:'关闭',value:false}]);}
  async function loadExample(type){
    if(!await discard())return;$('modal').hidden=true;
    javaMode=false;project=blank();name={hud:'PlayerDashboard',sprint:'SmartSprint',counter:'ListNotebook',custom:'ReusableCalculator',panel:'CustomDashboard'}[type];project.title=name;
    if(type==='hud')project.stacks=[stack('render',[
      node('hud',{text:expr('join','Player: ',sense('name')),x:12,y:12,color:'#b6a3ff'}),
      node('hud',{text:expr('join','Health: ',sense('health')),x:12,y:28,color:'#ffffff'}),
      node('hud',{text:expr('join','Speed: ',sense('speed')),x:12,y:44,color:'#8fd5ae'}),
      node('hud',{text:expr('join','FPS: ',sense('fps')),x:12,y:60,color:'#a4c4f1'})])];
    if(type==='sprint')project.stacks=[stack('tick',[node('sprint',{value:expr('and',sense('moving'),expr('and',sense('onGround'),node('not',{value:sense('sneaking')})))})])];
    if(type==='counter')project.stacks=[stack('enable',[node('set',{name:'counter',value:0}),node('listClear',{name:'items'}),node('repeat',{count:5},[
      node('change',{name:'counter',value:1}),node('listAdd',{name:'items',value:node('get',{name:'counter'})}),node('print',{text:expr('join','Item: ',node('get',{name:'counter'}))})
    ])]),stack('render',[node('hud',{text:expr('join','List size: ',node('listSize',{name:'items'})),x:12,y:12,color:'#f0b5d2'})],35,420)];
    if(type==='custom'){
      project.functions=[{name:'双倍',parameters:[{name:'value',type:'number'}],returnType:'number',body:[],result:{op:'mul',args:{a:{op:'argument',args:{name:'value'}},b:2}},x:650,y:35}];syncDefinitions();
      project.stacks=[stack('enable',[node('print',{text:node('result:双倍',{value:21})})])];
    }
    if(type==='panel'){
      project.category='RENDER';project.settings=[{name:'X',type:'number',value:20,min:0,max:1500,step:1},{name:'Y',type:'number',value:20,min:0,max:1000,step:1},{name:'Accent',type:'color',value:'#a28aff'},{name:'Title',type:'text',value:'My Gale HUD'}];syncDefinitions();
      const setting=n=>node('setting:'+n,{}),px=d=>expr('add',setting('X'),d),py=d=>expr('add',setting('Y'),d);
      project.stacks=[stack('render',[node('rounded',{x:setting('X'),y:setting('Y'),width:180,height:65,radius:8,color:'#d9151b2c'}),node('scaledText',{text:setting('Title'),x:px(12),y:py(10),scale:1.2,color:setting('Accent')}),node('hud',{text:expr('join','Health: ',sense('health')),x:px(12),y:py(29),color:'#ffffff'}),node('rect',{x:px(12),y:py(49),width:156,height:5,color:'#333d57'}),node('rect',{x:px(12),y:py(49),width:expr('mul',expr('div',sense('health'),sense('maxHealth')),156),height:5,color:setting('Accent')})])];
    }
    revision='';loadedName='';saved='';history=[];future=[];visibleEditor();
  }
  function renderCategories(){syncDefinitions();defineAll();refreshToolbox();if(category&&category!=='events')selectCategory(category);}
  function renderPalette(){refreshToolbox();}
  function socket(value,path){
    let content;
    if(value&&typeof value==='object')content=reporter(value,path)+'<button class="clear-value" data-path="'+pathAttr(path)+'" title="移除数值积木">×</button>';
    else if(typeof value==='boolean')content='<select class="value-input" data-path="'+pathAttr(path)+'" data-type="boolean"><option value="true"'+(value?' selected':'')+'>真</option><option value="false"'+(!value?' selected':'')+'>假</option></select>';
    else content='<input class="value-input" data-path="'+pathAttr(path)+'" data-type="'+typeof value+'" type="'+(typeof value==='number'?'number':'text')+'" value="'+esc(value)+'" maxlength="8192">';
    return '<span class="socket" data-path="'+pathAttr(path)+'">'+content+'<button class="add-value" data-path="'+pathAttr(path)+'" title="插入数值 / 条件积木">＋</button></span>';
  }
  function fields(n,path){const d=defs[n.op];return d.fields.map(f=>{
    const p=path.concat('args',f[0]),v=n.args[f[0]];
    let field;
    if(f[2]==='plain')field='<input class="plain-field value-input" data-path="'+pathAttr(p)+'" value="'+esc(v)+'" maxlength="64">';
    else if(f[2]==='sense')field='<select class="plain-field value-input" data-path="'+pathAttr(p)+'">'+Object.keys(senses).map(s=>'<option value="'+s+'"'+(v===s?' selected':'')+'>'+senses[s]+'</option>').join('')+'</select>';
    else field=socket(v,p);
    return (f[1]?'<span class="field-label">'+esc(f[1])+'</span>':'')+field;
  }).join(' ');}
  function reporter(n,path){const d=defs[n.op];return '<span class="reporter-node" data-path="'+pathAttr(path)+'" data-op="'+n.op+'" style="--c:'+colors[d.cat]+'">'+esc(d.label)+' '+fields(n,path)+'</span>';}
  function bodyHTML(body,path){let h='';for(let i=0;i<=body.length;i++){
    h+='<div class="dropzone" data-path="'+pathAttr(path)+'" data-index="'+i+'">'+(!body.length?'拖入动作积木':'')+'</div>';
    if(i<body.length)h+=blockHTML(body[i],path.concat(i));
  }return h;}
  function blockHTML(n,path){const d=defs[n.op];let h='<div class="block" data-path="'+pathAttr(path)+'" data-op="'+n.op+'" style="--c:'+colors[d.cat]+'"><div class="block-line"><span class="field-label">'+esc(d.label)+'</span> '+fields(n,path)+'<button class="block-remove" data-path="'+pathAttr(path)+'" title="删除积木">×</button></div>';
    if(d.body)h+='<div class="block-body">'+bodyHTML(n.body,path.concat('body'))+'</div>';
    if(d.otherwise)h+='<div class="else-label">否则</div><div class="block-body">'+bodyHTML(n.otherwise,path.concat('otherwise'))+'</div>';
    return h+'</div>';
  }
  function render(){
    syncDefinitions();defineAll();refreshToolbox();
    if(!$('editor').hidden||ws)projectToWorkspace();
    lastSnapshot=rawSnapshot();
  }
  function setPath(path,value){const p=get(path.slice(0,-1));p[path[path.length-1]]=value;}
  function removePath(path){const parent=get(path.slice(0,-1)),key=path[path.length-1];if(Array.isArray(parent))parent.splice(key,1);else parent[key]='';}
  function removeObject(obj){
    function visit(parent){if(!parent||typeof parent!=='object')return false;for(const key of Object.keys(parent)){if(parent[key]===obj){if(Array.isArray(parent))parent.splice(Number(key),1);else parent[key]='';return true;}if(visit(parent[key]))return true;}return false;}visit(project);
  }
  function addEvent(event,x,y){mutate(()=>project.stacks.push(stack(event,[],x || 35+project.stacks.length*30,y || 35+project.stacks.length*30)));}
  function menu(items,anchor){const popup=$('popup');popup.innerHTML='';items.forEach(item=>{const b=document.createElement('button');b.textContent=item.label;b.onclick=()=>{popup.hidden=true;item.run();};popup.appendChild(b);});popup.hidden=false;const r=anchor.getBoundingClientRect();popup.style.left=Math.min(r.left,window.innerWidth-290)+'px';popup.style.top=Math.max(8,Math.min(r.bottom+6,window.innerHeight-popup.offsetHeight-12))+'px';}
  async function updatePreview(){
    if(javaMode){source=javaSource;return;}
    const id=++previewSerial;
    try{const result=await api('preview',{name:name,project:project});if(id!==previewSerial)return;source=result.source;$('source').textContent=source;$('source').classList.remove('error-text');}
    catch(e){if(id!==previewSerial)return;source='';$('source').textContent=e.message;$('source').classList.add('error-text');}
  }
  async function refresh(){
    if(refreshing)return;refreshing=true;
    try{
      const result=await api('list');scripts=result.scripts;
      try{b4Scripts=(await api('b4list')).scripts||[];}catch(e){b4Scripts=[];}
      $('connection').textContent=result.loading?'编译中…':'已连接 Gale';$('count').textContent=scripts.length;
      $('globalError').textContent=result.systemError || (!result.compiler?'当前 Java 没有编译器：请使用 JDK 8 启动 Minecraft。':'');renderLibrary();
    }catch(e){$('connection').textContent='连接已断开';$('globalError').textContent=e.message;}finally{refreshing=false;}
  }
  function renderLibrary(){
    const q=$('searchScripts').value.toLowerCase();
    $('scripts').innerHTML=scripts.filter(s=>s.name.toLowerCase().includes(q)).map(s=>'<div class="script-row '+(selected===s.name?'active':'')+'" data-script="'+esc(s.name)+'"><div class="script-line"><span class="state-dot '+(s.error?'error':s.enabled?'on':'')+'"></span><span class="script-name">'+esc(s.name)+'</span></div><small>'+esc(s.error?'存在错误':s.enabled?'正在运行':s.loaded?'已加载 · 已关闭':'等待加载')+'</small></div>').join('') || '<p class="empty-library">还没有脚本。<br>从一个示例开始吧。</p>';
    const b4=b4Scripts.filter(s=>s.toLowerCase().includes(q));
    if(b4.length)$('scripts').innerHTML+='<div class="library-group">Raven B4 脚本 · 可转成积木</div>'+b4.map(s=>'<div class="script-row b4-row '+(selected==='b4:'+s?'active':'')+'" data-b4script="'+esc(s)+'"><div class="script-line"><span class="state-dot b4"></span><span class="script-name">'+esc(s)+'</span></div><small>galemod/scripts</small></div>').join('');
  }
  async function selectB4Script(file){
    if(!await discard())return;selected='b4:'+file;editing=false;draftActive=false;$('editor').hidden=true;$('welcome').hidden=false;renderLibrary();
    const result=await api('b4read',{file:file});
    const details=$('details');details.hidden=false;details.innerHTML='<h2>'+esc(file)+'</h2><div class="detail-actions"><button id="convertSelected" class="primary">转成积木打开</button></div><p class="muted">Gale 运行的 Raven B4 脚本（galemod/scripts）。转换后是一个新的积木脚本，原来的文件不会改。</p><pre>'+esc(result.source)+'</pre>';
    $('convertSelected').onclick=guard(()=>convertToBlocks(result.source,file));
    details.scrollIntoView({block:'nearest'});
  }
  async function selectScript(n){
    if(!await discard())return;selected=n;editing=false;draftActive=false;$('editor').hidden=true;$('welcome').hidden=false;renderLibrary();
    const result=await api('read',{name:n}),item=scripts.find(s=>s.name===n) || {};
    const details=$('details');details.hidden=false;details.innerHTML='<h2>'+esc(n)+'</h2><div class="detail-actions"><button id="openSelected" class="primary">'+(result.project?'打开 Easy Mode':'编辑 Java')+'</button><button id="toggleSelected">'+(item.enabled?'关闭脚本':'启用脚本')+'</button><button id="runtimeSettings">参数设置</button><button id="detailRefresh">刷新状态</button></div><p class="error-text">'+esc(item.error || '')+'</p><pre>'+esc(result.source)+'</pre>';
    if(!result.project){$('openSelected').insertAdjacentHTML('afterend','<button id="convertSelected">转成积木打开</button>');$('convertSelected').onclick=guard(()=>convertToBlocks(result.source,n));}
    $('openSelected').onclick=()=>{javaMode=!result.project;javaSource=javaMode?result.source:'';project=result.project||blank();name=n;loadedName=n;revision=result.revision;history=[];future=[];saved=snapshot();visibleEditor();};
    $('runtimeSettings').onclick=guard(()=>runtimeSettings(n));
    $('toggleSelected').onclick=guard(async()=>{await api('toggle',{name:n});await refresh();await selectScript(n);});
    // in a small window the details are below the examples: bring them into view
    details.scrollIntoView({block:'nearest'});
    $('detailRefresh').onclick=guard(async()=>{await refresh();await selectScript(n);});
  }
  async function save(){
    const savedAt=snapshot(),requestedName=name;
    $('save').disabled=true;
    try{const result=await api(javaMode?'saveJava':'save',{name:name,project:project,source:javaSource,revision:name===loadedName?revision:''});
      revision=result.revision;loadedName=requestedName;saved=savedAt;changed();toast('已保存项目，正在编译。回到脚本列表后可启用。');await refresh();
    }finally{$('save').disabled=false;}
  }
  function download(filename,text,type){const blob=new Blob([text],{type:type}),url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=filename;document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),1000);}
  function walk(value,fn){if(!value||typeof value!=='object')return;fn(value);Object.values(value).forEach(v=>{if(v&&typeof v==='object')walk(v,fn);});}
  function prune(value,match){if(!value||typeof value!=='object')return value;if(match(value))return null;if(Array.isArray(value))return value.map(v=>prune(v,match)).filter(v=>v!==null);Object.keys(value).forEach(k=>{const v=prune(value[k],match);value[k]=v===null?'':v;});return value;}
  function deleteFunction(index){const name=project.functions[index].name;project.functions.splice(index,1);prune(project,n=>n.op==='custom:'+name||n.op==='result:'+name);}
  function options(types,selected){return Object.keys(types).map(t=>'<option value="'+t+'"'+(t===selected?' selected':'')+'>'+esc(types[t])+'</option>').join('');}
  function labelInput(label,id,value,type='text'){return '<label class="form-field">'+esc(label)+'<input id="'+id+'" type="'+type+'" value="'+esc(value)+'"></label>';}
  function paramRow(p){return '<div class="param-row"><input class="param-name" placeholder="参数名称" value="'+esc(p.name)+'"><select class="param-type">'+options({number:'数字',text:'文字',boolean:'真假',any:'任意值'},p.type)+'</select><button class="remove-param">×</button></div>';}
  async function functionForm(index){
    const old=index===undefined?null:project.functions[index],f=old?copy(old):{name:'计算',parameters:[{name:'value',type:'number'}],returnType:'number',body:[],result:0,x:650,y:35+(project.functions||[]).length*260};
    const promise=modal(old?'编辑自定义积木':'定义我的积木',labelInput('积木名称','fnName',f.name)+'<label class="form-field">返回类型<select id="fnReturn">'+options(typeNames,f.returnType)+'</select></label><p>参数可通过“自定义积木参数”积木读取。定义的动作与返回值都可拖拽编辑。</p><div id="paramRows">'+f.parameters.map(paramRow).join('')+'</div><button id="addParam">＋ 添加参数</button>',[{label:'取消',value:false},{label:'保存定义',value:true,primary:true}]);
    $('addParam').onclick=()=>{if($('paramRows').children.length>=16)return;$('paramRows').insertAdjacentHTML('beforeend',paramRow({name:'arg'+($('paramRows').children.length+1),type:'number'}));};
    $('paramRows').onclick=e=>{if(e.target.closest('.remove-param'))e.target.closest('.param-row').remove();};
    if(!await promise)return;const nextName=$('fnName').value.trim(),params=Array.from($('paramRows').children).map(r=>({name:r.querySelector('.param-name').value.trim(),type:r.querySelector('.param-type').value}));
    if(!nextName||nextName.length>64||params.some(p=>!p.name||p.name.length>64)||new Set(params.map(p=>p.name)).size!==params.length)throw new Error('积木和参数名称不能空白或重复');
    if((project.functions||[]).some((g,i)=>i!==index&&g.name===nextName))throw new Error('已有同名自定义积木');
    const returnType=$('fnReturn').value;
    mutate(()=>{
      if(!project.functions)project.functions=[];
      if(old){if(returnType==='void')prune(project,n=>n.op==='result:'+old.name);const migrate=n=>{if(n.op==='custom:'+old.name||n.op==='result:'+old.name){n.op=(n.op.startsWith('custom:')?'custom:':'result:')+nextName;const previous=n.args;n.args={};params.forEach((p,i)=>n.args[p.name]=old.parameters[i]&&previous[old.parameters[i].name]!==undefined?previous[old.parameters[i].name]:p.type==='number'?0:p.type==='boolean'?false:'');}};walk(project,migrate);walk(f,migrate);walk(f,n=>{if(n.op==='argument'){const i=old.parameters.findIndex(p=>p.name===n.args.name);if(i>=0&&params[i])n.args.name=params[i].name;}});}
      f.name=nextName;f.parameters=params;f.returnType=returnType;if(!old||old.returnType==='void')f.result=returnType==='number'?0:returnType==='boolean'?false:'';
      if(index===undefined){if(project.functions.length>=64)throw new Error('最多 64 个自定义积木');project.functions.push(f);}else project.functions[index]=f;
    });category='custom';renderCategories();if(ws){const b=ws.getTopBlocks(false).find(x=>/^gale_define/.test(x.type)&&x.getFieldValue('NAME')===f.name);if(b)ws.centerOnBlock(b.id);}
  }
  const categories={SCRIPTS:'脚本',RENDER:'渲染',COMBAT:'战斗',MOVEMENT:'移动',PLAYER:'玩家',WORLD:'世界',MINIGAMES:'小游戏',OPTIMIZE:'优化',ASSIST:'辅助',CLIENT:'客户端'};
  async function projectSettings(){
    const settings=project.settings||[];
    const promise=modal('脚本与模块参数','<label class="form-field">模块分类<select id="moduleCategory">'+options(categories,project.category||'SCRIPTS')+'</select></label>'+labelInput('说明','moduleDescription',project.description||'')+'<div class="settings-list">'+settings.map((s,i)=>'<div><strong>'+esc(s.name)+'</strong><small>'+esc(s.type)+' · '+esc(s.value)+'</small><button data-edit-setting="'+i+'">编辑</button><button data-delete-setting="'+i+'">删除</button></div>').join('')+'</div><button id="addSetting">＋ 添加脚本参数</button><p>保存并编译后，这些参数会出现在模块的参数设置和 ClickGUI 中。积木可读取当前参数值。</p>',[{label:'关闭',value:true,primary:true}]);
    function commitMeta(){project.category=$('moduleCategory').value;project.description=$('moduleDescription').value;}
    $('addSetting').onclick=guard(async()=>{remember();commitMeta();changed();$('modal').hidden=true;await settingForm();});
    $('modalContent').onclick=guard(async e=>{let b=e.target.closest('[data-edit-setting]');if(b){remember();commitMeta();$('modal').hidden=true;await settingForm(Number(b.dataset.editSetting));return;}b=e.target.closest('[data-delete-setting]');if(b){const n=project.settings[Number(b.dataset.deleteSetting)].name;remember();commitMeta();project.settings.splice(Number(b.dataset.deleteSetting),1);prune(project,v=>v.op==='setting:'+n);render();changed();$('modal').hidden=true;await projectSettings();}});
    await promise;if($('moduleCategory')){remember();commitMeta();changed();}
  }
  async function settingForm(index){
    const old=index===undefined?null:project.settings[index],s=old?copy(old):{name:'HUD X',type:'number',value:20,min:0,max:1000,step:1,options:['Default','Compact']};
    const promise=modal('定义脚本参数',labelInput('名称','settingName',s.name)+'<label class="form-field">控件类型<select id="settingType">'+options({number:'数字滑块',boolean:'开关',choice:'下拉选项',text:'文字',color:'颜色'},s.type)+'</select></label>'+labelInput('默认值（开关填写 true 或 false）','settingDefault',s.value)+'<div class="form-grid">'+labelInput('最小值','settingMin',s.min===undefined?0:s.min,'number')+labelInput('最大值','settingMax',s.max===undefined?100:s.max,'number')+labelInput('步长','settingStep',s.step||1,'number')+'</div>'+labelInput('选项（用逗号分隔）','settingOptions',(s.options||['Default','Compact']).join(', ')),[{label:'取消',value:false},{label:'保存参数',value:true,primary:true}]);
    if(!await promise)return;const name=$('settingName').value.trim(),type=$('settingType').value,value=$('settingDefault').value;
    if(!name||name.length>64||(project.settings||[]).some((p,i)=>i!==index&&p.name.replace(/ /g,'').toLowerCase()===name.replace(/ /g,'').toLowerCase()))throw new Error('参数名称为空或重复');
    Object.assign(s,{name:name,type:type,value:type==='number'?Number(value):type==='boolean'?value==='true':value,min:Number($('settingMin').value),max:Number($('settingMax').value),step:Number($('settingStep').value),options:$('settingOptions').value.split(/[,，]/).map(x=>x.trim()).filter(Boolean)});
    if(type==='boolean'&&!['true','false'].includes(value))throw new Error('开关默认值应填写 true 或 false');
    if(type==='number'&&(![s.value,s.min,s.max,s.step].every(Number.isFinite)||s.min>s.max||s.step<=0||s.value<s.min||s.value>s.max))throw new Error('数字参数的默认值、范围或步长无效');
    if(type==='choice'&&!s.options.includes(s.value))throw new Error('默认值必须在选项列表中');if(type==='color'&&!/^#([\da-f]{6}|[\da-f]{8})$/i.test(value))throw new Error('颜色请填写 #RRGGBB 或 #AARRGGBB');
    mutate(()=>{if(!project.settings)project.settings=[];if(index===undefined)project.settings.push(s);else{project.settings[index]=s;walk(project,n=>{if(n.op==='setting:'+old.name)n.op='setting:'+name;});}});category='settings';renderCategories();
  }
  async function runtimeSettings(scriptName){
    const response=await api('settings',{name:scriptName}),list=response.settings;
    const html=list.map((s,i)=>'<label class="form-field">'+esc(s.name)+(s.type==='choice'?'<select id="liveSetting'+i+'">'+s.options.map(v=>'<option'+(v===s.value?' selected':'')+'>'+esc(v)+'</option>').join('')+'</select>':s.type==='boolean'?'<select id="liveSetting'+i+'">'+options({true:'开启',false:'关闭'},String(s.value))+'</select>':'<input id="liveSetting'+i+'" value="'+esc(s.value)+'"'+(s.type==='number'?' type="number" min="'+s.min+'" max="'+s.max+'" step="'+s.step+'"':'')+'>')+'</label>').join('');
    if(!await modal(scriptName+' · 参数',html||'<p>此脚本未声明参数。可在 Easy Mode 的“模块参数”中添加。</p>',[{label:'取消',value:false},{label:'应用',value:true,primary:true}]))return;
    for(let i=0;i<list.length;i++)await api('setSetting',{name:scriptName,setting:list[i].name,value:$('liveSetting'+i).value});toast('参数已应用并自动保存');
  }
  function validateProject(p){
    syncDefinitions(p);try{
    let count=0;
    function val(n,depth){if(++count>32768||depth>64)throw new Error('项目太大或嵌套太深');if(!n||typeof n!=='object')return;
      const d=defs[n.op];if(!d||!n.args||typeof n.args!=='object')throw new Error('包含不支持的积木');
      d.fields.forEach(f=>{if(!(f[0] in n.args))throw new Error('积木缺少参数');val(n.args[f[0]],depth+1);});
      if(d.body)body(n.body,depth+1);if(d.otherwise)body(n.otherwise,depth+1);
    }
    function body(b,d){if(!Array.isArray(b))throw new Error('积木列表格式错误');b.forEach(n=>{val(n,d);if(defs[n.op].reporter)throw new Error('数值积木不能作为动作');});}
    if(!p||p.version!==1||!Array.isArray(p.stacks)||p.stacks.length>64)throw new Error('不是 Gale Easy v1 项目');
    p.stacks.forEach((s,i)=>{if(!eventNames[s.event])throw new Error('不支持的事件');body(s.body,0);s.x=Number.isFinite(s.x)?Math.max(0,Math.min(10000,s.x)):35;s.y=Number.isFinite(s.y)?Math.max(0,Math.min(10000,s.y)):35+i*60;});
    if((p.functions||[]).length>256||(p.settings||[]).length>160)throw new Error('定义数量过多');(p.functions||[]).forEach(f=>{if(!f.name||!typeNames[f.returnType]||(f.parameters||[]).length>16)throw new Error('自定义积木定义无效');body(f.body,0);if(f.returnType!=='void')val(f.result,0);});return p;
    }finally{syncDefinitions(project);}
  }
  document.addEventListener('click',guard(async function(e){
    const t=e.target;
    if(t.closest('#addFunction')){await functionForm();return;}
    if(t.closest('#defineSettings')){await projectSettings();return;}
    if(t.closest('.edit-function')){await functionForm(Number(t.closest('.edit-function').dataset.index));return;}
    if(t.closest('.delete-function')){const i=Number(t.closest('.delete-function').dataset.index);if(await modal('删除自定义积木？','<p>定义和调用此定义的积木都会删除，可撤销。</p>',[{label:'取消',value:false},{label:'删除',value:true}]))mutate(()=>deleteFunction(i));return;}
    if(!t.closest('#popup')&&!t.closest('.add-value')&&!t.closest('#projectMenu'))$('popup').hidden=true;
    const example=t.closest('[data-example]');if(example){await loadExample(example.dataset.example);return;}
    const cat=t.closest('[data-category]');if(cat){category=cat.dataset.category;renderCategories();return;}
    const script=t.closest('[data-script]');if(script){await selectScript(script.dataset.script);return;}
    const b4row=t.closest('[data-b4script]');if(b4row){await selectB4Script(b4row.dataset.b4script);return;}
    const close=t.closest('.stack-close');if(close){mutate(()=>project.stacks.splice(Number(close.dataset.stack),1));return;}
    const remove=t.closest('.block-remove,.clear-value');if(remove){mutate(()=>removePath(parsePath(remove)));return;}
    const add=t.closest('.add-value');if(add){const path=parsePath(add);menu(Object.keys(defs).filter(op=>defs[op].reporter&&(!defs[op].api||defs[op].cat===category)).map(op=>({label:defs[op].label,run:()=>mutate(()=>setPath(path,node(op)))})),add);}
  }));
  document.addEventListener('change',e=>{
    if(!e.target.matches('.value-input'))return;
    const t=e.target,p=parsePath(t);let v=t.value;
    if(t.dataset.type==='number'){v=Number(v);if(!Number.isFinite(v)){toast('请输入有限数字',true);return;}}
    if(t.dataset.type==='boolean')v=v==='true';mutate(()=>setPath(p,v));
  });
  document.addEventListener('keydown',guard(async function(e){
    if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='s'){e.preventDefault();if(editing)await save();}
    if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='z'&&!e.target.closest('input,select,textarea')){e.preventDefault();if(e.shiftKey){if(future.length){history.push(snapshot());restore(future.pop());}}else if(history.length){future.push(snapshot());restore(history.pop());}}
    if(e.key==='Escape'){$('popup').hidden=true;if(drag){restore(drag.before);if(drag.ghost)drag.ghost.remove();drag=null;document.body.classList.remove('dragging');}pending=null;}
  }));
  $('new').onclick=guard(newProject);$('start').onclick=guard(newProject);
  $('newJava').onclick=guard(newJava);$('functions').onclick=guard(()=>functionForm());$('settings').onclick=guard(projectSettings);
  $('javaSource').oninput=()=>{javaSource=$('javaSource').value;changed();};
  $('library').onclick=()=>{editing=false;$('editor').hidden=true;$('welcome').hidden=false;refresh();};
  $('reload').onclick=guard(async()=>{await api('reload');toast('正在后台编译脚本');refresh();});
  $('folder').onclick=guard(()=>api('folder'));
  $('searchScripts').oninput=renderLibrary;$('findBlocks').oninput=()=>{blockSearch=$('findBlocks').value;if(blockSearch.trim())selectCategory('search');else selectCategory(category||'events');};
  $('save').onclick=guard(save);$('examples').onclick=showExamples;$('emptyExample').onclick=showExamples;
  $('name').onchange=()=>{remember();name=$('name').value.trim();project.title=name;changed();};
  $('undo').onclick=()=>{if(history.length){future.push(snapshot());restore(history.pop());}};
  $('redo').onclick=()=>{if(future.length){history.push(snapshot());restore(future.pop());}};
  $('previewToggle').onclick=()=>{$('preview').hidden=!$('preview').hidden;updatePreview();if(ws)setTimeout(()=>BL.svgResize(ws),0);};$('closePreview').onclick=()=>{$('preview').hidden=true;};
  $('exportJava').onclick=guard(async()=>{await updatePreview();if(!source)throw new Error('项目存在错误，无法导出');if(javaMode){if(embedded){await save();toast('Java 源码已保存到脚本目录');}else download(name+'.java',javaSource,'text/x-java-source');return;}if(embedded||typeof window.mcefQuery==='function'){await api('exportJava',{name:name,project:project});toast('已导出到脚本目录的 exports 文件夹');}else download(name+'.java',source,'text/x-java-source');});
  $('arrange').onclick=()=>{if(ws)ws.cleanUp();};
  $('zoomIn').onclick=()=>{if(ws)ws.zoomCenter(1);};$('zoomOut').onclick=()=>{if(ws)ws.zoomCenter(-1);};$('zoomLabel').onclick=()=>{if(ws){ws.setScale(.8);ws.scrollCenter();}};
  $('projectMenu').onclick=()=>menu([
    {label:'导出积木项目 (.gale.json)',run:guard(async()=>{if(embedded||typeof window.mcefQuery==='function'){await api('exportProject',{name:name,project:project});toast('已导出到脚本目录的 exports 文件夹');}else download(name+'.gale.json',JSON.stringify(project,null,2),'application/json');})},
    {label:'打开积木项目…',run:()=>$('importFile').click()},
    {label:'把 Java / Raven B4 脚本转成积木…',run:()=>$('importScript').click()},
    {label:'新建项目',run:guard(newProject)},
    {label:'编辑器说明',run:()=>modal('像搭积木一样编程','<p>1. 从左边的“事件”拖一个帽子积木到工作区。<br>2. 把动作积木拼到帽子下面，或塞进“如果”“重复”的缺口里。<br>3. 圆形和六边形的积木放进白色的输入框。不用的积木拖回左边就删掉了，右键积木可以复制、删除、编辑我的积木。<br>4. 点“保存脚本”，编译完成后到脚本列表启用。<br><br>变量保存在当前脚本实例中。重复最多 1000 次，单次事件最多 10000 步。持续任务请放入“每个游戏刻”。<br><br>“Gale 函数”和各个“B4”分类里是客户端能调用的全部 API：有返回值的放进输入槽，动作直接拖进事件。B4 对象（实体、Vec3、数据包…）先用返回它的积木取得，再放进下一个积木的“对象”槽。“当发出 / 收到数据包”事件里，用事件字段 packet 取得数据包，packetName 取得包名，修改 cancelled 为真即可拦截。列表从第 1 项开始。聊天输出仅本地显示。<br><br>左上角按键名称可通过感知积木获取，例如 R、SPACE。HUD 绘制仅在渲染事件生效。草稿会暂存在此浏览器中。</p>',[{label:'明白',value:true,primary:true}])}
  ],$('projectMenu'));
  $('importScript').onchange=guard(async function(){
    const f=this.files[0];this.value='';if(!f)return;if(f.size>2*1024*1024)throw new Error('脚本不能超过 2 MiB');
    const text=await new Promise((resolve,reject)=>{const r=new FileReader();r.onload=()=>resolve(r.result);r.onerror=reject;r.readAsText(f);});
    await convertToBlocks(text,f.name);
  });
  $('importFile').onchange=guard(async function(){
    const f=this.files[0];this.value='';if(!f)return;if(f.size>2*1024*1024)throw new Error('项目不能超过 2 MiB');
    const data=await new Promise((resolve,reject)=>{const r=new FileReader();r.onload=()=>resolve(r.result);r.onerror=reject;r.readAsText(f);});
    const p=validateProject(JSON.parse(data));if(!await discard())return;
    javaMode=false;javaSource='';project=p;name=/^[A-Za-z][A-Za-z0-9_]{0,47}$/.test(p.title)?p.title:'ImportedScript';revision='';loadedName='';saved='';history=[];future=[];visibleEditor();
  });
  window.addEventListener('beforeunload',e=>{if(editing&&snapshot()!==saved){e.preventDefault();e.returnValue='';}});
  $('returnGame').hidden=!embedded;$('returnGame').onclick=guard(()=>api('close'));
  renderCategories();refresh();setInterval(refresh,1800);
  // the new blocks show once no block is being dragged (a re-render would drop the drag)
  loadCatalog().then(function show(){if(ws&&ws.isDragging&&ws.isDragging()){setTimeout(show,200);return;}syncDefinitions();defineAll();refreshToolbox();if(editing)projectToWorkspace();});
  try{const d=JSON.parse(localStorage.getItem(draftKey));if(d&&d.project){validateProject(d.project);$('start').textContent='恢复上次草稿 →';$('start').onclick=()=>{project=d.project;javaMode=!!d.javaMode;javaSource=d.javaSource||'';name=d.name;revision=d.revision || '';loadedName=d.loadedName || '';visibleEditor();};}}catch(e){}
}());
