import { Alert } from '../../shared/ui/Alert'
import { Badge } from '../../shared/ui/Badge'
import type { Assignment } from '../my-bus/myBusApi'
type Status = Assignment['bus']['status']
export function BusStatus({ status }: { status: Status }) {
 return <Badge variant={status === 'ACTIVE' ? 'success' : 'warning'}>{status === 'ACTIVE' ? 'Active' : status === 'MAINTENANCE' ? 'In maintenance' : 'Inactive'}</Badge>
}
export function BusUnavailable({ status }: { status: Status }) {
 return status === 'ACTIVE' ? null : <Alert variant="warning" title="Bus currently unavailable">Your official assignment remains in place. Contact your college transport office for guidance.</Alert>
}
