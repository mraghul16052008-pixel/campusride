import { mountHero } from './mountHero'

function setStyle(el: HTMLElement | SVGElement, key: string, value: number | string) {
  const next = String(value);
  if (el.style.getPropertyValue(key) !== next) el.style.setProperty(key,next);
}

export function startLandingMotion(root:HTMLElement) {
  if (typeof window.matchMedia !== 'function' || typeof SVGElement.prototype.getBoundingClientRect !== 'function' ||
    typeof root.querySelector<SVGPathElement>('#atlas-route')?.getTotalLength !== 'function') return;
  const one=<T extends Element = HTMLElement>(selector:string)=>root.querySelector<T>(selector)!;
  const systemMotion=matchMedia('(prefers-reduced-motion: reduce)');
  const reduced={get matches(){return systemMotion.matches||document.documentElement.hasAttribute('data-reduce-motion')}};
  const hero=mountHero(one('[data-hero-3d]'),()=>reduced.matches);
  let previousPhase='';
const nav=one('.navshell');
const scene=one('.scene'), sticky=one('.scene-main'), roles=one('.roles'), stack=one('.stack'), last=one('#access'), rev=[...root.querySelectorAll<HTMLElement>('.reveal')];
const bridges=[...root.querySelectorAll<HTMLElement>('.handoff')].map(el=>{const path=el.querySelector<SVGPathElement>('.track')!, base=el.querySelector<SVGPathElement>('.under')!, length=base.getTotalLength();path.removeAttribute('pathLength');path.removeAttribute('stroke-dasharray');path.removeAttribute('stroke-dashoffset');const marker=document.createElement('b');marker.className='travel-dot';el.append(marker);return {el,path,marker,base,length,progress:-1,samples:Array.from({length:81},(_,i)=>base.getPointAtLength(i*length/80))}});const faqItems=[...root.querySelectorAll<HTMLElement>('.faqitem')];
const clamp=(x:number,a=0,b=1)=>Math.min(b,Math.max(a,x)), atlasRoute=one<SVGPathElement>('#atlas-route');let raf=0;
const easeMotion=(x:number)=>x*x*(3-2*x);
const motionValues=new Map<string | object, number>();
let lastMotionAt=0,lastY:number|null=null, motionDt=16, jumpMotion=true, hasMotionTail=false;
function startMotion(now:number,h:number){
  motionDt=Math.min(46,Math.max(1,now-lastMotionAt||16));
  const y=scrollY;
  jumpMotion=reduced.matches||lastY===null||Math.abs(y-lastY)>h*.6||now-lastMotionAt>190;
  hasMotionTail=false;
  lastMotionAt=now;lastY=y;
}
// Track scroll directly, with a short settle on visuals only. Nearby inputs can reverse immediately.
function soft(key:string | object,target:number){
  const old=motionValues.get(key);
  const delta=typeof old==='number'?target-old:0;
  if(jumpMotion||old===undefined||Math.abs(delta)<.0018){
    motionValues.set(key,target);return target;
  }
  const x=old+delta*(1-Math.exp(-motionDt/24));
  motionValues.set(key,x);hasMotionTail=true;return x;
}
const roleTrack=one('.role-track'), roleLayout=one('.roles-layout'), roleCards=Array.from(one('.role-cards').querySelectorAll<HTMLElement>('.role-card')), roleMarkers=Array.from(one('.role-index').querySelectorAll<HTMLElement>('li'));
let heroPin=0, heroTravel=1, heroIsPinned=false;
let tripPin=0, tripTravel=1, tripIsPinned=false;
const phone=matchMedia('(max-width:600px)');let roleMode=false, roleStep=1, rolePin=0, roleActive=-1;
function measureLayout(){
  const viewportHeight=document.documentElement.clientHeight || innerHeight;
  setStyle(root,'--landing-nav-height',nav.offsetHeight+'px');
  // An oversized hero should scroll normally rather than stick behind the nav.
  scene.classList.remove('scene-unpinned');
  heroPin=parseFloat(getComputedStyle(sticky).top)||0;
  heroIsPinned=getComputedStyle(sticky).position==='sticky'&&sticky.offsetHeight+heroPin<=viewportHeight+1;
  scene.classList.toggle('scene-unpinned',!heroIsPinned);
  heroTravel=Math.max(1,heroIsPinned?scene.offsetHeight-sticky.offsetHeight:sticky.offsetHeight*.78);

  const tripSpace=viewportHeight-nav.offsetHeight-tripCard.offsetHeight;
  tripIsPinned=!reduced.matches && tripSpace>=28;
  tripPin=nav.offsetHeight+Math.max(14,Math.min(92,Math.floor(tripSpace/2)));
  setStyle(tripStory,'--trip-pin',tripPin+'px');
  tripStory.classList.toggle('trip-scrub',tripIsPinned);
  tripTravel=Math.max(1,tripStory.offsetHeight-tripCard.offsetHeight);

  const candidate=!reduced.matches&&viewportHeight>=(phone.matches?730:630);
  roles.classList.toggle('role-scroll',candidate);
  rolePin=parseFloat(getComputedStyle(roleLayout).top)||0;
  roleMode=candidate&&roleLayout.offsetHeight+rolePin+12<=viewportHeight;
  roles.classList.toggle('role-scroll',roleMode);
  if(roleMode)roleStep=Math.max(1,(roleTrack.offsetHeight-roleLayout.offsetHeight)/3.3);
  if(!roleMode){
    roleMarkers.forEach(m=>m.removeAttribute('aria-current'));
    delete roles.dataset.currentRole;
    roles.style.removeProperty('--role-position');
    roleActive=-1;
  }
  tick();
}
function cardDetails(card:HTMLElement,p:number){
  const head=easeMotion(clamp(p/.66));
  const title=easeMotion(clamp((p-.08)/.76));
  const copy=easeMotion(clamp((p-.17)/.78));
  const ink=easeMotion(clamp((p-.23)/.77));
  setStyle(card,'--role-head-x',((head-1)*11)+'px');
  setStyle(card,'--role-title-y',((1-title)*12)+'px');
  setStyle(card,'--role-copy-y',((1-copy)*10)+'px');
  setStyle(card,'--role-ink',.24+.76*ink);
}
function paintRoles(){
  if(!roleMode){
    if(reduced.matches)return;
    const start=innerHeight*.92, travel=innerHeight*.34;
    const positions=roleCards.map(card=>card.getBoundingClientRect().top);
    roleCards.forEach((card,i)=>cardDetails(card,soft(card,clamp((start-positions[i])/travel))));
    return;
  }
  const t=soft('roles',clamp((rolePin-roleTrack.getBoundingClientRect().top)/roleStep,0,3.3));
  // Each card rests fully readable, then changes only over a short part of the scroll.
  const phase=Math.floor(t), within=t-phase;
  const mix=clamp((within-.65)/.34);
  const eased=mix*mix*(3-2*mix);
  const next=Math.min(3,phase+1);
  setStyle(roles,'--role-position',Math.min(3,phase+eased));
  const active=eased>=.5?next:Math.min(3,phase);
  if(active!==roleActive){
    roleMarkers.forEach((m,i)=>i===active?m.setAttribute('aria-current','step'):m.removeAttribute('aria-current'));
    roles.dataset.currentRole=String(active);roleActive=active;
  }
  roleCards.forEach((card,i)=>{
    const outgoing=i===phase&&next!==phase;
    const incoming=i===next&&next!==phase;
    const o=outgoing?1-eased:incoming?eased:i===phase?1:0;
    const offset=outgoing?-eased:incoming?1-eased:0;
    setStyle(card,'--role-opacity',o);
    setStyle(card,'--role-y',21*offset+'px');
    setStyle(card,'--role-x',-6*offset+'deg');
    setStyle(card,'--role-z',incoming?2:1);
    const progress=clamp((t-i+.29)/.58);
    const enter=easeMotion(progress);
    setStyle(card,'--card-slide',((1-enter)*13)+'px');
    setStyle(card,'--card-turn',((1-enter)*-13)+'deg');
    setStyle(card,'--card-scale',.951+.049*enter);
    cardDetails(card,progress);
  });
}

const atlasCards=[...root.querySelectorAll<HTMLElement>('.atlas-step')], atlasShuttle=one<SVGGElement>('#atlas-shuttle');
const atlasPins=[...root.querySelectorAll<SVGGElement>('.atlas-pin')], atlasLabels=['Pickup stop','On the route','Campus stop'];
const tripStory=one('.trip-story'), tripCard=one('.trip-card'), atlasLabel=one('#atlas-label');
const atlasLen=atlasRoute.getTotalLength(), middle={x:335,y:174};
let midAtlas=.5,best=Infinity, atlasLast=-1,atlasWasMotion:boolean|null=null;
for(let j=0;j<=200;j++){
 const p=atlasRoute.getPointAtLength(atlasLen*j/200), d=(p.x-middle.x)**2+(p.y-middle.y)**2;
 if(d<best){best=d;midAtlas=j/200;}
}
function paintAtlas(){
 const motion=!reduced.matches;
 const bounds=tripStory.getBoundingClientRect();
 const guide=innerHeight*.76;
 // Scroll the card at a measured, fixed offset when it fits; short screens keep normal flow.
 const a=soft('atlas',!motion?2:tripIsPinned
  ?2*clamp((tripPin-bounds.top)/tripTravel)
  :2*clamp((guide-bounds.top)/Math.max(1,bounds.height)));
 const ease=easeMotion;
 const phase=a<.35?0:a<1.9?1:2;
 const p=motion?(a<1?midAtlas*ease(a):midAtlas+(1-midAtlas)*ease(a-1)):1;
 const pt=atlasRoute.getPointAtLength(atlasLen*p);
 const left=atlasRoute.getPointAtLength(Math.max(0,atlasLen*p-2)), right=atlasRoute.getPointAtLength(Math.min(atlasLen,atlasLen*p+2));
 const angle=Math.atan2(right.y-left.y,right.x-left.x)*180/Math.PI;
 setStyle(atlasRoute,'stroke-dashoffset',1-p);
 setStyle(tripStory,'--trip-progress',a/2);
 atlasShuttle.setAttribute('transform','translate('+pt.x+' '+pt.y+') rotate('+angle+')');
 setStyle(atlasShuttle,'opacity',motion?1:0);
 if(phase!==atlasLast||motion!==atlasWasMotion){
   atlasCards.forEach((e,i)=>{
    e.classList.toggle('is-active',i===phase&&motion);
    e.classList.toggle('is-passed',i<phase&&motion);
    if(i===phase&&motion)e.setAttribute('aria-current','step');
    else e.removeAttribute('aria-current');
   });
   atlasPins.forEach((e,i)=>e.classList.toggle('is-active',i===phase&&motion));
   atlasLabel.textContent=motion?atlasLabels[phase]:'Pickup to campus';
   atlasLast=phase;atlasWasMotion=motion;
 }

}

function paint(now=performance.now()){raf=0;const h=window.innerHeight;startMotion(now,h);paintRoles();paintAtlas();const vis=(e:Element)=>clamp((h*.96-e.getBoundingClientRect().top)/(h*.6));const sr=scene.getBoundingClientRect();const sc=soft('hero',reduced.matches?1:clamp(((heroIsPinned?heroPin:nav.offsetHeight)-sr.top)/heroTravel));
const compact=innerWidth<=600;const ease=easeMotion;const gate=reduced.matches?0:ease(soft('hero-out',clamp((h*.97-bridges[0].el.getBoundingClientRect().top)/(h*.50))));
setStyle(scene,'--out-x',(compact?4:24)*gate+'px');setStyle(scene,'--out-y',-26*gate+'px');setStyle(scene,'--out-r',21*gate+'deg');setStyle(scene,'--out-s',1-.19*gate);setStyle(scene,'--out-o',1-.52*gate);setStyle(scene,'--hero-y',-25*gate+'px');
for(const o of bridges){const g=reduced.matches?1:ease(soft(o,clamp((h*.89-o.el.getBoundingClientRect().top)/(h*.50))));if(g===o.progress)continue;o.progress=g;const tip=o.base.getPointAtLength(g*o.length), loc=o.base.getPointAtLength((.035+.93*g)*o.length);const pts=o.samples.slice(0,1+Math.floor(g*80));o.path.setAttribute('d','M '+pts.map(q=>q.x+' '+q.y).join(' L ')+' L '+tip.x+' '+tip.y);setStyle(o.el,'--seam',g);o.marker.style.left=(loc.x/10)+'%';o.marker.style.top=(loc.y/1.6)+'%';setStyle(o.el,'--label-y',(1-g)*11+'px');setStyle(o.el,'--label-o',.65+.35*g)}

const phase=sc<.27?'01 · Pickup stop':sc<.76?'02 · On the route':'03 · Campus stop';
if(phase!==previousPhase){previousPhase=phase;one('#phase').textContent=phase}
hero.setProgress(sc);
setStyle(scene,'--ride',sc); setStyle(root,'--page',clamp(scrollY/Math.max(1,document.documentElement.scrollHeight-h)));
const a=reduced.matches?1:vis(roleTrack), c=soft('arrival',reduced.matches?1:clamp((h*.94-last.getBoundingClientRect().top)/(h*.58)));
setStyle(stack,'--p',a);setStyle(roles,'--deck-y',((1-a)*(compact?19:46))+'px');setStyle(stack,'--ry',(-21+23*a)+'deg');setStyle(stack,'--rx',(15-15*a)+'deg');
setStyle(last,'--arrive',ease(c));
setStyle(one('.support-note'),'--support-in',reduced.matches?1:ease(clamp((h*.97-one('.support-intro').getBoundingClientRect().top)/(h*.45))));
faqItems.forEach((el,i)=>{const n=reduced.matches?1:ease(clamp((h*(.95-(i%3)*.035)-el.getBoundingClientRect().top)/(h*.24)));setStyle(el,'--item-y',(1-n)*22+'px');setStyle(el,'--item-o',.70+.30*n)});
rev.forEach(el=>{const p=reduced.matches?1:clamp((h*.94-el.getBoundingClientRect().top)/(h*.21));setStyle(el,'--reveal-y',(1-p)*16+'px');setStyle(el,'--reveal-o',.67+.33*p)})
if(hasMotionTail)tick();
}

function tick(){if(!raf)raf=requestAnimationFrame(paint)}
function updateMotion(){
  root.classList.toggle('reduce', reduced.matches);
  motionValues.clear();
  hero.updatePreference();
  measureLayout();
}
function onAnchor(event:MouseEvent){
  const anchor=(event.target as Element | null)?.closest<HTMLAnchorElement>('a[href^="#"]');
  if(!anchor || !root.contains(anchor) || anchor.hash !== '#main-content')return;
  one('#main-content').focus({preventScroll:true});
}
const prefSource=new MutationObserver(updateMotion);
prefSource.observe(document.documentElement,{attributes:true,attributeFilter:['data-reduce-motion']});
root.addEventListener('click',onAnchor);
root.classList.add('anim');
root.classList.toggle('reduce',reduced.matches);
window.addEventListener('scroll',tick,{passive:true});
window.addEventListener('resize',measureLayout,{passive:true});
systemMotion.addEventListener('change',updateMotion);
const navSize=typeof ResizeObserver==='function'?new ResizeObserver(measureLayout):undefined;
navSize?.observe(nav);
navSize?.observe(tripCard);
document.fonts?.ready.then(()=>{if(!disposed)measureLayout()});
let disposed=false;
measureLayout();
return ()=>{
  disposed=true;
  navSize?.disconnect();
  if(raf)cancelAnimationFrame(raf);
  prefSource.disconnect();
  hero.dispose();
  root.removeEventListener('click',onAnchor);
  window.removeEventListener('scroll',tick);
  window.removeEventListener('resize',measureLayout);
  systemMotion.removeEventListener('change',updateMotion);
  root.classList.remove('anim','reduce');
  bridges.forEach(({marker})=>marker.remove());
};

}
