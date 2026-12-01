import { AlertTriangle, Check, Clock3, Inbox, PauseCircle, TicketCheck, UserCheck } from 'lucide-react'

function Stat({ label, value, icon, tone, detail }) {
  return (
    <article className="stat-card">
      <span className={`stat-icon ${tone}`}>{icon}</span>
      <span className="stat-detail">{detail}</span>
      <div className="stat-number">{value ?? 0}</div>
      <div className="stat-label">{label}</div>
      <div className="stat-rule" />
    </article>
  )
}

export function AnalyticsPanel({ stats, isAgent, showBreakdowns }) {
  const priorityEntries = Object.entries(stats.byPriority || {})
  const categoryEntries = Object.entries(stats.byCategory || {}).sort((a, b) => b[1] - a[1])
  const total = Math.max(stats.total || 0, 1)

  return (
    <>
      <div className="stats-grid">
        <Stat
          label={isAgent ? 'All tickets' : 'Your tickets'}
          value={stats.total}
          icon={<TicketCheck size={18} />}
          tone="mint"
          detail={stats.avgResolutionHours != null ? `Avg ${stats.avgResolutionHours}h resolve` : 'Across all time'}
        />
        <Stat
          label="Open"
          value={stats.open}
          icon={<Inbox size={18} />}
          tone="peach"
          detail={stats.slaBreached > 0 ? `${stats.slaBreached} SLA overdue` : 'Needs attention'}
        />
        <Stat
          label="In progress"
          value={stats.inProgress}
          icon={<Clock3 size={18} />}
          tone="blue"
          detail={`${stats.waiting ?? 0} waiting`}
        />
        <Stat
          label="Resolved & closed"
          value={(stats.resolved ?? 0) + (stats.closed ?? 0)}
          icon={<Check size={18} />}
          tone="yellow"
          detail={`${stats.closed ?? 0} closed`}
        />
      </div>

      {isAgent && (
        <div className="mini-metrics-row">
          <div className="mini-metric">
            <UserCheck size={14} />
            <span>Assigned to me: <strong>{stats.assignedToMe ?? 0}</strong></span>
          </div>
          <div className="mini-metric">
            <PauseCircle size={14} />
            <span>Unassigned queue: <strong>{stats.unassigned ?? 0}</strong></span>
          </div>
          <div className={`mini-metric ${stats.slaBreached > 0 ? 'alert' : ''}`}>
            <AlertTriangle size={14} />
            <span>SLA breached: <strong>{stats.slaBreached ?? 0}</strong></span>
          </div>
        </div>
      )}

      {showBreakdowns && stats.total > 0 && (
        <div className="breakdown-grid">
          <section className="breakdown-card">
            <div className="eyebrow">PRIORITY DISTRIBUTION</div>
            <div className="breakdown-bars">
              {priorityEntries.map(([priority, count]) => (
                <div className="bar-row" key={priority}>
                  <span className="bar-label">{priority}</span>
                  <div className="bar-track">
                    <div
                      className={`bar-fill priority-fill-${priority.toLowerCase()}`}
                      style={{ width: `${Math.round((count / total) * 100)}%` }}
                    />
                  </div>
                  <span className="bar-count">{count}</span>
                </div>
              ))}
            </div>
          </section>

          <section className="breakdown-card">
            <div className="eyebrow">BY CATEGORY</div>
            <div className="breakdown-bars">
              {categoryEntries.map(([category, count]) => (
                <div className="bar-row" key={category}>
                  <span className="bar-label">{category}</span>
                  <div className="bar-track">
                    <div
                      className="bar-fill category-fill"
                      style={{ width: `${Math.round((count / total) * 100)}%` }}
                    />
                  </div>
                  <span className="bar-count">{count}</span>
                </div>
              ))}
            </div>
          </section>
        </div>
      )}
    </>
  )
}
