import * as THREE from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js'
import { buildCoach } from './coach'
export { loadCoachLighting } from './coach'

type ShuttleCanvas = HTMLCanvasElement | OffscreenCanvas
export type ShuttleView = {
  width: number
  height: number
  pixelRatio: number
  progress: number
  active: boolean
}
export type HeroScene = { update: (view: ShuttleView) => void; dispose: () => void }

export function createShuttleScene(canvas: ShuttleCanvas, lighting: ArrayBuffer | undefined, onReadyChange: (ready: boolean) => void): HeroScene | undefined {
  const options: WebGLContextAttributes = { alpha: true, antialias: true, powerPreference: 'low-power' }
  const context = canvas.getContext('webgl2', options) as WebGL2RenderingContext | null
  if (!context) return
  const createCanvas = (width: number, height: number) => {
    if (typeof document === 'undefined') return new OffscreenCanvas(width, height)
    const textureCanvas = document.createElement('canvas')
    textureCanvas.width = width
    textureCanvas.height = height
    return textureCanvas
  }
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
  const dotMaterial = new THREE.MeshBasicMaterial({ color: 0x3269e9 })
  const haloMaterial = new THREE.MeshBasicMaterial({ color: 0xc7daff })
  const dots: THREE.BufferGeometry[] = []
  const halos: THREE.BufferGeometry[] = []
  for (const [t,label] of [[.03,'PICKUP'],[.50,'ON ROUTE'],[.97,'CAMPUS']] as const) {
    const point = lane.getPointAt(t)
    halos.push(halo.clone().rotateX(-Math.PI / 2).translate(point.x, .016, point.z))
    dots.push(hub.clone().scale(1, .30, 1).translate(point.x, .047, point.z))
    const tag = createCanvas(160, 36)
    const text = tag.getContext('2d') as CanvasRenderingContext2D | OffscreenCanvasRenderingContext2D | null
    if(text){
      text.fillStyle='#45638f'
      text.font='800 20px system-ui'
      text.textAlign='center';text.textBaseline='middle';text.fillText(label,80,18)
      const map=new THREE.CanvasTexture(tag);map.colorSpace=THREE.SRGBColorSpace
      const sprite=new THREE.Sprite(new THREE.SpriteMaterial({map,transparent:true,depthWrite:false}))
      sprite.position.set(point.x-.03,.028,point.z+.54)
      sprite.scale.set(1.35,.31,1)
      stage.add(sprite)
    }
  }
  const addBatch = (parts: THREE.BufferGeometry[], material: THREE.Material) => {
    stage.add(new THREE.Mesh(mergeGeometries(parts), material))
    parts.forEach(part => part.dispose())
  }
  addBatch(dots, dotMaterial)
  addBatch(halos, haloMaterial)
  const roofMaterial = matte(0xfbfdff)
  const buildingMaterial = matte(0xdce9ff)
  const buildings: THREE.BufferGeometry[] = []
  const roofs: THREE.BufferGeometry[] = []
  const glassBands: THREE.BufferGeometry[] = []
  for(const [x,z,w,h,d] of [[.28,-1.25,1.1,.47,.59],[1.52,-1.20,.88,.69,.71],[2.76,-1.26,1.22,1.00,.85]]) {
    buildings.push(new RoundedBoxGeometry(w,h,d,1,.035).translate(x,h*.5,z))
    roofs.push(new RoundedBoxGeometry(w+.07,.065,d+.07,1,.027).translate(x,h+.035,z))
    for(let y=.18;y<h-.08;y+=.19){
      glassBands.push(new THREE.BoxGeometry(w*.72,.058,.013).translate(x,y,z+d*.5+.007))
    }
    roofs.push(new RoundedBoxGeometry(w+.13,.037,d+.17,1,.014).translate(x,-.012,z))
  }
  addBatch(buildings, buildingMaterial)
  addBatch(roofs, roofMaterial)
  addBatch(glassBands, matte(0x91adcc))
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
  const texCanvas = createCanvas(64, 64)
  const ctx = texCanvas.getContext('2d') as CanvasRenderingContext2D | OffscreenCanvasRenderingContext2D | null
  let shadowTexture: THREE.CanvasTexture<ShuttleCanvas> | undefined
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
  const coach=buildCoach(lighting, createCanvas)
  stage.add(coach)
  let frame=0, stopped = false, active = false, lastProgress = -1, width=0,height=0
  let ready = false, contextLost = false
  let needsCompile = Boolean(lighting) && renderer.extensions.has('KHR_parallel_shader_compile')
  let compiling = false, contextVersion = 0
  const point = new THREE.Vector3()
  const tangent = new THREE.Vector3()
  const up = new THREE.Vector3(0,1,0)
  const ease = (n: number) => n * n * (3 - 2 * n)
  let maxPixelRatio = 1, resolution = 1, bufferDirty = true
  let lastDrawAt = 0, slowFrames = 0, fastFrames = 0
  function updateResolution(now: number) {
    const interval = now - lastDrawAt
    if (lastDrawAt && interval < 160) {
      slowFrames = interval > 25 ? slowFrames + 1 : 0
      fastFrames = interval < 20 ? fastFrames + 1 : 0
      // Short slow bursts lower fill cost. Require a longer stable stretch before raising it.
      const next = slowFrames >= 4 ? Math.max(.7, resolution - .15)
        : fastFrames >= 24 ? Math.min(1, resolution + .15) : resolution
      if (next !== resolution) {
        resolution = next
        bufferDirty = true
        slowFrames = fastFrames = 0
      }
    } else {
      slowFrames = fastFrames = 0
    }
    lastDrawAt = now
    if (bufferDirty) {
      renderer.setDrawingBufferSize(width, height, Math.max(.75, maxPixelRatio * resolution))
      bufferDirty = false
    }
  }
  function draw(now: number){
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
    updateResolution(now)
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
    camera.top = span * height / width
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
  function lost(event: Event) {
    // Keep this canvas so Three.js can recreate its GPU resources on restoration.
    event.preventDefault()
    contextLost = true
    contextVersion++
    compiling = false
    ready = false
    lastDrawAt = 0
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
  return {
    update(view) {
      const pixelRatio = Math.min(view.pixelRatio, view.width < 500 ? 1.2 : 1.55)
      const resized = view.width !== width || view.height !== height || pixelRatio !== maxPixelRatio
      const moved = view.progress !== lastProgress &&
        (Math.abs(lastProgress - view.progress) >= .0007 || view.progress === 0 || view.progress === 1)
      const activated = view.active && !active
      active = view.active
      if (resized) {
        width = view.width
        height = view.height
        maxPixelRatio = pixelRatio
        bufferDirty = true
      }
      if (moved) lastProgress = view.progress
      if (!active) {
        cancelFrame()
        lastDrawAt = 0
      } else if (activated || resized || moved) schedule()
    },
    dispose(){
      if(stopped)return
      stopped=true
      cancelFrame()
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
      const textures = new Set<THREE.Texture>()
      if(shadowTexture)textures.add(shadowTexture)
      for(const material of materials){
        if('map' in material && material.map instanceof THREE.Texture)textures.add(material.map)
        if('envMap' in material && material.envMap instanceof THREE.Texture)textures.add(material.envMap)
        material.dispose()
      }
      textures.forEach(texture=>texture.dispose())
      renderer.dispose()
      if (!context.isContextLost()) renderer.forceContextLoss()
    },
  }
}
