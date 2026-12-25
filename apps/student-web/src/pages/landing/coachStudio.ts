import * as THREE from 'three'

// A tiny, model-only HDR studio map. It adds broad softbox reflections to the vehicle
// without changing the campus lighting, adding an asset request, or drawing another scene.
export function coachStudio() {
  const width=128,height=64
  const pixels=new Uint16Array(width*height*4)
  const half=THREE.DataUtils.toHalfFloat
  const door= new THREE.Vector3(-.22,.51,.83).normalize()
  const fill= new THREE.Vector3(.48,.63,-.61).normalize()
  const roof= new THREE.Vector3(-.11,.96,-.23).normalize()
  for(let iy=0;iy<height;iy++){
    const lat=((iy+.5)/height-.5)*Math.PI
    const y=Math.sin(lat),r=Math.cos(lat)
    for(let ix=0;ix<width;ix++){
      const angle=((ix+.5)/width-.5)*2*Math.PI
      const x=r*Math.cos(angle),z=r*Math.sin(angle)
      const soft=(n:THREE.Vector3,spread:number)=>Math.exp((x*n.x+y*n.y+z*n.z-1)*spread)
      const diffuse=.08+.16*Math.max(0,y)
      const key=2.4*soft(door,22)+1.35*soft(fill,19)+1.9*soft(roof,13)
      const i=(iy*width+ix)*4
      pixels[i]=half(diffuse*.88+key)
      pixels[i+1]=half(diffuse*.95+key*1.025)
      pixels[i+2]=half(diffuse*1.13+key*1.061)
      pixels[i+3]=half(1)
    }
  }
  const texture=new THREE.DataTexture(pixels,width,height,THREE.RGBAFormat,THREE.HalfFloatType)
  texture.mapping=THREE.EquirectangularReflectionMapping
  texture.colorSpace=THREE.LinearSRGBColorSpace
  texture.needsUpdate=true
  return texture
}
