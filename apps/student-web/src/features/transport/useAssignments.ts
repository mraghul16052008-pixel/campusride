import { getAssignments } from '../my-bus/myBusApi'
import { useStudentResource } from './useStudentResource'
export function useAssignments() { return useStudentResource(getAssignments) }
