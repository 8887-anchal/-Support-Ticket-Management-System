export function StatusBadge({ value }) {
  const labels = {
    OPEN: 'Open',
    IN_PROGRESS: 'In progress',
    WAITING: 'Waiting',
    RESOLVED: 'Resolved',
    CLOSED: 'Closed',
  }
  return (
    <span className={`status-pill status-${value.toLowerCase().replace('_', '-')}`}>
      <i />
      {labels[value] || value}
    </span>
  )
}

export function PriorityBadge({ value }) {
  return (
    <span className={`priority-label priority-${value.toLowerCase()}`}>
      <i />
      {value.toLowerCase()}
    </span>
  )
}

export function SlaBadge({ sla }) {
  if (!sla) return null
  return <span className={`sla-pill sla-${sla.tone}`}>{sla.text}</span>
}
