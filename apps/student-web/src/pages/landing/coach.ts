import * as THREE from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'
import { mergeGeometries, toCreasedNormals } from 'three/addons/utils/BufferGeometryUtils.js'
import studioAsset from './coach-studio.bin?url'
import { coachStudio } from './coachStudio'

const studioFaceSize = 64
const studioLevels = 6
let studioData: ArrayBuffer | undefined

export async function loadCoachLighting() {
  if (studioData || typeof DecompressionStream !== 'function') return studioData
  try {
    const response = await fetch(studioAsset)
    if (!response.ok || !response.body) return
    const data = await new Response(response.body.pipeThrough(new DecompressionStream('gzip'))).arrayBuffer()
    const facePixels = (studioFaceSize ** 2 - 1) * 4 / 3
    if (data.byteLength === 6 * facePixels * 3 * Uint16Array.BYTES_PER_ELEMENT) studioData = data
    return studioData
  } catch {
    // A missing cached asset can still use the original procedural lights.
    return undefined
  }
}

function prefilteredStudio(data: ArrayBuffer) {
  // Face-major, then by mip and RGB channel. Each stream stores half-float deltas.
  const input = new DataView(data)
  let offset = 0
  const faces = Array.from({ length: 6 }, () => {
    const mipmaps = Array.from({ length: studioLevels }, (_, level) => {
      const width = studioFaceSize >> level
      const pixels = new Uint16Array(width * width * 4)
      for (let channel = 0; channel < 3; channel++) {
        let value = 0
        for (let pixel = channel; pixel < pixels.length; pixel += 4) {
          value = (value + input.getUint16(offset, true)) & 0xffff
          pixels[pixel] = value
          offset += 2
        }
      }
      for (let alpha = 3; alpha < pixels.length; alpha += 4) pixels[alpha] = 0x3c00
      return { data: pixels, width, height: width }
    })
    return { mipmaps, width: studioFaceSize, height: studioFaceSize }
  })
  // Three.js supports uncompressed, explicitly supplied mip levels through this upload path.
  const texture: THREE.Texture = new THREE.CompressedCubeTexture(faces,undefined,THREE.HalfFloatType)
  texture.format = THREE.RGBAFormat
  texture.minFilter = THREE.LinearMipmapLinearFilter
  texture.colorSpace = THREE.LinearSRGBColorSpace
  texture.isPMREMTexture = true
  texture.needsUpdate = true
  return texture
}

