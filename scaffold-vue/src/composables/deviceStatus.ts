import { onMounted, onUnmounted } from 'vue'
import { authSession } from '@/api'

/** 在设备通信状态变化或重新连接后刷新当前视图。 */
export function useDeviceStatus(onChange: () => void) {
  let socket: WebSocket | null = null
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null
  let leaving = false

  function connect() {
    const token = authSession.token()
    if (!token || leaving) return
    const apiBase = import.meta.env.VITE_API_BASE_URL || '/api'
    const url = new URL(`${apiBase.replace(/\/$/, '')}/data-monitor/device-communication-status/ws`, window.location.origin)
    url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
    const current = new WebSocket(url)
    socket = current
    current.onopen = () => current.send(JSON.stringify({ type: 'auth', token }))
    current.onmessage = event => {
      try {
        const message = JSON.parse(event.data)
        if (message.type === 'ready' || message.type === 'deviceCommunicationStatus') onChange()
      } catch { /* Ignore malformed notifications; reconnect will refresh state. */ }
    }
    current.onclose = event => {
      if (socket === current) socket = null
      if (!leaving && event.code !== 1008 && authSession.token()) reconnectTimer = setTimeout(connect, 3000)
    }
  }

  onMounted(connect)
  onUnmounted(() => {
    leaving = true
    if (reconnectTimer) clearTimeout(reconnectTimer)
    socket?.close()
  })
}
