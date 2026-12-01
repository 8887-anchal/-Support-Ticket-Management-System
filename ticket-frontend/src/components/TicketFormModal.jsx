import { ArrowRight, X } from 'lucide-react'
import { CATEGORIES, PRIORITIES, STATUSES } from '../api'

export function TicketFormModal({ title, value, setValue, onSubmit, onClose, busy, editing, isAgent }) {
  const showResolutionNote = editing && isAgent && (value.status === 'RESOLVED' || value.status === 'CLOSED')

  return (
    <div className="modal-backdrop" onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <section className="form-modal" role="dialog" aria-modal="true" aria-label={title}>
        <div className="modal-head">
          <div>
            <div className="eyebrow">TICKET WORKSPACE</div>
            <h2>{title}</h2>
          </div>
          <button type="button" className="icon-button" onClick={onClose} title="Close">
            <X size={19} />
          </button>
        </div>

        <form onSubmit={onSubmit} className="ticket-form">
          <label>
            Subject
            <input
              required
              maxLength={160}
              value={value.title}
              onChange={(event) => setValue({ ...value, title: event.target.value })}
              placeholder="What can we help with?"
            />
          </label>

          <label>
            Details
            <textarea
              required
              maxLength={10000}
              rows={5}
              value={value.description}
              onChange={(event) => setValue({ ...value, description: event.target.value })}
              placeholder="Share any details that might help us resolve this..."
            />
          </label>

          <div className="form-row">
            <label>
              Category
              <select
                value={value.category}
                onChange={(event) => setValue({ ...value, category: event.target.value })}
              >
                {CATEGORIES.map((item) => (
                  <option key={item} value={item}>{item}</option>
                ))}
              </select>
            </label>

            <label>
              Priority
              <select
                value={value.priority}
                onChange={(event) => setValue({ ...value, priority: event.target.value })}
              >
                {PRIORITIES.map((item) => (
                  <option key={item} value={item}>{item}</option>
                ))}
              </select>
            </label>
          </div>

          {editing && isAgent && (
            <label>
              Status
              <select
                value={value.status}
                onChange={(event) => setValue({ ...value, status: event.target.value })}
              >
                {STATUSES.map((item) => (
                  <option key={item} value={item}>{item.replace('_', ' ')}</option>
                ))}
              </select>
            </label>
          )}

          {showResolutionNote && (
            <label>
              Resolution summary (optional)
              <textarea
                maxLength={2000}
                rows={3}
                value={value.resolutionNote || ''}
                onChange={(event) => setValue({ ...value, resolutionNote: event.target.value })}
                placeholder="Summarize how this issue was resolved..."
              />
            </label>
          )}

          <div className="modal-actions">
            <button type="button" className="secondary-button" onClick={onClose}>Cancel</button>
            <button className="primary-button" disabled={busy}>
              {busy ? 'Saving...' : editing ? 'Save changes' : 'Submit ticket'} <ArrowRight size={16} />
            </button>
          </div>
        </form>
      </section>
    </div>
  )
}
