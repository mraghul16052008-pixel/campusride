import { useId } from 'react'
import { ChevronDown, Monitor, Moon, Sun } from 'lucide-react'
import { Button } from '../../shared/ui/Button'
import { Dialog } from '../../shared/ui/Dialog'
import { setAppearance, useAppearance } from './appearance'

const choices = [
  { value: 'light', label: 'Light', icon: Sun },
  { value: 'dark', label: 'Dark', icon: Moon },
  { value: 'system', label: 'System', icon: Monitor },
] as const

export function AppearanceControl() {
  const preference = useAppearance()
  const group = useId()
  const { icon: CurrentIcon, label: currentLabel } = choices.find(choice => choice.value === preference) ?? choices[2]

  return (
    <Dialog
      title="Appearance"
      description="System follows your device setting."
      compact
      trigger={
        <Button variant="text" className="shrink-0 gap-1.5 px-3" aria-label={`Appearance, ${currentLabel} selected`}>
          <CurrentIcon size={17} aria-hidden="true" />
          <span aria-hidden="true">{currentLabel}</span>
          <ChevronDown size={13} className="text-muted" aria-hidden="true" />
        </Button>
      }
    >
      <fieldset className="grid gap-0.5">
        <legend className="sr-only">Appearance preference</legend>
        {choices.map(({ value, label, icon: Icon }) => (
          <label
            key={value}
            className="flex min-h-11 cursor-pointer items-center gap-3 rounded-lg px-2.5 text-sm hover:bg-surface has-checked:bg-selected has-checked:font-semibold has-checked:text-brand has-[:focus-visible]:outline-3 has-[:focus-visible]:outline-offset-1 has-[:focus-visible]:outline-focus"
          >
            <Icon size={17} className="shrink-0" aria-hidden="true" />
            <span className="min-w-0 flex-1">{label}</span>
            <input
              type="radio"
              className="appearance-option size-4 shrink-0 accent-brand"
              name={group}
              aria-label={label}
              checked={preference === value}
              onChange={() => setAppearance(value)}
            />
          </label>
        ))}
      </fieldset>
    </Dialog>
  )
}
