export class TerminalSocket {
  constructor({ onOpen, onMessage, onError, onClose } = {}) {
    this.socket = null

    this.onOpen = onOpen
    this.onMessage = onMessage
    this.onError = onError
    this.onClose = onClose
  }

  connect() {
    if (this.socket) {
      return
    }

    const socketURL = import.meta.env.VITE_WS_URL || 'ws://localhost:8889/ws/terminal'

    const socket = new WebSocket(socketURL)

    this.socket = socket

    socket.onopen = () => {
      this.onOpen?.()
    }

    socket.onmessage = (event) => {
      let frame

      try {
        frame = JSON.parse(event.data)
      } catch (err) {
        this.onError?.('Invalid Websocket message')
        return
      }

      this.onMessage?.(frame)
    }

    socket.onerror = () => {
      this.onError?.('WebSocket connnection failed')
    }

    socket.onclose = (event) => {
      this.socket = null

      this.onClose?.(event)
    }
  }

  send(frame) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) {
      return false
    }

    const message = JSON.stringify(frame)

    if (new TextEncoder().encode(message).byteLength > 64 * 1024) {
      return false
    }

    this.socket.send(JSON.stringify(frame))

    return true
  }

  openSession(connection, cols, rows) {
    return this.send({
      ...connection,
      type: 'open',
      cols,
      rows,
    })
  }

  sendInput(data) {
    return this.send({
      type: 'input',
      data,
    })
  }

    sendHostKeyReply(accepted) {
        return this.send({
            type: 'host_key_reply',
            accepted,
        })
    }

  resize(cols, rows) {
    return this.send({
      type: 'resize',
      cols,
      rows,
    })
  }

  disconnect() {
    if (!this.socket) {
      return
    }

    if (
      this.socket.readyState === WebSocket.CONNECTING ||
      this.socket.readyState === WebSocket.OPEN
    ) {
      this.socket.close()
    }
  }
}
