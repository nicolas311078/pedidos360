import axios from 'axios'

export const TOKEN_KEY = 'pedidos360_token'

// En la nube (build de produccion) todas las llamadas /api pasan por el API
// Gateway de AWS, que valida el JWT antes de llegar al BFF. En local queda
// vacio: las rutas son relativas y el proxy de Vite las envia al BFF.
export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || ''
})

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem(TOKEN_KEY)
      if (!window.location.pathname.startsWith('/login') && !window.location.pathname.startsWith('/auth/')) {
        window.location.href = '/login'
      }
    }
    return Promise.reject(error)
  }
)