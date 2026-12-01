import { useState } from 'react'
import { Activity, ArrowRight, Check, Eye, EyeOff, ShieldCheck, Sparkles } from 'lucide-react'
import { passwordChecks } from '../utils/format'

export function AuthScreen({ mode, setMode, form, setForm, onSubmit, busy, error, clearError }) {
  const [showPassword, setShowPassword] = useState(false)
  const register = mode === 'register'
  const checks = passwordChecks(form.password)
  const passwordValid = !register || checks.every((c) => c.ok)

  return (
    <main className="auth-page">
      <section className="auth-art">
        <a className="brand brand-light" href="#home">
          <span className="brand-mark"><Activity size={19} /></span>
          <span>relay<span className="brand-dot">.</span></span>
        </a>
        <div className="art-copy">
          <span className="art-kicker"><Sparkles size={14} /> SUPPORT, IN SYNC</span>
          <h1>Good support<br />moves everyone<br /><em>forward.</em></h1>
          <p>Your conversations, SLA targets, and team collaboration in one secure workspace.</p>
          <div className="art-note">
            <div className="note-avatars"><span>MK</span><span>AL</span><span>JD</span></div>
            <div><strong>People-first support</strong><small>Role-scoped access. Full audit trail.</small></div>
            <ArrowRight size={16} />
          </div>
        </div>
        <div className="art-index">01 <span /> 03</div>
      </section>

      <section className="auth-panel">
        <div className="auth-form-wrap">
          <div className="eyebrow">{register ? 'CREATE YOUR ACCOUNT' : 'WELCOME BACK'}</div>
          <h2>{register ? 'Get the help you need.' : 'Let’s get you sorted.'}</h2>
          <p className="auth-subtitle">
            {register
              ? 'Set up your space and keep every request on track.'
              : 'Sign in to pick up where you left off.'}
          </p>

          <form className="auth-form" onSubmit={onSubmit}>
            {register && (
              <label>
                Your name
                <input
                  autoComplete="name"
                  minLength={2}
                  maxLength={100}
                  required
                  value={form.name}
                  onChange={(event) => setForm({ ...form, name: event.target.value })}
                  placeholder="Jamie Chen"
                />
              </label>
            )}

            <label>
              Email address
              <input
                type="email"
                autoComplete="email"
                required
                value={form.email}
                onChange={(event) => setForm({ ...form, email: event.target.value })}
                placeholder="you@company.com"
              />
            </label>

            <label>
              Password
              <div className="password-input-wrap">
                <input
                  type={showPassword ? 'text' : 'password'}
                  autoComplete={register ? 'new-password' : 'current-password'}
                  minLength={register ? 8 : undefined}
                  maxLength={72}
                  required
                  value={form.password}
                  onChange={(event) => setForm({ ...form, password: event.target.value })}
                  placeholder={register ? 'Use a strong password' : 'Enter your password'}
                />
                <button
                  type="button"
                  className="password-toggle"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                </button>
              </div>
            </label>

            {register && (
              <div className="password-checklist" aria-live="polite">
                {checks.map((item) => (
                  <span key={item.key} className={`check-chip ${item.ok ? 'ok' : ''}`}>
                    <Check size={11} /> {item.label}
                  </span>
                ))}
              </div>
            )}

            {error && <div className="form-error" role="alert">{error}</div>}

            <button className="primary-button auth-submit" disabled={busy || !passwordValid}>
              {busy ? 'Please wait...' : register ? 'Create account' : 'Sign in'} <ArrowRight size={17} />
            </button>
          </form>

          <div className="auth-switch">
            {register ? 'Already have an account?' : 'New to Relay?'}{' '}
            <button
              type="button"
              onClick={() => {
                clearError()
                setMode(register ? 'login' : 'register')
              }}
            >
              {register ? 'Sign in' : 'Create an account'}
            </button>
          </div>

          <div className="auth-foot">
            <span><ShieldCheck size={11} /> JWT + REFRESH ROTATION</span>
            <span><span className="live-dot" /> Rate-limited &amp; encrypted</span>
          </div>
        </div>
      </section>
    </main>
  )
}
