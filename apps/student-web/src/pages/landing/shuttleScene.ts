import * as THREE from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'
import { buildCoach } from './coach'
export { loadCoachLighting } from './coach'

export type HeroScene = { setActive: (active: boolean) => void; setProgress: (progress: number) => void; dispose: () => void }

export function createShuttleScene(host: HTMLElement, lighting: ArrayBuffer | undefined, onReadyChange: (ready: boolean) => void): HeroScene | undefined {
  const canvas = document.createElement('canvas')
  const context = canvas.getContext('webgl2', { alpha: true, antialias: true, powerPreference: 'low-power' })
  if (!context) return
  const renderer = new THREE.WebGLRenderer({ canvas, context, alpha: true, antialias: true })
  renderer.setClearColor(0xf2f7ff, 0)
  renderer.outputColorSpace = THREE.SRGBColorSpace
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  renderer.toneMappingExposure = 1.12
  const stage = new THREE.Scene()
  const camera = new THREE.OrthographicCamera(-5.5, 5.5, 4, -4, .1, 55)
  stage.add(new THREE.HemisphereLight(0xf6fbff, 0xb5c7d8, 2.05))
  const key = new THREE.DirectionalLight(0xffffff, 2.7)
  key.position.set(-3, 8, 6)
  const fill = new THREE.DirectionalLight(0xd4e8ff, 1.20)
  fill.position.set(4,4,-5)
  stage.add(key,fill)

  const matte = (color: number) => new THREE.MeshStandardMaterial({ color, roughness: .81 })
  const base = new THREE.Mesh(new RoundedBoxGeometry(10.35, .25, 4.8, 1, .12), matte(0xf0f5ff))
  base.position.set(0,-.15,0)
  stage.add(base)
  // The same S-bend drives the road, stop positions and the coach heading.
  const lane = new THREE.CatmullRomCurve3([
    new THREE.Vector3(-4.22, .015, -.27),
    new THREE.Vector3(-3.29, .015, .02),
    new THREE.Vector3(-2.17, .015, .90),
    new THREE.Vector3(-.85, .015, 1.48),
    new THREE.Vector3(.60, .015, 1.36),
    new THREE.Vector3(1.92, .015, .63),
    new THREE.Vector3(3.01, .015, .48),
    new THREE.Vector3(4.22, .015, 1.17),
  ])
  const segments = 96, sides = 6
  const track = new THREE.Mesh(new THREE.TubeGeometry(lane, segments, .026, sides, false), new THREE.MeshBasicMaterial({ color: 0xc4d7f8 }))
  const route = new THREE.Mesh(new THREE.TubeGeometry(lane, segments, .034, sides, false), new THREE.MeshBasicMaterial({ color: 0x2960e4 }))
  route.position.y = .012
  stage.add(track, route)
  const hub = new THREE.SphereGeometry(.104, 16, 8), halo = new THREE.CircleGeometry(.18, 18)
  const labelTextures:THREE.CanvasTexture[]=[]
  const dotMaterial = new THREE.MeshBasicMaterial({ color: 0x3269e9 })
  const haloMaterial = new THREE.MeshBasicMaterial({ color: 0xc7daff })
  for (const [t,label] of [[.03,'PICKUP'],[.50,'ON ROUTE'],[.97,'CAMPUS']] as const) {
    const point = lane.getPointAt(t)
    const disc = new THREE.Mesh(halo, haloMaterial)
    disc.rotation.x=-Math.PI/2;disc.position.set(point.x,.016,point.z);stage.add(disc)
    const dot=new THREE.Mesh(hub,dotMaterial)
    dot.scale.y=.30;dot.position.set(point.x,.047,point.z);stage.add(dot)
    const tag=document.createElement('canvas');tag.width=160;tag.height=36
    const text=tag.getContext('2d')
    if(text){
      text.fillStyle='#45638f'
      text.font='800 20px system-ui'
      text.textAlign='center';text.textBaseline='middle';text.fillText(label,80,18)
      const map=new THREE.CanvasTexture(tag);map.colorSpace=THREE.SRGBColorSpace
      labelTextures.push(map)
      const sprite=new THREE.Sprite(new THREE.SpriteMaterial({map,transparent:true,depthWrite:false}))
      sprite.position.set(point.x-.03,.028,point.z+.54)
      sprite.scale.set(1.35,.31,1)
      stage.add(sprite)
    }
  }
  const roofMaterial = matte(0xfbfdff)
  const buildingMaterial = matte(0xdce9ff)
  for(const [x,z,w,h,d] of [[.28,-1.25,1.1,.47,.59],[1.52,-1.20,.88,.69,.71],[2.76,-1.26,1.22,1.00,.85]]) {
    const block=new THREE.Mesh(new RoundedBoxGeometry(w,h,d,1,.035),buildingMaterial)
    block.position.set(x,h*.5,z)
    const roof = new THREE.Mesh(new RoundedBoxGeometry(w+.07,.065,d+.07,1,.027),roofMaterial)
    roof.position.set(x,h+.035,z)
    stage.add(block,roof)
    const bands = new THREE.BoxGeometry(w*.72,.058,.013)
    const glass = matte(0x91adcc)
    for(let y=.18;y<h-.08;y+=.19){
      const windows = new THREE.Mesh(bands,glass)
      windows.position.set(x,y,z+d*.5+.007)
      stage.add(windows)
    }
    const step = new THREE.Mesh(new RoundedBoxGeometry(w+.13,.037,d+.17,1,.014),roofMaterial)
    step.position.set(x,-.012,z)
    stage.add(step)
  }
  const shelterMat=matte(0xabc6ef)
  const shelterRoof=new THREE.Mesh(new THREE.BoxGeometry(.75,.075,.40),shelterMat)
  shelterRoof.position.set(-3.72,.49,-.85);stage.add(shelterRoof)
  const poleGeom = new THREE.BoxGeometry(.045,.47,.045)
  for(const x of [-4.03,-3.42]){
    const pole=new THREE.Mesh(poleGeom,buildingMaterial)
    pole.position.set(x,.24,-.96)
    stage.add(pole)
  }

  // Two inexpensive soft-contact decals replace a per-frame shadow render.
  const texCanvas=document.createElement('canvas');texCanvas.width=64;texCanvas.height=64
  const ctx=texCanvas.getContext('2d')
  let shadowTexture: THREE.CanvasTexture | undefined
  if(ctx){
    const gradient=ctx.createRadialGradient(32,32,3,32,32,32)
    gradient.addColorStop(0,'rgba(29,51,84,.39)')
    gradient.addColorStop(.53,'rgba(44,77,136,.14)')
    gradient.addColorStop(1,'rgba(44,77,136,0)')
    ctx.fillStyle=gradient;ctx.fillRect(0,0,64,64)
    shadowTexture=new THREE.CanvasTexture(texCanvas)
  }
  const decal=(w:number,h:number) => {
    const material=new THREE.MeshBasicMaterial({ map:shadowTexture, transparent:true, depthWrite:false, opacity:shadowTexture?1:0 })
    const mesh=new THREE.Mesh(new THREE.PlaneGeometry(w,h),material)
    mesh.rotation.x=-Math.PI/2
    stage.add(mesh)
    return mesh
  }
  const platformShadow=decal(12.7,7.9);platformShadow.position.set(.1,-.291,.20)
  const coachShadow=decal(3.4,1.74)
  const coach=buildCoach(lighting)
  stage.add(coach)
  let frame=0, stopped = false, active = true, lastProgress = -1, width=0,height=0
  let ready = false, contextLost = false
  let needsCompile = Boolean(lighting) && renderer.extensions.has('KHR_parallel_shader_compile')
  let compiling = false, contextVersion = 0
  const point = new THREE.Vector3()
  const tangent = new THREE.Vector3()
  const up = new THREE.Vector3(0,1,0)
  const ease = (n: number) => n * n * (3 - 2 * n)
  let ratio = 1.5
  function draw(){
    frame=0
    if(stopped||!active||contextLost||!width||!height)return
    if (needsCompile) {
      needsCompile = false
      compiling = true
      const version = contextVersion
      const resume = () => {
        if (version !== contextVersion || stopped) return
        compiling = false
        schedule()
      }
      // Let the driver compile the coach materials without waiting in a render callback.
      void renderer.compileAsync(stage,camera).then(resume,resume)
      return
    }
    const p = THREE.MathUtils.clamp(lastProgress, 0, 1)
    const travel = ease(p)
    const at = .03 + .94 * travel
    lane.getPointAt(at, point)
    lane.getTangentAt(at, tangent)
    // Match the original scroll study: a side-to-side orbit, gentle rise and a drawn route.
    // Animate the sealed coach in the scene rather than swapping image frames.
    const yaw = THREE.MathUtils.lerp(.28, -.46, travel)
    const pitch = THREE.MathUtils.lerp(.74, .98, travel)
    const groundRadius = 12 * Math.cos(pitch)
    camera.position.set(Math.sin(yaw) * groundRadius, 12 * Math.sin(pitch), Math.cos(yaw) * groundRadius)
    camera.up.copy(up)
    camera.lookAt(0, .16, 0)
    const span = 6.25 - .22 * Math.sin(Math.PI * travel)
    camera.left = -span
    camera.right = span
    camera.top = span / ratio
    camera.bottom = -camera.top
    camera.updateProjectionMatrix()
    route.geometry.setDrawRange(0, Math.round(at * segments) * sides * 6)
    coach.position.set(point.x,0,point.z)
    coach.rotation.y=-Math.atan2(tangent.z,tangent.x)
    coachShadow.position.set(point.x,.005,point.z)
    coachShadow.rotation.z=coach.rotation.y
    renderer.render(stage,camera)
    if (!ready && !renderer.getContext().isContextLost()) {
      ready = true
      onReadyChange(true)
    }
  }
  const schedule = () => { if(!frame && !stopped && active && !contextLost && !compiling)frame=requestAnimationFrame(draw) }
  function cancelFrame() {
    if (frame) cancelAnimationFrame(frame)
    frame = 0
  }
  function resize(){
    const w=host.clientWidth,h=host.clientHeight
    if(!w||!h||(w===width&&h===height))return
    width=w;height=h
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1,w<500?1.2:1.55))
    renderer.setSize(w,h,false)
    ratio=w/h
    schedule()
  }
  const observer=typeof ResizeObserver==='function'?new ResizeObserver(resize):undefined
  observer?.observe(host)
  window.addEventListener('resize',resize,{passive:true})
  function lost(event: Event) {
    // Keep this canvas so Three.js can recreate its GPU resources on restoration.
    event.preventDefault()
    contextLost = true
    contextVersion++
    compiling = false
    ready = false
    cancelFrame()
    onReadyChange(false)
  }
  function restored() {
    contextLost = false
    needsCompile = Boolean(lighting) && renderer.extensions.has('KHR_parallel_shader_compile')
    schedule()
  }
  canvas.addEventListener('webglcontextlost',lost)
  canvas.addEventListener('webglcontextrestored',restored)
  host.appendChild(canvas)
  resize()
  return {
    setActive(value) {
      if (active === value) return
      active = value
      if (active) schedule()
      else cancelFrame()
    },
    setProgress(progress){
      if (Math.abs(lastProgress-progress)<.0007 && progress!==0 && progress!==1) return
      if (lastProgress===progress) return
      lastProgress=progress
      schedule()
    },
    dispose(){
      if(stopped)return
      stopped=true
      cancelFrame()
      observer?.disconnect()
      window.removeEventListener('resize',resize)
      canvas.removeEventListener('webglcontextlost',lost)
      canvas.removeEventListener('webglcontextrestored',restored)
      const geometries=new Set<THREE.BufferGeometry>()
      const materials=new Set<THREE.Material>()
      stage.traverse(node=>{
        if (node instanceof THREE.Sprite) { materials.add(node.material); return }
        if (!(node instanceof THREE.Mesh)) return
        geometries.add(node.geometry)
        for(const m of Array.isArray(node.material)?node.material:[node.material])materials.add(m)
      })
      for(const geometry of geometries)geometry.dispose()
      const textures = new Set<THREE.Texture>(labelTextures)
      if(shadowTexture)textures.add(shadowTexture)
      for(const material of materials){
        if('map' in material && material.map instanceof THREE.Texture)textures.add(material.map)
        if('envMap' in material && material.envMap instanceof THREE.Texture)textures.add(material.envMap)
        material.dispose()
      }
      textures.forEach(texture=>texture.dispose())
      renderer.dispose()
      if (!context.isContextLost()) renderer.forceContextLoss()
      canvas.remove()
    },
  }
}
