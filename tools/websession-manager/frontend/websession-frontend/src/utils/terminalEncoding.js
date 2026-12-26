export function decodeTerminalOutput(data) {
  const binary = atob(data)

  return Uint8Array.from(binary, (char) => char.charCodeAt(0))
}
