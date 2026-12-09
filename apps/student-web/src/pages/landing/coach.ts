import * as THREE from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'

export function buildCoach() {
  const coach = new THREE.Group()
  coach.name = 'CampusShuttleCoach'

  const paint = new THREE.MeshPhysicalMaterial({ color: 0xf7faff, metalness: .03, roughness: .27, clearcoat: .65, clearcoatRoughness: .24 })
  const skirt = new THREE.MeshStandardMaterial({ color: 0xb9c7d8, metalness: .37, roughness: .36 })
  const trim = new THREE.MeshStandardMaterial({ color: 0x203045, roughness: .47 })
  const rubber = new THREE.MeshStandardMaterial({ color: 0x161c25, roughness: .76 })
  const alloy = new THREE.MeshStandardMaterial({ color: 0xced9e8, metalness: .52, roughness: .35 })
  const blue = new THREE.MeshStandardMaterial({ color: 0x135cc1, roughness: .28, metalness: .13 })
  const glass = new THREE.MeshPhysicalMaterial({ color: 0x233c58, roughness: .24, metalness: .25, clearcoat: .9, clearcoatRoughness: .18 })
  const reflection = new THREE.MeshBasicMaterial({ color: 0xabc4df, transparent: true, opacity: .19, depthWrite: false })
  const lens = new THREE.MeshStandardMaterial({ color: 0xd4ebff, emissive: 0x93c4f7, emissiveIntensity: .41, roughness: .24 })
  const red = new THREE.MeshStandardMaterial({ color: 0xad153b, emissive: 0x7b0621, emissiveIntensity: .44, roughness: .25 })
  const amber = new THREE.MeshBasicMaterial({ color: 0xffc677 })

  function shellPart(w:number,h:number,d:number,x:number,y:number,z:number,material:THREE.Material,r=.024,rot=0) {
    const part = new THREE.Mesh(new RoundedBoxGeometry(w,h,d,2,Math.min(r,w*.49,h*.49,d*.49)),material)
    part.position.set(x,y,z)
    part.rotation.z=rot
    coach.add(part)
    return part
  }

  const profile = new THREE.Shape()
  profile.moveTo(-1.39,.337)
  profile.quadraticCurveTo(-1.37,.265,-1.28,.265)
  for(const x of [-.88,.84]){
    profile.lineTo(x-.245,.265)
    profile.bezierCurveTo(x-.24,.56,x+.24,.56,x+.245,.265)
  }
  profile.lineTo(1.22,.265)
  profile.quadraticCurveTo(1.37,.27,1.40,.44)
  profile.quadraticCurveTo(1.43,.58,1.38,.70)
  profile.lineTo(1.15,1.255)
  profile.quadraticCurveTo(1.08,1.402,.92,1.425)
  profile.quadraticCurveTo(-.11,1.485,-1.27,1.421)
  profile.quadraticCurveTo(-1.42,1.4,-1.423,1.24)
  profile.lineTo(-1.42,.48)
  profile.quadraticCurveTo(-1.42,.38,-1.39,.337)
  profile.closePath()
  const body = new THREE.ExtrudeGeometry(profile,{depth:.98,bevelSize:.058,bevelThickness:.048,bevelEnabled:true,bevelSegments:4,curveSegments:10})
  body.translate(0,0,-.49)
  coach.add(new THREE.Mesh(body,paint))

  shellPart(2.55,.14,.79,0,.335,0,trim,.05)
  shellPart(.145,.115,.99,1.355,.318,0,skirt,.035)
  shellPart(.13,.115,1.004,-1.39,.319,0,skirt,.04)
  shellPart(.042,.123,.61,1.428,.472,0,trim,.018)
  shellPart(.044,.022,.49,1.452,.478,0,skirt,.009)

  // Sloped panoramic front glass. A narrow reflection strip makes the glass distinct
  // from the closed body and from the black trim, even at small sizes.
  const windshieldTilt=Math.atan2(.23,.56)
  shellPart(.075,.57,.99,1.284,1.001,0,trim,.037,windshieldTilt)
  shellPart(.084,.503,.91,1.296,1.004,0,glass,.037,windshieldTilt)
  shellPart(.013,.052,.84,1.257,1.193,0,reflection,.007,windshieldTilt)
  shellPart(.024,.030,.62,1.390,.824,0,trim,.006,windshieldTilt)
  for(const z of [-.395,.395]){
    shellPart(.045,.081,.220,1.432,.598,z,trim,.02)
    shellPart(.045,.039,.188,1.454,.610,z,lens,.019)
    shellPart(.033,.024,.084,1.412,.558,z,amber,.01)
  }
  shellPart(.023,.061,.17,1.462,.388,0,paint,.01)

  const wordmark=document.createElement('canvas')
  wordmark.width=384
  wordmark.height=80
  const lettering=wordmark.getContext('2d')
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
  for(const side of [-1,1]){
    const z = (offset:number)=>side*offset
    shellPart(2.44,.45,.046,-.115,1.078,z(.535),trim,.022)
    const panes=[[-1.04,.37],[-.62,.43],[-.14,.44],[.365,.46],[.87,.43]]
    for(const [x,w] of panes){
      shellPart(w,.367,.043,x,1.083,z(.551),glass,.019)
      shellPart(w-.047,.043,.012,x,1.224,z(.579),reflection,.005)
    }
    // Thin body-colour separation, a single clean cobalt belt and a sealed passenger door.
    shellPart(2.49,.044,.036,-.068,.758,z(.537),blue,.016)
    shellPart(2.39,.020,.029,-.104,.704,z(.535),skirt,.010)
    shellPart(.024,.339,.017,.634,.575,z(.545),skirt,.006)
    shellPart(.023,.318,.017,1.082,.574,z(.545),skirt,.006)
    shellPart(.084,.025,.031,.943,.624,z(.552),trim,.01)
    shellPart(.026,.072,.114,1.03,1.024,z(.60),trim,.012)
    shellPart(.175,.112,.096,1.07,1.073,z(.658),paint,.031)
    shellPart(.022,.081,.066,1.005,1.071,z(.663),glass,.008)

    if(badge){
      const mark=new THREE.Mesh(new THREE.PlaneGeometry(.81,.169),badge)
      mark.position.set(-.02,.562,z(.551))
      if(side===-1)mark.rotateY(Math.PI)
      coach.add(mark)
    }
  }

  // The rear remains a closed, painted shell with a shallow inset window.
  shellPart(.062,.448,.936,-1.443,1.075,0,trim,.029)
  shellPart(.053,.368,.849,-1.466,1.083,0,glass,.025)
  shellPart(.012,.040,.758,-1.495,1.222,0,reflection,.006)
  shellPart(.039,.047,.925,-1.449,.747,0,blue,.016)
  shellPart(.042,.075,.33,-1.456,.462,0,skirt,.020)
  shellPart(.030,.032,.16,-1.482,.465,0,paint,.010)
  for(const z of [-.397,.397]){
    shellPart(.036,.162,.139,-1.453,.571,z,trim,.018)
    shellPart(.021,.132,.096,-1.477,.577,z,red,.011)
    shellPart(.020,.026,.070,-1.488,.541,z,lens,.008)
  }

  // Body-colour HVAC cap and fine metal louvers, not dark holes in the roof.
  shellPart(.70,.092,.578,-.14,1.497,0,paint,.045)
  shellPart(.47,.020,.418,-.14,1.546,0,skirt,.009)
  for(let i=0;i<6;i++)shellPart(.017,.014,.335,-.313+i*.069,1.56,0,paint,.006)
  shellPart(.276,.03,.222,.57,1.462,0,paint,.013)

  const tire=new THREE.CylinderGeometry(.216,.216,.155,32).rotateX(Math.PI/2)
  const rim=new THREE.CylinderGeometry(.139,.139,.025,24).rotateX(Math.PI/2)
  const hub=new THREE.CylinderGeometry(.048,.048,.02,16).rotateX(Math.PI/2)
  const rimInset=new THREE.CylinderGeometry(.109,.109,.011,24).rotateX(Math.PI/2)
  for(const x of [-.88,.84]){
    for(const side of [-1,1]){
      const wheel=new THREE.Group()
      wheel.position.set(x,.216,side*.470)
      wheel.add(new THREE.Mesh(tire,rubber))
      const plate=new THREE.Mesh(rim,alloy)
      plate.position.z=.080*side
      const inset=new THREE.Mesh(rimInset,trim)
      inset.position.z=.094*side
      const cap=new THREE.Mesh(hub,alloy)
      cap.position.z=.103*side
      wheel.add(plate,inset,cap)
      for(let i=0;i<5;i++){
        const a=i*Math.PI*2/5
        const spoke=new THREE.Mesh(new THREE.BoxGeometry(.073,.016,.012),alloy)
        spoke.rotation.z=a
        spoke.position.set(.075*Math.cos(a),.075*Math.sin(a),.103*side)
        wheel.add(spoke)
      }
      coach.add(wheel)
    }
  }

  return coach
}