export function buildCoach(
  lighting: ArrayBuffer | undefined,
  createCanvas: (width: number, height: number) => HTMLCanvasElement | OffscreenCanvas,
) {
  const coach = new THREE.Group()
  coach.name = 'CampusShuttleCoach'

  const studio=lighting ? prefilteredStudio(lighting) : coachStudio()
  const paint = new THREE.MeshPhysicalMaterial({
    color:0xe9eff6, metalness:.38, roughness:.26, clearcoat:.88, clearcoatRoughness:.20,
    envMap:studio, envMapIntensity:.8,
  })
  const brushed = new THREE.MeshStandardMaterial({ color:0x697e97, metalness:.65, roughness:.35, envMap:studio })
  const sill = new THREE.MeshPhysicalMaterial({ color:0x294160, metalness:.39, roughness:.28, envMap:studio, envMapIntensity:.75 })
  const trim = new THREE.MeshStandardMaterial({ color:0x152334, roughness:.56 })
  const rubber = new THREE.MeshStandardMaterial({ color:0x1b2027, roughness:.79 })
  const alloy = new THREE.MeshStandardMaterial({ color:0xb4c5da, metalness:.81, roughness:.26, envMap:studio, envMapIntensity:1.2 })
  const blue = new THREE.MeshStandardMaterial({ color:0x0963cf, roughness:.29, metalness:.24, envMap:studio })
  const glass = new THREE.MeshPhysicalMaterial({
    color:0x15283e, roughness:.18, metalness:.27, clearcoat:1, clearcoatRoughness:.12,
    ior:1.48, envMap:studio, envMapIntensity:1.35,
  })
  const seal = new THREE.MeshStandardMaterial({ color:0x3c5068, roughness:.55 })
  const lens = new THREE.MeshStandardMaterial({ color: 0xd4ebff, emissive: 0x93c4f7, emissiveIntensity: .41, roughness: .24 })
  const red = new THREE.MeshStandardMaterial({ color: 0xad153b, emissive: 0x7b0621, emissiveIntensity: .44, roughness: .25 })

  // Opaque shell fittings move together. Batch them by material without changing their shapes.
  const shellParts = new Map<THREE.Material, THREE.BufferGeometry[]>()
  function shellPart(w:number,h:number,d:number,x:number,y:number,z:number,material:THREE.Material,r=.024) {
    const geometry = new RoundedBoxGeometry(w,h,d,2,Math.min(r,w*.49,h*.49,d*.49))
    geometry.translate(x,y,z)
    const parts = shellParts.get(material)
    if (parts) parts.push(geometry)
    else shellParts.set(material, [geometry])
  }

  const profile=new THREE.Shape()
  profile.moveTo(-1.37,.332)
  profile.quadraticCurveTo(-1.32,.268,-1.235,.265)
  for(const x of [-.88,.84]){
    profile.lineTo(x-.244,.265)
    profile.bezierCurveTo(x-.266,.562,x+.266,.562,x+.244,.265)
  }
  profile.lineTo(1.172,.267)
  profile.quadraticCurveTo(1.365,.27,1.408,.435)
  profile.quadraticCurveTo(1.470,.604,1.396,.768)
  profile.quadraticCurveTo(1.269,1.139,1.107,1.308)
  profile.quadraticCurveTo(.984,1.444,.807,1.452)
  profile.bezierCurveTo(.26,1.50,-.79,1.492,-1.179,1.431)
  profile.quadraticCurveTo(-1.395,1.408,-1.416,1.207)
  profile.lineTo(-1.428,.592)
  profile.quadraticCurveTo(-1.429,.438,-1.37,.332)
  profile.closePath()
  const body=new THREE.ExtrudeGeometry(profile,{
    depth:.945,bevelSize:.072,bevelThickness:.061,bevelEnabled:true,bevelSegments:6,curveSegments:16,
  })
  body.translate(0,0,-.4725)
  // Tuck the front/rear shoulders under the compound roof rather than leaving squared ends.
  const vertices=body.getAttribute('position')
  for(let i=0;i<vertices.count;i++){
    const x=vertices.getX(i),y=vertices.getY(i),z=vertices.getZ(i)
    const taper=Math.max(0,Math.abs(x)-.96)*.065+Math.max(0,y-1.28)*.17
    vertices.setZ(i,z*(1-taper))
  }
  vertices.needsUpdate=true
  const shell=new THREE.Mesh(toCreasedNormals(body,Math.PI*.29),paint)
  coach.add(shell)
  shell.updateMatrixWorld(true)

  // Project thin glazing and lamps onto the sealed shell instead of embedding flat boxes.
  // Tessellation allows the glass to follow the curved nose without vanishing into it.
  const ray=new THREE.Raycaster()
  const rayOrigin=new THREE.Vector3()
  const rayDirection=new THREE.Vector3()
  function fascia(side:1|-1,y:number,centerZ:number,w:number,h:number,material:THREE.Material,lift=.009){
    const panel=new THREE.PlaneGeometry(2,2,10,10)
    const points=panel.getAttribute('position')
    rayDirection.set(-side,0,0)
    for(let i=0;i<points.count;i++){
      const u=points.getX(i),v=points.getY(i)
      const ey=y+h*.5*v*Math.sqrt(1-.18*u*u)
      const ez=centerZ+w*.5*u*Math.sqrt(1-.18*v*v)
      rayOrigin.set(3*side,ey,ez)
      ray.set(rayOrigin,rayDirection)
      const hit=ray.intersectObject(shell,false)[0]
      // Plane x becomes world z, so reverse the winding on the front.
      points.setXYZ(i,(hit?.point.x??side*1.40)+side*lift,ey,ez)
    }
    if(side===1 && panel.index){
      for(let i=0;i<panel.index.count;i+=3){
        const next=panel.index.getX(i+1)
        panel.index.setX(i+1,panel.index.getX(i+2))
        panel.index.setX(i+2,next)
      }
    }
    points.needsUpdate=true
    panel.computeVertexNormals()
    coach.add(new THREE.Mesh(panel,material))
  }

  shellPart(2.56,.16,.78,0,.329,0,trim,.073)
  shellPart(.16,.156,1.012,1.359,.346,0,sill,.074)
  shellPart(.149,.140,.991,-1.393,.357,0,sill,.061)
  shellPart(.047,.07,.44,1.454,.376,0,brushed,.021)
  shellPart(.018,.031,.29,1.478,.379,0,trim,.012)

  // Glass and the LED signature sit flush on the continuous nose.
  fascia(1,1.045,0,.912,.554,trim,.007)
  fascia(1,1.047,0,.838,.480,glass,.018)
  fascia(1,.629,0,.905,.111,sill,.010)
  fascia(1,.647,0,.846,.033,lens,.023)
  for(const z of [-.35,.35]){
    fascia(1,.545,z,.166,.067,trim,.008)
    fascia(1,.551,z,.120,.033,lens,.020)
  }

  const wordmark = createCanvas(384, 80)
  const lettering = wordmark.getContext('2d') as CanvasRenderingContext2D | OffscreenCanvasRenderingContext2D | null
  let badge:THREE.MeshBasicMaterial|undefined
  if(lettering){
    lettering.fillStyle='#0755ad'
    lettering.beginPath()
    lettering.roundRect(12,12,55,55,15)
    lettering.fill()
    lettering.strokeStyle='#fff'
    lettering.lineWidth=5
    lettering.lineCap='round'
    lettering.beginPath()
    lettering.moveTo(23,47)
    lettering.quadraticCurveTo(32,23,44,39)
    lettering.quadraticCurveTo(53,51,58,29)
    lettering.stroke()
    lettering.fillStyle='#254569'
    lettering.font='700 42px system-ui'
    lettering.textBaseline='middle'
    lettering.fillText('CampusRide',83,42)
    const texture=new THREE.CanvasTexture(wordmark)
    texture.colorSpace=THREE.SRGBColorSpace
    badge=new THREE.MeshBasicMaterial({map:texture,transparent:true,depthWrite:false,toneMapped:false})
  }
  const panel=new THREE.Shape()
  panel.moveTo(-1.35,.482)
  panel.quadraticCurveTo(-1.36,.522,-1.26,.532)
  panel.lineTo(1.23,.532)
  panel.quadraticCurveTo(1.36,.532,1.38,.477)
  panel.quadraticCurveTo(1.34,.337,1.23,.303)
  panel.lineTo(1.091,.298)
  panel.bezierCurveTo(1.075,.542,.603,.542,.592,.296)
  panel.lineTo(-.632,.293)
  panel.bezierCurveTo(-.652,.542,-1.111,.542,-1.126,.296)
  panel.lineTo(-1.262,.300)
  panel.quadraticCurveTo(-1.36,.315,-1.35,.482)
  const sillGeo=new THREE.ShapeGeometry(panel,16)
  const sillFace=sill.clone()
  sillFace.side=THREE.DoubleSide

  for(const side of [-1,1]){
    const z=(offset:number)=>side*offset
    const bodySkirt=new THREE.Mesh(sillGeo,sillFace)
    bodySkirt.position.z=z(.528)
    coach.add(bodySkirt)

    shellPart(2.418,.467,.071,-.097,1.092,z(.510),trim,.034)
    shellPart(2.355,.405,.074,-.097,1.104,z(.531),glass,.035)
    for(const x of [-.823,-.306,.224,.71]){
      shellPart(.019,.388,.026,x,1.104,z(.571),seal,.009)
    }
    shellPart(2.36,.029,.038,-.11,.787,z(.536),blue,.014)
    shellPart(2.25,.012,.021,-.11,.755,z(.539),brushed,.005)

    // A broad passenger door, glass mullion, inset handle and a compact mirror housing.
    shellPart(.021,.245,.013,.676,.656,z(.543),seal,.005)
    shellPart(.017,.245,.013,1.081,.656,z(.534),seal,.005)
    shellPart(.409,.016,.016,.878,.537,z(.546),brushed,.006)
    shellPart(.09,.026,.022,.937,.65,z(.557),trim,.012)
    shellPart(.11,.029,.132,1.079,1.08,z(.577),trim,.012)
    shellPart(.163,.076,.094,1.076,1.092,z(.658),paint,.038)
    shellPart(.023,.053,.065,1.003,1.094,z(.66),glass,.011)

    if(badge){
      const mark=new THREE.Mesh(new THREE.PlaneGeometry(.87,.181),badge)
      mark.position.set(-.057,.637,z(.55))
      if(side===-1)mark.rotateY(Math.PI)
      coach.add(mark)
    }
  }

  // The painted rear hatch is fully closed underneath its inset glass and red light bar.
  fascia(-1,1.083,0,.907,.462,trim,.007)
  fascia(-1,1.084,0,.834,.387,glass,.015)
  fascia(-1,.685,0,.950,.079,sill,.009)
  fascia(-1,.689,0,.870,.035,red,.020)
  fascia(-1,.477,0,.347,.075,brushed,.008)
  fascia(-1,.478,0,.176,.035,paint,.018)

  // Sculpted, low-profile HVAC shroud plus two small metal air intake banks.
  shellPart(.867,.106,.589,-.205,1.497,0,paint,.052)
  shellPart(.666,.012,.464,-.207,1.553,0,brushed,.006)
  for(let i=0;i<9;i++){
    shellPart(.016,.012,.333,-.491+i*.071,1.562,0,paint,.005)
  }
  shellPart(.219,.023,.223,.638,1.468,0,paint,.011)
  for (const [material, parts] of shellParts) {
    const combined = parts.length > 1 ? mergeGeometries(parts) : null
    if (combined) {
      coach.add(new THREE.Mesh(combined,material))
      parts.forEach(part=>part.dispose())
    } else {
      parts.forEach(part=>coach.add(new THREE.Mesh(part,material)))
    }
  }

  const tire=new THREE.LatheGeometry([
    new THREE.Vector2(.140,-.073),new THREE.Vector2(.192,-.078),new THREE.Vector2(.216,-.054),
    new THREE.Vector2(.220,-.032),new THREE.Vector2(.220,.033),new THREE.Vector2(.213,.058),
    new THREE.Vector2(.191,.077),new THREE.Vector2(.141,.075),
  ],32).rotateX(Math.PI/2)
  const rim=new THREE.CylinderGeometry(.139,.139,.025,24).rotateX(Math.PI/2)
  const hub=new THREE.CylinderGeometry(.048,.048,.02,16).rotateX(Math.PI/2)
  const rimInset=new THREE.CylinderGeometry(.109,.109,.011,24).rotateX(Math.PI/2)
  const spoke = new THREE.BoxGeometry(.073,.016,.012)
  const wheelCenters = [-.88, .84].flatMap(x => [-1, 1].map(side => ({ x, side })))
  for (const [geometry, material, depth] of [
    [tire, rubber, .470],
    [rim, brushed, .541],
    [rimInset, trim, .554],
    [hub, alloy, .568],
  ] as const) {
    const parts = wheelCenters.map(({ x, side }) => geometry.clone().translate(x, .216, side * depth))
    coach.add(new THREE.Mesh(mergeGeometries(parts), material))
    parts.forEach(part => part.dispose())
    geometry.dispose()
  }
  const spokes = wheelCenters.flatMap(({ x, side }) => Array.from({ length: 5 }, (_, index) => {
    const angle = index * Math.PI * 2 / 5
    return spoke.clone().rotateZ(angle).translate(x + .075 * Math.cos(angle), .216 + .075 * Math.sin(angle), side * .565)
  }))
  coach.add(new THREE.Mesh(mergeGeometries(spokes),alloy))
  spokes.forEach(geometry=>geometry.dispose())
  spoke.dispose()

  return coach
}
