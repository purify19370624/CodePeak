const ADMIN_PORT = '5174'

export function isAdminPortal() {
  return window.location.port === ADMIN_PORT
}

function portalOrigin(port) {
  return `${window.location.protocol}//${window.location.hostname}${port ? `:${port}` : ''}`
}

export function adminPortalUrl(path = '/admin') {
  return `${portalOrigin(ADMIN_PORT)}${path}`
}

export function userPortalUrl(path = '/') {
  return isAdminPortal()
    ? `${portalOrigin(import.meta.env.DEV ? '5173' : '')}${path}`
    : path
}
