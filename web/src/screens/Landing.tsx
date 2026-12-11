import '@fontsource/google-sans/500.css'
import googleG from '../google-g.svg'

/**
 * The public landing page (DESIGN.md, "The public landing page"; Connor, 10 Dec 2026): what Birl
 * is and does, the demo video, and sign-in. Signed out, it's what "/" shows; it's always at
 * "/about", and Settings' "About Birl" opens it there ("?from=app"), where its button reads "Open
 * Birl". It asks the server nothing, so it's quick, and Google and search engines can read it.
 *
 * The wording is the planning session's proposal, not yet agreed by Connor, apart from "Who it's
 * for" (his: "made by pipers for pipers", and no name on it). Not on it until he says: a price or
 * the word "free", figures or user counts, quotes, or real pipers' names.
 */
export function Landing({ providers = ['google'], signedIn = false }: {
  /** The sign-in services the server offers; at /about, without asking it, Google's. */
  providers?: string[]
  /** Opened from inside the app: its buttons go back to it rather than to sign-in. */
  signedIn?: boolean
}) {
  const google = providers.includes('google')
  const apple = providers.includes('apple')
  // Where "Sign in" goes: Google's sign-in, or with no Google, the sign-in screen (?sign-in), which
  // offers whatever the server has; never "/" again, which would be this page.
  const signIn = google ? '/api/oauth2/authorization/google' : '/?sign-in'
  // A button per service, Apple first as on the sign-in screen (DESIGN.md).
  const start = signedIn ? (
    <a className="primary-button landing-start" href="/">Open Birl</a>
  ) : (
    <div className="landing-start">
      {apple && <a className="primary-button" href="/api/oauth2/authorization/apple">Continue with Apple</a>}
      {google && (
        <a className="google-button" href="/api/oauth2/authorization/google">
          <img src={googleG} alt="" width={20} height={20} />
          <span>Continue with Google</span>
        </a>
      )}
      {!apple && !google && <a className="primary-button" href={signIn}>Sign in</a>}
    </div>
  )
  return (
    <div className="landing">
      <header className="landing-top">
        <span className="landing-mark">
          <img src="/icon.svg" alt="" width={32} height={32} />
          Birl
        </span>
        <a className="link-button" href={signedIn ? '/' : signIn}>
          {signedIn ? 'Open Birl' : 'Sign in'}
        </a>
      </header>

      <main>
        <section className="landing-opening" aria-labelledby="landing-headline">
          <div>
            <h1 id="landing-headline" className="landing-headline">Practise everything, evenly.</h1>
            <p className="landing-lead">
              Birl is a practice planner for solo pipers. Tell it your tunes and how long you&apos;ve got, and it picks
              what&apos;s due.
            </p>
            {start}
          </div>
          <figure className="landing-video">
            {/*
              The demo (DESIGN.md): silent, made at phone size by `npm run demo` (web/demo) on the
              demo tunes Connor approved. It doesn't play by itself: a still, then the browser's own
              controls; and it isn't fetched until asked for. WebM first; the MP4 for browsers
              without it (older iPhones).
            */}
            <video className="landing-phone landing-player" poster="/demo/poster.jpg" preload="none"
              controls muted playsInline width={390} height={844}
              aria-label="Demo of Birl: a tune list read by the assistant, tonight's session shortened, a tune swapped, two items played, a plan asked for in a sentence, then Progress">
              <source src="/demo/birl-demo.webm" type="video/webm" />
              <source src="/demo/birl-demo.mp4" type="video/mp4" />
            </video>
            <figcaption className="secondary">
              A short demo: a tune list uploaded and read by the assistant, tonight&apos;s session shortened to 20
              minutes, a tune swapped, two items played, a new plan asked for in a sentence, then progress.
            </figcaption>
          </figure>
        </section>

        <section className="landing-blocks" aria-label="What it does">
          <h2 className="landing-heading">What it does</h2>
          <article>
            <h3>Your tunes</h3>
            <p>Type them in, or hand Birl a list as a Word, Excel, PDF or text file. It knows the tune types pipers
              use, from 2/4 marches to piobaireachd.</p>
          </article>
          <article>
            <h3>Tonight</h3>
            <p>Pick 30, 45 or 60 minutes, or any length. Birl fills it with what you haven&apos;t played lately, in
              varied combinations: an MSR, a fixed set, single tunes.</p>
          </article>
          <article>
            <h3>Play and log</h3>
            <p>Change anything you like, then play. Tick off what you actually played, and Birl remembers.</p>
          </article>
          <article>
            <h3>Over time</h3>
            <p>Every tune gets even practice. Set a date, a competition say, and everything is played at least once
              in the fortnight before it.</p>
          </article>
          <article>
            <h3>The assistant</h3>
            <p>Ask in plain words to add tunes, build a plan or pause a tune. It shows you every change before
              anything is saved.</p>
          </article>
          <article>
            <h3>On your phone</h3>
            <p>Add Birl to your home screen. It works offline, and catches up when you&apos;re back online.</p>
          </article>
        </section>

        {/* Connor, 11 Dec 2026: no name on it, "made by pipers for pipers". */}
        <section className="landing-who" aria-labelledby="landing-who">
          <h2 id="landing-who" className="landing-heading">Who it&apos;s for</h2>
          <p>Birl is for solo pipers who want every tune they play to get its share of practice, from the tunes
            they&apos;re learning to the ones they&apos;re keeping up for the next competition. Made by pipers, for
            pipers.</p>
        </section>

        <section className="landing-again">{start}</section>
      </main>

      <footer className="landing-foot">
        <a className="link-button" href="/privacy">Privacy notice</a>
        <a className="link-button" href="mailto:connorjardine97@gmail.com">Contact</a>
        {!signedIn && <a className="link-button" href={signIn}>Sign in</a>}
      </footer>
    </div>
  )
}
