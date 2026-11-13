import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import { SettingsPage } from './SettingsPage'
const logout=vi.fn(async()=>{})
function show(){return render(<AuthContext.Provider value={{student:{name:'Student',email:'student@example.test',studentNumber:'1',collegeId:'a',role:'STUDENT'},logout,refresh:vi.fn(),login:vi.fn(),loading:false,error:false,hadSession:true}}><MemoryRouter><SettingsPage/></MemoryRouter></AuthContext.Provider>)}
afterEach(()=>{cleanup();localStorage.clear();document.documentElement.removeAttribute('data-reduce-motion');vi.restoreAllMocks()})
it('offers recovery and a keyboard accessible browser preference',async()=>{show();expect(screen.getByRole('link',{name:'Reset password'})).toHaveAttribute('href','/forgot-password');const control=screen.getByRole('checkbox',{name:'Reduce interface animations'});expect(control).not.toBeChecked();control.focus();await userEvent.keyboard(' ');expect(control).toBeChecked();expect(document.documentElement).toHaveAttribute('data-reduce-motion');expect(JSON.parse(localStorage.getItem('campusride.motion.v1')!)).toEqual({version:1,reduce:true})})
it('handles unavailable storage and applies the preference for this page',async()=>{vi.spyOn(Storage.prototype,'setItem').mockImplementation(()=>{throw Error('blocked')});show();await userEvent.click(screen.getByRole('checkbox'));expect(screen.getByRole('status')).toHaveTextContent('until the page is reloaded');expect(document.documentElement).toHaveAttribute('data-reduce-motion')})
it('uses the existing logout action',async()=>{show();await userEvent.click(screen.getByRole('button',{name:'Sign out'}));expect(logout).toHaveBeenCalled()})
