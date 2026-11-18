import {expect,it} from 'vitest'
import {StaffCommandVault,validStaffBinding} from './staffCommands'
const first='11111111-1111-4111-8111-111111111111',second='22222222-2222-4222-8222-222222222222'
const frozen={binding:first,path:'/trips/trip-1/crew',key:'33333333-3333-4333-8333-333333333333',body:'{"duties":["DRIVER","CONDUCTOR"],"conductorId":null,"reason":"Original review"}',title:'Review crew',description:'Original decision'}
it('quarantines the exact frozen command through repeated same-session refreshes',()=>{
 const vault=new StaffCommandVault();vault.reconcile(first);const command=vault.freeze(frozen)!;const ticket=vault.ticket(first)
 vault.quarantine();vault.quarantine();expect(vault.current(first)).toBeNull();expect(vault.ticket(first)).toBeNull();expect(vault.finish(command,ticket)).toBe(false)
 vault.reconcile(first);expect(vault.current(first)).toBe(command);expect(vault.current(first)).toEqual(frozen);expect(Object.isFrozen(command)).toBe(true)
})
it.each(['same-name same-college account','different college','new session for same account'])('discards pending work for %s based only on binding',()=>{const vault=new StaffCommandVault();vault.reconcile(first);vault.freeze(frozen);vault.quarantine();vault.reconcile(second);expect(vault.current(second)).toBeNull();vault.reconcile(first);expect(vault.current(first)).toBeNull()})
it.each(['logout','student switch','expired session','revoked grant','staff suspension','college suspension'])('clears pending work and invalidates delayed responses on %s',()=>{const vault=new StaffCommandVault();vault.reconcile(first);const command=vault.freeze(frozen)!;const ticket=vault.ticket(first);vault.clear();expect(vault.finish(command,ticket)).toBe(false);vault.reconcile(first);expect(vault.current(first)).toBeNull()})
it('retains an inaccessible command during a temporary network failure until continuity is proven',()=>{const vault=new StaffCommandVault();vault.reconcile(first);const command=vault.freeze(frozen);vault.quarantine();expect(vault.current(first)).toBeNull();expect(vault.freeze(frozen)).toBeNull();vault.reconcile(first);expect(vault.current(first)).toBe(command)})
it.each([undefined,null,'','not-a-binding','11111111-1111-1111-8111-111111111111'])('fails closed for invalid binding %s',value=>{expect(validStaffBinding(value)).toBe(false)})
it('rejects delayed completion after account switching even back to the original binding',()=>{const vault=new StaffCommandVault();vault.reconcile(first);const command=vault.freeze(frozen)!;const ticket=vault.ticket(first);vault.clear();vault.reconcile(second);vault.reconcile(first);expect(vault.finish(command,ticket)).toBe(false);expect(vault.current(first)).toBeNull()})
