import { api } from './client'
import type { AuthResponse, LoginRequest, RegisterRequest, SseTicketResponse, User } from './types'

/** Kimlik uçları (backend: AuthController, UserController, SseController). */
export async function login(request: LoginRequest): Promise<AuthResponse> {
  const { data } = await api.post<AuthResponse>('/auth/login', request)
  return data
}

export async function register(request: RegisterRequest): Promise<AuthResponse> {
  const { data } = await api.post<AuthResponse>('/auth/register', request)
  return data
}

export async function fetchMe(): Promise<User> {
  const { data } = await api.get<User>('/users/me')
  return data
}

/** SSE aboneliği için tek kullanımlık bilet (JWT URL'ye konmaz). */
export async function fetchSseTicket(): Promise<SseTicketResponse> {
  const { data } = await api.post<SseTicketResponse>('/sse/ticket')
  return data
}
