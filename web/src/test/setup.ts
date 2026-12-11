import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

// Her testten sonra DOM ve oturum deposu temizlenir; testler birbirini etkilemez
afterEach(() => {
  cleanup()
  localStorage.clear()
})
