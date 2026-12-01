import { useState } from 'react'
import { Check, KeyRound, LogOut, Shield, X } from 'lucide-react'
import { passwordChecks } from '../utils/format'

export function AccountModal({ user, busy, onClose, onUpdateProfile, onChangePassword, onLogoutAll }) {
  const [name, setName] = useState(user.name || '')
  const [passwords, setPasswords] = useState({ currentPassword: '', newPassword: '' })
  const checks = passwordChecks(passwords.newPassword)
  const passwordValid = checks.every((c) => c.ok)

  async function handleProfileSubmit(event) {
    event.preventDefault()
    if (!name.trim()) return
    await onUpdateProfile(name.trim())
  }

  async function handlePasswordSubmit(event) {
    event.preventDefault()
    if (!passwordValid) return
    const ok = await onChangePassword(passwords)
    if (ok) {
      setPasswords({ currentPassword: '', newPassword: '' })
    }
  }

  return (
    <div className="modal-backdrop" onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <section className="form-modal account-modal" role="dialog" aria-modal="true" aria-label="Account and security">
        <div className="modal-head">
          <div>
            <div className="eyebrow">ACCOUNT &amp; SECURITY</div>
            <h2>{user.name}</h2>
          </div>
          <button type="button" className="icon-button" onClick={onClose} title="Close">
            <X size={19} />
          </button>
        </div>

        <div className="account-sections">
          <div className="account-badge-row">
            <span className="security-chip"><Shield size={13} /> Role: {user.role}</span>
            <span className="account-email">{user.email}</span>
          </div>

          <form className="ticket-form compact-form" onSubmit={handleProfileSubmit}>
            <label>
              Display name
              <input
                required
                minLength={2}
                maxLength={100}
                value={name}
                onChange={(event) => setName(event.target.value)}
              />
            </label>
            <div className="inline-actions">
              <button className="secondary-button" disabled={busy || name.trim() === user.name}>
                Update name
              </button>
            </div>
          </form>

          <form className="ticket-form compact-form bordered-top" onSubmit={handlePasswordSubmit}>
            <div className="eyebrow"><KeyRound size={11} /> CHANGE PASSWORD</div>
            <label>
              Current password
              <input
                type="password"
                autoComplete="current-password"
                required
                value={passwords.currentPassword}
                onChange={(event) => setPasswords({ ...passwords, currentPassword: event.target.value })}
              />
            </label>
            <label>
              New strong password
              <input
                type="password"
                autoComplete="new-password"
                required
                minLength={8}
                maxLength={72}
                value={passwords.newPassword}
                onChange={(event) => setPasswords({ ...passwords, newPassword: event.target.value })}
              />
            </label>
            <div className="password-checklist">
              {checks.map((item) => (
                <span key={item.key} className={`check-chip ${item.ok ? 'ok' : ''}`}>
                  <Check size={11} /> {item.label}
                </span>
              ))}
            </div>
            <div className="inline-actions">
              <button className="primary-button" disabled={busy || !passwordValid || !passwords.currentPassword}>
                Change password
              </button>
            </div>
          </form>

          <div className="session-revoke-box">
            <div>
              <strong>Active sessions</strong>
              <small>Revoke all refresh tokens and sign out from every browser or device.</small>
            </div>
            <button type="button" className="delete-button" disabled={busy} onClick={onLogoutAll}>
              <LogOut size={14} /> Sign out all devices
            </button>
          </div>
        </div>
      </section>
    </div>
  )
}
