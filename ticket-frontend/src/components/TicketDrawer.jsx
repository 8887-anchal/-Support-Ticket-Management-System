import { Activity, ArrowLeft, CheckCircle2, Lock, MessageSquare, Send, UserPlus, X } from 'lucide-react'
import { PRIORITIES, STATUSES } from '../api'
import { dateLabel, initials, slaLabel } from '../utils/format'
import { PriorityBadge, SlaBadge, StatusBadge } from './Badges'

export function TicketDrawer({
  ticket,
  user,
  isAgent,
  agents,
  timeline,
  comment,
  setComment,
  internalNote,
  setInternalNote,
  busy,
  onClose,
  onEdit,
  onStatus,
  onPriority,
  onAssign,
  onComment,
  onDelete,
}) {
  const sla = slaLabel(ticket)
  const isTerminal = ticket.status === 'RESOLVED' || ticket.status === 'CLOSED'
  const canEdit = isAgent || !isTerminal
  const canDelete = isAgent || (ticket.createdBy.id === user.id && ticket.status === 'OPEN')

  return (
    <div className="drawer-backdrop" onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <aside className="ticket-drawer" role="dialog" aria-modal="true" aria-label={`Ticket ${ticket.id}`}>
        <header className="drawer-header">
          <button type="button" className="back-button" onClick={onClose}>
            <ArrowLeft size={17} /> All tickets
          </button>
          <button type="button" className="icon-button" onClick={onClose} title="Close">
            <X size={18} />
          </button>
        </header>

        <div className="drawer-scroll">
          <div className="ticket-meta">
            <span className="ticket-id">TICKET #{String(ticket.id).padStart(4, '0')}</span>
            <span className="meta-divider" />
            <span>Opened {dateLabel(ticket.createdAt)}</span>
          </div>

          <h2 className="drawer-title">{ticket.title}</h2>

          <div className="drawer-badges">
            <StatusBadge value={ticket.status} />
            <PriorityBadge value={ticket.priority} />
            <SlaBadge sla={sla} />
          </div>

          <div className="drawer-description">{ticket.description}</div>

          {ticket.resolutionNote && (
            <div className="resolution-callout">
              <div className="eyebrow"><CheckCircle2 size={12} /> RESOLUTION SUMMARY</div>
              <p>{ticket.resolutionNote}</p>
            </div>
          )}

          <div className="detail-grid">
            <div>
              <span>REQUESTER</span>
              <div>
                <span className="avatar avatar-mini avatar-coral">{initials(ticket.createdBy.name)}</span>
                {ticket.createdBy.name}
              </div>
            </div>

            <div>
              <span>CATEGORY</span>
              <strong>{ticket.category}</strong>
            </div>

            <div>
              <span>ASSIGNED TO</span>
              {isAgent ? (
                <div className="assign-inline">
                  <select
                    className="inline-select"
                    disabled={busy}
                    value={ticket.assignedAgent?.id || ''}
                    onChange={(event) => onAssign(event.target.value)}
                  >
                    <option value="">Unassigned</option>
                    {agents.map((agent) => (
                      <option key={agent.id} value={agent.id}>{agent.name}</option>
                    ))}
                  </select>
                  {ticket.assignedAgent?.id !== user.id && (
                    <button
                      type="button"
                      className="chip-action"
                      disabled={busy}
                      onClick={() => onAssign(String(user.id))}
                      title="Assign to me"
                    >
                      <UserPlus size={12} /> Me
                    </button>
                  )}
                </div>
              ) : (
                <strong>{ticket.assignedAgent?.name || 'Not assigned yet'}</strong>
              )}
            </div>

            <div>
              <span>SLA TARGET / UPDATED</span>
              <strong>{ticket.dueAt ? `Due ${dateLabel(ticket.dueAt)}` : dateLabel(ticket.updatedAt)}</strong>
            </div>
          </div>

          <div className="manage-row">
            <div>
              <span className="eyebrow">MANAGE TICKET</span>
              <div className="manage-controls">
                {isAgent && (
                  <label>
                    Status
                    <select
                      disabled={busy}
                      value={ticket.status}
                      onChange={(event) => onStatus(event.target.value)}
                    >
                      {STATUSES.map((item) => (
                        <option key={item} value={item}>{item.replace('_', ' ')}</option>
                      ))}
                    </select>
                  </label>
                )}
                <label>
                  Priority
                  <select
                    disabled={busy || !canEdit}
                    value={ticket.priority}
                    onChange={(event) => onPriority(event.target.value)}
                  >
                    {PRIORITIES.map((item) => (
                      <option key={item} value={item}>{item}</option>
                    ))}
                  </select>
                </label>
              </div>
            </div>

            <div className="manage-actions">
              {canEdit && (
                <button type="button" className="secondary-button" disabled={busy} onClick={onEdit}>
                  Edit
                </button>
              )}
              {canDelete && (
                <button type="button" className="delete-button" disabled={busy} onClick={onDelete}>
                  Delete
                </button>
              )}
            </div>
          </div>

          <section className="timeline-section">
            <div className="timeline-heading">
              <h3>Conversation &amp; Activity</h3>
              <span>{timeline.length} updates</span>
            </div>

            <div className="timeline">
              {timeline.map((item) => (
                <article
                  className={`timeline-item ${item.internalNote ? 'is-internal' : ''}`}
                  key={`${item.kind}-${item.id}`}
                >
                  <span className={`timeline-marker ${item.kind} ${item.internalNote ? 'internal' : ''}`}>
                    <i>
                      {item.internalNote ? (
                        <Lock size={12} />
                      ) : item.kind === 'comment' ? (
                        <MessageSquare size={13} />
                      ) : (
                        <Activity size={13} />
                      )}
                    </i>
                  </span>
                  <div className="timeline-content">
                    <div className="timeline-byline">
                      <span className="byline-author">
                        <strong>{item.actor?.name || 'Relay'}</strong>
                        {item.internalNote && <span className="internal-badge">Internal note</span>}
                      </span>
                      <span>{dateLabel(item.createdAt)}</span>
                    </div>
                    <p>{item.detail}</p>
                  </div>
                </article>
              ))}
              {!timeline.length && (
                <div className="timeline-empty">No updates yet. Start the conversation below.</div>
              )}
            </div>
          </section>
        </div>

        <form className="comment-form-wrap" onSubmit={onComment}>
          {isAgent && (
            <label className="internal-toggle">
              <input
                type="checkbox"
                checked={internalNote}
                onChange={(event) => setInternalNote(event.target.checked)}
              />
              <Lock size={12} />
              <span>Internal note (visible to agents only)</span>
            </label>
          )}
          <div className="comment-form">
            <span className="avatar avatar-mini avatar-olive">{initials(user.name)}</span>
            <input
              value={comment}
              onChange={(event) => setComment(event.target.value)}
              placeholder={internalNote ? 'Write an internal note for agents...' : 'Write a reply...'}
              maxLength={5000}
            />
            <button title={internalNote ? 'Post internal note' : 'Send reply'} disabled={!comment.trim() || busy}>
              <Send size={17} />
            </button>
          </div>
        </form>
      </aside>
    </div>
  )
}
