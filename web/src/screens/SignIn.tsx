import '@fontsource/google-sans/500.css'
import googleG from '../google-g.svg'
import { useState } from 'react'

const NAMES: Record<string, string> = { google: 'Google', apple: 'Apple' }

/** Apple first, as DESIGN.md lists them: "Continue with Apple" and "Continue with Google". */
const ORDER = ['apple', 'google']

/**
 * Sign in (DESIGN.md, "Sign-in and account", release 3): the first screen when the server asks for
 * it. Signing up and signing in are the same step, with no passwords and no way to skip. A button
 * per service set up on the server; each goes to that service and comes back signed in. What went
 * wrong last time comes back as ?sign-in=…: closing the service's window says nothing; a failure,
 * or an email already with the other service, says so in a plain sentence.
 */
export function SignIn({ providers, offline = false, onRetry }: {
  providers: string[]
  /** Couldn't reach Birl to sign in: the first sign-in needs a connection. */
  offline?: boolean
  onRetry?: () => void
}) {
  const [outcome] = useState(() => new URLSearchParams(window.location.search).get('sign-in'))
  const other = outcome !== null && outcome in NAMES ? outcome : null
  // The service an email already uses comes first; otherwise DESIGN.md's order.
  const offered = ORDER.filter((provider) => providers.includes(provider))
    .sort((a, b) => Number(b === other) - Number(a === other))

  return (
    <main className="screen sign-in">
      <h1 className="title">Birl</h1>
      <p>Your practice planner for the pipes. Sign in to keep your tunes, plans and practice safe, on any phone.</p>
      {offline ? (
        <div role="alert">
          <p>Couldn't reach Birl. Signing in needs a connection the first time.</p>
          {onRetry && <button type="button" className="chip" onClick={onRetry}>Try again</button>}
        </div>
      ) : (
        <>
          {outcome === 'failed' && <p role="alert">That didn't finish. Please try again.</p>}
          {other !== null && (
            <p role="alert">That email already has a Birl account through {NAMES[other]}. Continue with {NAMES[other]} to use it.</p>
          )}
          <div className="sign-in-buttons">
            {offered.map((provider) => provider === 'google' ? (
              // Google's own button (DESIGN.md: each provider's official artwork; Google's
              // branding guidelines): its standard-colour G from Google's asset bundle, Google
              // Sans Medium, and Google's light or dark colours with the phone's setting.
              <a key={provider} className="google-button" href={`/api/oauth2/authorization/${provider}`}>
                <img src={googleG} alt="" width={20} height={20} />
                <span>Continue with Google</span>
              </a>
            ) : (
              <a key={provider} className={provider === other || (other === null && provider === offered[0]) ? 'primary-button' : 'chip wide-chip'}
                href={`/api/oauth2/authorization/${provider}`}>
                Continue with {NAMES[provider]}
              </a>
            ))}
          </div>
        </>
      )}
      <p className="secondary">
        Birl keeps your name and email from the service you choose, and what you put in: your tunes, plans and
        practice. Nothing else, and nothing is shared or sold.
      </p>
      <a className="link-button" href="/privacy">Privacy notice</a>
    </main>
  )
}
