import { useEffect, useState } from 'react'
import {
  Activity, ArrowLeft, ArrowRight, ChevronDown, CircleHelp,
  Download, Inbox, LayoutDashboard, LogOut, Plus, Search, ShieldCheck,
  SlidersHorizontal, X,
} from 'lucide-react'
import {
  CATEGORIES, PRIORITIES, STATUSES, apiRequest, downloadTicketsCsv,
  loadSession, saveSession, setSessionListener,
} from './api'
import { dateLabel, initials, slaLabel } from './utils/format'
import { PriorityBadge, SlaBadge, StatusBadge } from './components/Badges'
import { AuthScreen } from './components/AuthScreen'
import { AnalyticsPanel } from './components/AnalyticsPanel'
import { TicketFormModal } from './components/TicketFormModal'
import { TicketDrawer } from './components/TicketDrawer'
import { AccountModal } from './components/AccountModal'

const EMPTY_STATS = {
  total: 0,
  open: 0,
  inProgress: 0,
  waiting: 0,
  resolved: 0,
  closed: 0,
  unassigned: 0,
  assignedToMe: 0,
  slaBreached: 0,
  avgResolutionHours: null,
  byCategory: {},
  byPriority: {},
}

function App() {
  const [session, setSession] = useState(() => loadSession())
  const [activeView, setActiveView] = useState(() => (window.location.hash === '#tickets' ? 'tickets' : 'overview'))
  const [authMode, setAuthMode] = useState('login')
  const [authForm, setAuthForm] = useState({ name: '', email: '', password: '' })
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)

  const [tickets, setTickets] = useState([])
  const [stats, setStats] = useState(EMPTY_STATS)
  const [agents, setAgents] = useState([])
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [priorityFilter, setPriorityFilter] = useState('')
  const [categoryFilter, setCategoryFilter] = useState('')
  const [queueFilter, setQueueFilter] = useState('all')
  const [sortBy, setSortBy] = useState('updatedAt')
  const [sortDir, setSortDir] = useState('desc')
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(8)
  const [totalElements, setTotalElements] = useState(0)
  const [pageCount, setPageCount] = useState(0)

  const [selected, setSelected] = useState(null)
  const [timeline, setTimeline] = useState([])
  const [comment, setComment] = useState('')
  const [internalNote, setInternalNote] = useState(false)
  const [showForm, setShowForm] = useState(false)
  const [showAccount, setShowAccount] = useState(false)
  const [editing, setEditing] = useState(false)
  const [ticketForm, setTicketForm] = useState({
    title: '',
    description: '',
    category: CATEGORIES[0],
    priority: 'MEDIUM',
    status: 'OPEN',
    resolutionNote: '',
  })

  const token = session?.token
  const user = session?.user
  const isAgent = user?.role === 'AGENT'

  useEffect(() => {
    setSessionListener((nextSession) => setSession(nextSession))
    return () => setSessionListener(null)
  }, [])

  function buildFilterParams(nextPage = page) {
    const params = new URLSearchParams({
      page: String(nextPage),
      size: String(pageSize),
      sortBy,
      sortDir,
    })
    if (search.trim()) params.set('q', search.trim())
    if (statusFilter) params.set('status', statusFilter)
    if (priorityFilter) params.set('priority', priorityFilter)
    if (categoryFilter) params.set('category', categoryFilter)
    if (isAgent && queueFilter === 'mine') params.set('assignedToMe', 'true')
    if (isAgent && queueFilter === 'unassigned') params.set('unassigned', 'true')
    if (queueFilter === 'sla') params.set('slaBreached', 'true')
    return params
  }

  async function loadTickets(nextPage = page) {
    const params = buildFilterParams(nextPage)
    const result = await apiRequest(`/tickets?${params}`)
    setTickets(result.content)
    setPageCount(result.totalPages)
    setTotalElements(result.totalElements)
    setPage(result.page)
  }

  async function refresh(nextPage = page) {
    if (!token) return
    try {
      const [dashboard, agentList] = await Promise.all([
        apiRequest('/dashboard'),
        isAgent ? apiRequest('/agents') : Promise.resolve([]),
      ])
      setStats({ ...EMPTY_STATS, ...dashboard })
      setAgents(agentList)
      await loadTickets(nextPage)
    } catch (issue) {
      setError(issue.message)
    }
  }

  useEffect(() => {
    if (token) refresh(0)
  }, [token, search, statusFilter, priorityFilter, categoryFilter, queueFilter, sortBy, sortDir, pageSize])

  useEffect(() => {
    const syncActiveView = () => setActiveView(window.location.hash === '#tickets' ? 'tickets' : 'overview')
    window.addEventListener('hashchange', syncActiveView)
    return () => window.removeEventListener('hashchange', syncActiveView)
  }, [])

  function flashNotice(message) {
    setNotice(message)
    window.setTimeout(() => setNotice((curr) => (curr === message ? '' : curr)), 4000)
  }

  async function submitAuth(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      const path = authMode === 'login' ? '/auth/login' : '/auth/register'
      const payload = authMode === 'login'
        ? { email: authForm.email, password: authForm.password }
        : authForm
      const result = await apiRequest(path, { method: 'POST', body: JSON.stringify(payload) }, { auth: false })
      saveSession(result)
      setAuthForm({ name: '', email: '', password: '' })
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function signOut() {
    const current = loadSession()
    try {
      if (current?.refreshToken) {
        await apiRequest('/auth/logout', {
          method: 'POST',
          body: JSON.stringify({ refreshToken: current.refreshToken }),
        }, { auth: false })
      }
    } catch {
      // Clear local session regardless of network errors during sign-out.
    }
    saveSession(null)
    setTickets([])
    setSelected(null)
    setShowAccount(false)
  }

  async function signOutAllDevices() {
    setBusy(true)
    try {
      await apiRequest('/auth/logout-all', { method: 'POST' })
      saveSession(null)
      setTickets([])
      setSelected(null)
      setShowAccount(false)
      flashNotice('Signed out from all devices')
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function handleUpdateProfile(name) {
    setBusy(true)
    setError('')
    try {
      const updatedUser = await apiRequest('/auth/me', {
        method: 'PUT',
        body: JSON.stringify({ name }),
      })
      const current = loadSession()
      if (current) {
        saveSession({ ...current, user: updatedUser })
      }
      flashNotice('Profile updated')
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function handleChangePassword({ currentPassword, newPassword }) {
    setBusy(true)
    setError('')
    try {
      const result = await apiRequest('/auth/change-password', {
        method: 'POST',
        body: JSON.stringify({ currentPassword, newPassword }),
      })
      saveSession(result)
      flashNotice('Password updated and previous sessions revoked')
      return true
    } catch (issue) {
      setError(issue.message)
      return false
    } finally {
      setBusy(false)
    }
  }

  async function openTicket(ticket) {
    setSelected(ticket)
    setInternalNote(false)
    setTicketForm({
      title: ticket.title,
      description: ticket.description,
      category: ticket.category,
      priority: ticket.priority,
      status: ticket.status,
      resolutionNote: ticket.resolutionNote || '',
    })
    try {
      const [comments, activity] = await Promise.all([
        apiRequest(`/tickets/${ticket.id}/comments`),
        apiRequest(`/tickets/${ticket.id}/activity`),
      ])
      setTimeline(
        [
          ...activity.map((item) => ({ ...item, kind: 'activity' })),
          ...comments.map((item) => ({
            ...item,
            kind: 'comment',
            detail: item.body,
            actor: item.author,
          })),
        ].sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt))
      )
    } catch (issue) {
      setError(issue.message)
    }
  }

  async function saveTicket(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      const path = editing ? `/tickets/${selected.id}` : '/tickets'
      const result = await apiRequest(path, {
        method: editing ? 'PUT' : 'POST',
        body: JSON.stringify(ticketForm),
      })
      setShowForm(false)
      setEditing(false)
      flashNotice(editing ? 'Ticket updated' : 'Ticket submitted')
      if (editing) {
        setSelected(result)
      }
      await refresh(editing ? page : 0)
      if (editing) await openTicket(result)
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function updateTicket(patch) {
    setBusy(true)
    setError('')
    try {
      const updated = await apiRequest(`/tickets/${selected.id}`, {
        method: 'PUT',
        body: JSON.stringify({ ...ticketForm, ...patch }),
      })
      setSelected(updated)
      setTicketForm({
        title: updated.title,
        description: updated.description,
        category: updated.category,
        priority: updated.priority,
        status: updated.status,
        resolutionNote: updated.resolutionNote || '',
      })
      await refresh()
      await openTicket(updated)
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function assignTicket(agentId) {
    setBusy(true)
    setError('')
    try {
      const updated = await apiRequest(`/tickets/${selected.id}/assignment`, {
        method: 'PUT',
        body: JSON.stringify({ agentId: agentId ? Number(agentId) : null }),
      })
      setSelected(updated)
      await refresh()
      await openTicket(updated)
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function postComment(event) {
    event.preventDefault()
    if (!comment.trim()) return
    setBusy(true)
    setError('')
    try {
      await apiRequest(`/tickets/${selected.id}/comments`, {
        method: 'POST',
        body: JSON.stringify({ body: comment, internalNote: isAgent && internalNote }),
      })
      setComment('')
      setInternalNote(false)
      await openTicket(selected)
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function removeTicket() {
    if (!window.confirm('Delete this ticket and its history?')) return
    setBusy(true)
    try {
      await apiRequest(`/tickets/${selected.id}`, { method: 'DELETE' })
      setSelected(null)
      flashNotice('Ticket deleted')
      await refresh()
    } catch (issue) {
      setError(issue.message)
    } finally {
      setBusy(false)
    }
  }

  async function handleExportCsv() {
    setError('')
    try {
      await downloadTicketsCsv(buildFilterParams(0))
      flashNotice('Exported CSV report')
    } catch (issue) {
      setError(issue.message)
    }
  }

  function startCreate() {
    setEditing(false)
    setTicketForm({
      title: '',
      description: '',
      category: CATEGORIES[0],
      priority: 'MEDIUM',
      status: 'OPEN',
      resolutionNote: '',
    })
    setShowForm(true)
  }

  function resetFilters() {
    setSearch('')
    setStatusFilter('')
    setPriorityFilter('')
    setCategoryFilter('')
    setQueueFilter('all')
    setSortBy('updatedAt')
    setSortDir('desc')
    setPage(0)
  }

  if (!session) {
    return (
      <AuthScreen
        mode={authMode}
        setMode={setAuthMode}
        form={authForm}
        setForm={setAuthForm}
        onSubmit={submitAuth}
        busy={busy}
        error={error}
        clearError={() => setError('')}
      />
    )
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#overview" aria-label="Relay home">
          <span className="brand-mark"><Activity size={19} /></span>
          <span>relay<span className="brand-dot">.</span></span>
        </a>

        <div className="workspace-label">WORKSPACE</div>
        <nav className="side-nav">
          <a
            className={`nav-item ${activeView === 'overview' ? 'active' : ''}`}
            href="#overview"
            aria-current={activeView === 'overview' ? 'page' : undefined}
            onClick={() => setSelected(null)}
          >
            <LayoutDashboard size={17} /> Overview
          </a>
          <a
            className={`nav-item ${activeView === 'tickets' ? 'active' : ''}`}
            href="#tickets"
            aria-current={activeView === 'tickets' ? 'page' : undefined}
            onClick={() => setSelected(null)}
          >
            <Inbox size={17} /> {isAgent ? 'All tickets' : 'My tickets'}
            <span className="nav-count">{stats.total}</span>
          </a>
        </nav>

        <div className="sidebar-bottom">
          <button
            type="button"
            className="help-box help-button"
            onClick={() => setShowAccount(true)}
          >
            <span className="help-icon"><ShieldCheck size={17} /></span>
            <div>
              <strong>Security &amp; profile</strong>
              <small>Password &amp; sessions</small>
            </div>
            <ArrowRight size={15} />
          </button>

          <div className="profile-row">
            <span className="avatar avatar-olive">{initials(user.name)}</span>
            <button type="button" className="profile-copy profile-trigger" onClick={() => setShowAccount(true)}>
              <strong>{user.name}</strong>
              <small>{isAgent ? 'Support agent' : 'Customer'}</small>
            </button>
            <button
              type="button"
              className="icon-button signout-button"
              onClick={signOut}
              title="Sign out"
              aria-label="Sign out"
            >
              <LogOut size={16} />
            </button>
          </div>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div className="breadcrumb">
            Workspace <span>/</span>{' '}
            <strong>{activeView === 'tickets' ? (isAgent ? 'All tickets' : 'My tickets') : 'Overview'}</strong>
          </div>
          <div className="top-actions">
            <span className="today-label"><span className="live-dot" /> Secured session</span>
            <button
              type="button"
              className="avatar avatar-coral avatar-btn"
              onClick={() => setShowAccount(true)}
              title="Account and security settings"
            >
              {initials(user.name)}
            </button>
          </div>
        </header>

        <section className="page-content">
          <div className="welcome-row" id="overview">
            <div>
              <div className="eyebrow">
                {new Intl.DateTimeFormat('en', { weekday: 'long', month: 'long', day: 'numeric' }).format(new Date())}
              </div>
              <h1>{isAgent ? 'Support operations' : 'Your support desk'}<span className="heading-period">.</span></h1>
              <p>
                {isAgent
                  ? 'Monitor SLA targets, triage incoming tickets, and collaborate with internal notes.'
                  : 'Track every support request, SLA timeline, and agent reply in one place.'}
              </p>
            </div>
            <div className="welcome-actions">
              {isAgent && (
                <button type="button" className="secondary-button" onClick={handleExportCsv}>
                  <Download size={15} /> Export CSV
                </button>
              )}
              <button type="button" className="primary-button" onClick={startCreate}>
                <Plus size={17} /> New ticket
              </button>
            </div>
          </div>

          <AnalyticsPanel stats={stats} isAgent={isAgent} showBreakdowns={activeView === 'overview'} />

          <section className="ticket-section" id="tickets">
            <div className="section-heading">
              <div>
                <div className="eyebrow">SUPPORT QUEUE</div>
                <h2>{isAgent ? 'Ticket queue' : 'Recent tickets'} ({totalElements})</h2>
              </div>
              <button type="button" className="text-button" onClick={resetFilters}>
                <SlidersHorizontal size={15} /> Reset filters
              </button>
            </div>

            <div className="queue-tabs">
              <button
                type="button"
                className={`queue-tab ${queueFilter === 'all' ? 'active' : ''}`}
                onClick={() => { setPage(0); setQueueFilter('all') }}
              >
                All ({stats.total})
              </button>
              {isAgent && (
                <>
                  <button
                    type="button"
                    className={`queue-tab ${queueFilter === 'mine' ? 'active' : ''}`}
                    onClick={() => { setPage(0); setQueueFilter('mine') }}
                  >
                    Assigned to me ({stats.assignedToMe ?? 0})
                  </button>
                  <button
                    type="button"
                    className={`queue-tab ${queueFilter === 'unassigned' ? 'active' : ''}`}
                    onClick={() => { setPage(0); setQueueFilter('unassigned') }}
                  >
                    Unassigned ({stats.unassigned ?? 0})
                  </button>
                </>
              )}
              <button
                type="button"
                className={`queue-tab ${queueFilter === 'sla' ? 'active' : ''}`}
                onClick={() => { setPage(0); setQueueFilter('sla') }}
              >
                SLA overdue ({stats.slaBreached ?? 0})
              </button>
            </div>

            <div className="filter-bar">
              <label className="search-box">
                <Search size={17} />
                <input
                  placeholder="Search subject or details..."
                  value={search}
                  onChange={(event) => { setPage(0); setSearch(event.target.value) }}
                />
              </label>

              <div className="filter-select">
                <select value={statusFilter} onChange={(event) => { setPage(0); setStatusFilter(event.target.value) }}>
                  <option value="">All statuses</option>
                  {STATUSES.map((value) => (
                    <option key={value} value={value}>{value.replace('_', ' ')}</option>
                  ))}
                </select>
                <ChevronDown size={14} />
              </div>

              <div className="filter-select">
                <select value={priorityFilter} onChange={(event) => { setPage(0); setPriorityFilter(event.target.value) }}>
                  <option value="">All priorities</option>
                  {PRIORITIES.map((value) => (
                    <option key={value} value={value}>{value}</option>
                  ))}
                </select>
                <ChevronDown size={14} />
              </div>

              <div className="filter-select">
                <select value={categoryFilter} onChange={(event) => { setPage(0); setCategoryFilter(event.target.value) }}>
                  <option value="">All categories</option>
                  {CATEGORIES.map((value) => (
                    <option key={value} value={value}>{value}</option>
                  ))}
                </select>
                <ChevronDown size={14} />
              </div>

              <div className="filter-select">
                <select
                  aria-label="Sort tickets"
                  value={`${sortBy}:${sortDir}`}
                  onChange={(event) => {
                    const [field, dir] = event.target.value.split(':')
                    setPage(0)
                    setSortBy(field)
                    setSortDir(dir)
                  }}
                >
                  <option value="updatedAt:desc">Recently updated</option>
                  <option value="createdAt:desc">Newest first</option>
                  <option value="dueAt:asc">Earliest SLA due</option>
                  <option value="priority:desc">Highest priority</option>
                </select>
                <ChevronDown size={14} />
              </div>
            </div>

            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Ticket</th>
                    <th>Category</th>
                    <th>Priority</th>
                    <th>Status</th>
                    <th>SLA</th>
                    {isAgent && <th>Assignee</th>}
                    <th>Updated</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {tickets.map((ticket) => {
                    const sla = slaLabel(ticket)
                    return (
                      <tr key={ticket.id} onClick={() => openTicket(ticket)}>
                        <td>
                          <div className="ticket-title">
                            <span className="ticket-id">#{String(ticket.id).padStart(4, '0')}</span>
                            <strong>{ticket.title}</strong>
                            <small>
                              {isAgent ? `by ${ticket.createdBy.name}` : `Created ${dateLabel(ticket.createdAt)}`}
                            </small>
                          </div>
                        </td>
                        <td><span className="category-label">{ticket.category}</span></td>
                        <td><PriorityBadge value={ticket.priority} /></td>
                        <td><StatusBadge value={ticket.status} /></td>
                        <td><SlaBadge sla={sla} /></td>
                        {isAgent && (
                          <td>
                            <span className="assignee-cell">
                              {ticket.assignedAgent ? (
                                <>
                                  <span className="avatar avatar-mini">{initials(ticket.assignedAgent.name)}</span>
                                  {ticket.assignedAgent.name.split(' ')[0]}
                                </>
                              ) : (
                                <span className="unassigned">Unassigned</span>
                              )}
                            </span>
                          </td>
                        )}
                        <td className="date-cell">{dateLabel(ticket.updatedAt)}</td>
                        <td>
                          <button type="button" className="row-arrow" title="Open ticket">
                            <ArrowRight size={16} />
                          </button>
                        </td>
                      </tr>
                    )
                  })}
                  {!tickets.length && (
                    <tr>
                      <td colSpan={isAgent ? 8 : 7}>
                        <div className="empty-state">
                          <span><Inbox size={21} /></span>
                          <strong>No tickets found</strong>
                          <small>Try adjusting your filters or create a ticket.</small>
                          <button type="button" onClick={startCreate}>
                            Create a ticket <ArrowRight size={14} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>

            <div className="pagination">
              <div className="page-meta">
                <span>Page {pageCount ? page + 1 : 0} of {pageCount}</span>
                <select
                  aria-label="Rows per page"
                  className="page-size-select"
                  value={pageSize}
                  onChange={(event) => { setPage(0); setPageSize(Number(event.target.value)) }}
                >
                  <option value={8}>8 / page</option>
                  <option value={15}>15 / page</option>
                  <option value={25}>25 / page</option>
                </select>
              </div>
              <div>
                <button type="button" disabled={page <= 0} onClick={() => loadTickets(page - 1)} title="Previous page">
                  <ArrowLeft size={16} />
                </button>
                <button type="button" disabled={page + 1 >= pageCount} onClick={() => loadTickets(page + 1)} title="Next page">
                  <ArrowRight size={16} />
                </button>
              </div>
            </div>
          </section>

          {notice && (
            <div className="toast-notice" role="status">
              <span>{notice}</span>
              <button type="button" onClick={() => setNotice('')} aria-label="Dismiss"><X size={15} /></button>
            </div>
          )}
          {error && (
            <div className="toast-error" role="alert">
              <span>{error}</span>
              <button type="button" onClick={() => setError('')} aria-label="Dismiss"><X size={15} /></button>
            </div>
          )}
        </section>
      </main>

      {showForm && (
        <TicketFormModal
          title={editing ? 'Edit ticket' : 'Create a ticket'}
          value={ticketForm}
          setValue={setTicketForm}
          onSubmit={saveTicket}
          onClose={() => setShowForm(false)}
          busy={busy}
          editing={editing}
          isAgent={isAgent}
        />
      )}

      {selected && (
        <TicketDrawer
          ticket={selected}
          user={user}
          isAgent={isAgent}
          agents={agents}
          timeline={timeline}
          comment={comment}
          setComment={setComment}
          internalNote={internalNote}
          setInternalNote={setInternalNote}
          busy={busy}
          onClose={() => setSelected(null)}
          onEdit={() => {
            setEditing(true)
            setTicketForm({
              title: selected.title,
              description: selected.description,
              category: selected.category,
              priority: selected.priority,
              status: selected.status,
              resolutionNote: selected.resolutionNote || '',
            })
            setShowForm(true)
          }}
          onStatus={(status) => updateTicket({ ...ticketForm, status })}
          onPriority={(priority) => updateTicket({ ...ticketForm, priority })}
          onAssign={assignTicket}
          onComment={postComment}
          onDelete={removeTicket}
        />
      )}

      {showAccount && (
        <AccountModal
          user={user}
          busy={busy}
          onClose={() => setShowAccount(false)}
          onUpdateProfile={handleUpdateProfile}
          onChangePassword={handleChangePassword}
          onLogoutAll={signOutAllDevices}
        />
      )}
    </div>
  )
}

export default App
