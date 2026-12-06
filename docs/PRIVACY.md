# Birl's privacy notice: DRAFT

**Status: a draft for Connor to read, change and approve before release 3 goes live.** It isn't
legal advice, and nothing in the app links to it yet. Bracketed text is for Connor to fill in.
"Open points" at the end lists what needs his decision.

---

## Privacy notice

Last updated: [date]

Birl is a practice planner for pipers. This notice says what Birl keeps about you, why, where,
for how long, and what you can do about it. It's written for the UK GDPR and the Data Protection
Act 2018.

### Who runs Birl

Birl is run by [Connor's full name], who is the data controller. Write to [contact email]
about anything in this notice.

### What Birl keeps

- **Your account:** your name and email address, and which service you signed in with (Apple or
  Google), as that service gives them to Birl. With Apple you can choose to hide your email;
  Birl then gets a relay address from Apple.
- **What you put in:** your tunes (names, types, lengths, parts, notes, keys), fixed sets,
  session plans, settings, and your practice log: which tunes you played, on which nights, and
  for how long.
- **Nothing else about you.** Birl has no adverts, no analytics or tracking scripts, and doesn't
  build a profile of you. It doesn't use your location, contacts or anything else on your phone.

The server keeps a short technical log (when a request came, from which address, and whether it
worked) to keep Birl running and secure. [How long: 14 days is suggested.]

### Why, and the lawful basis

- **To give you the service you signed up for:** keeping your practice so you can pick it up on
  any device, and recommending what to play. The lawful basis is contract: it's what Birl is for.
- **To keep Birl running and secure:** the technical log and backups. The lawful basis is
  legitimate interests: a service that keeps your data has to protect it.
- **To improve the list of tune names:** when you add a tune whose name isn't in Birl's list,
  Birl counts that name and its type so common ones can be added. Only the name, the type and a
  count are kept, never who typed it. The lawful basis is legitimate interests. This holds no
  personal data, but it's listed here so you know.

### Where it's kept, and who else is involved

- **Amazon Web Services**, in London: Birl's server, its database and its backups.
- **Apple and Google**: only to sign you in. Birl never sees your Apple or Google password.
  Their own privacy policies cover what they keep.
- **GitHub** hosts Birl's code and builds the app, but holds none of your data.

Birl doesn't sell or share your data with anyone else. Your data stays in the UK.

### How long

- Your account and everything in it: for as long as you have the account.
- When you delete your account, everything is removed from the server straight away. Copies in
  backups go when those backups expire, within [35] days, and aren't used in the meantime.
- The technical log: [14] days.

### Your rights

You can:
- **see and download** everything Birl keeps about you: Settings, "Download my data";
- **correct** it: everything you put in can be edited in the app;
- **delete** it: Settings, "Delete my account". It can't be undone;
- **object** to the technical log or the name counts, by writing to [contact email].

You can also complain to the Information Commissioner's Office (ico.org.uk, 0303 123 1113). It
would help to hear from you first.

### Cookies and storage on your phone

Birl uses one cookie to keep you signed in. It's strictly necessary, so it needs no consent
banner. The app also keeps tonight's session and your recent practice on your phone, so it works
without a connection; signing out clears that.

### Children

Birl is for people aged [13] and over. [If children under 13 are to use it, this needs more thought
first.]

### Changes

If this notice changes in a way that matters, Birl will say so in the app before the change
takes effect.

---

## Open points for Connor

1. **The controller's name and a contact email**, for the notice. A dedicated address
   (privacy@birlpractice.com, say) keeps your own email out of it.
2. **The ICO's data protection fee.** Anyone processing personal data for a service usually has
   to pay it, at the lowest tier about £52 a year, unless an exemption applies. Check with the
   ICO's self-assessment before going live.
3. **The ages:** 13 and over is the usual line for online services in the UK. Younger pipers
   (pipe bands have many) would bring in the Children's Code.
4. **How long the technical log is kept:** 14 days is suggested.
5. **Account linking:** if an Apple and a Google sign-in for the same person become one account
   (DESIGN.md leaves this open), say so here.
6. **Later releases:** subscriptions (Stripe), push reminders and "edit by asking" (the Claude
   API) each add something to this notice before they ship.
