export function dateLabel(value) {
  if (!value) return '—'
  return new Intl.DateTimeFormat('en', {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  }).format(new Date(value))
}

export function initials(name = '') {
  return name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0] || '')
    .join('')
    .toUpperCase() || '?'
}

export function slaLabel(ticket) {
  if (!ticket?.dueAt) return null
  if (ticket.status === 'RESOLVED' || ticket.status === 'CLOSED') {
    return { text: 'Completed', tone: 'done' }
  }
  const diffMs = new Date(ticket.dueAt).getTime() - Date.now()
  if (diffMs <= 0) {
    const overdueHours = Math.max(1, Math.round(Math.abs(diffMs) / 3_600_000))
    return { text: `Overdue ${overdueHours}h`, tone: 'breached' }
  }
  const hoursLeft = Math.ceil(diffMs / 3_600_000)
  if (hoursLeft <= 4) {
    return { text: `Due in ${hoursLeft}h`, tone: 'warning' }
  }
  if (hoursLeft < 48) {
    return { text: `Due in ${hoursLeft}h`, tone: 'ok' }
  }
  return { text: `Due in ${Math.ceil(hoursLeft / 24)}d`, tone: 'ok' }
}

export function passwordChecks(password = '') {
  return [
    { key: 'length', label: '8–72 characters', ok: password.length >= 8 && password.length <= 72 },
    { key: 'upper', label: 'Uppercase letter', ok: /[A-Z]/.test(password) },
    { key: 'lower', label: 'Lowercase letter', ok: /[a-z]/.test(password) },
    { key: 'digit', label: 'Number (0–9)', ok: /\d/.test(password) },
    { key: 'special', label: 'Special character', ok: /[^A-Za-z0-9\s]/.test(password) },
  ]
}
