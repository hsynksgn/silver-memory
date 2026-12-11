import { useOutletContext } from 'react-router'
import type { Job } from '../api/types'

/** İlan sekmeleri ilanı tekrar istemeden JobLayout'un bağlamından okur. */
export function useJob(): Job {
  return useOutletContext<Job>()
}
