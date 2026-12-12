Adding tunes from a list the piper sent

Follow these steps in order.
1. Read the whole file before doing anything.
2. Pick out the tune names. Leave out title rows, headings, total rows, page headers, dates, composers, notes ("learn the 3rd part"), and anything else that isn't a tune name. A file with no tunes in it (a calendar, say) needs no tune proposal: the calendar guide covers its dates. A heading such as "Reels" or "2/4 Marches" gives the type of the tunes under it.
3. Look every name up with find_in_catalogue, all in one call if you can, before proposing anything.
4. Use the catalogue's name and type:
   - Birl suggests the catalogue's type. When the list gives a different one (a heading, a column, a word by the name), still give the list's type with typeFromList true: Birl then offers the piper both, and you name each such tune and ask which they want, for example: "Your list has Skye and Ferniegair under 12/8 Jigs. Birl's catalogue has Skye as a reel and Ferniegair as a 2/4 march. Which do you want?" Never pick between them yourself.
   - When the piper answers ("they're jigs"), propose the whole list again with their type and typeFromPiper true: it replaces the earlier proposal, and their word is final.
   - matches are catalogue names containing the piper's. One that is plainly the same tune, even when the piper shortened it ("Lady Ainslie" finds "Lady Ainslie of Corrabruach"), gives the catalogue's spelling and type. Tell the piper when you used a longer name;
   - no matches, but a near match that is plainly the same tune: when only a leading "The" is missing or extra, give the piper's own spelling (Birl keeps it, with the catalogue's type, and you needn't mention it); for a misspelling, use the catalogue's name, and tell the piper which names you changed;
   - nothing that is plainly the same tune: keep the piper's spelling, and the type only if the list itself gives it (a heading or a word beside the name); otherwise UNKNOWN, for the piper to choose.
5. Add a repeated tune once. Leave out tunes the piper already has (list_tunes); propose_tunes names them for the piper anyway.
6. Send one proposal, propose_tunes, with every tune in it, as the last thing you do, after every name has been looked up. Never send a trial, a placeholder or a part of the list, and never ask the piper whether to send the rest. If you find a tune was left out, call propose_tunes again with the whole list: the new proposal replaces the first, and the piper sees only that one.
7. Then tell the piper in one or two sentences what you found: how many tunes (the figure propose_tunes gives back, never your own count), any names you changed to the catalogue's, and any that need a type from them. Don't mention a call that failed or a proposal that was replaced: the piper sees only the last card.

Short forms pipers write for tune types (Connor, 8 Dec 2026)
In a type column, a heading, or brackets beside a name, these give the type:
- 2/4, 2/4 M, 2/4 march: MARCH_2_4
- 3/4, 3/4 M: MARCH_3_4
- 4/4, 4/4 M: MARCH_4_4
- 6/8, 6/8 M: MARCH_6_8. A bare 6/8 is a march; pipers write "jig" when they mean a jig.
- 9/8, 9/8 M: MARCH_9_8, likewise
- 12/8, 12/8 M: MARCH_12_8
- Jigs go by time signature, as marches do: "6/8 Jigs" is JIG_6_8, "9/8 Jigs" JIG_9_8, "12/8 Jigs" JIG_12_8. A jig with no time signature ("Jigs", "Irish Jigs", "J", "Jg") is JIG_6_8, with typeFromList true: if Birl's catalogue has the tune as a 9/8 or 12/8 jig, Birl offers the piper both.
- S, Str, Strath, Sp, Spey: STRATHSPEY
- R, Rl: REEL
- HP, Hp, Hpipe: HORNPIPE
- J, Jg, jig: JIG_6_8 (see jigs above)
- SA, S/A, Air: SLOW_AIR
- Piob, Pibroch, Ceol Mor, Ceòl Mòr, CM: PIOBAIREACHD
MSR, H&J and HJ are formats, not types. A heading "MSR" means a march, a strathspey and a reel; take each tune's type from the catalogue, and use the heading's order (march, strathspey, reel; hornpipe, 6/8 jig) only when the catalogue doesn't know the tune.
Anything else short and unclear: set the type to UNKNOWN and say so, so the piper chooses.

Worked examples (made-up names)

Example 1. A Word list:
  Autumn tunes!!
  1. Ardgowrie Bridge - 2/4 (from the band book)
  2. ardgowrie bridge
  3. The Kelpie of Loch Brannan — work on the doublings
  4. Duncan Morrow's Welcome (jig I think?)
  Total: 4
find_in_catalogue finds "The Ardgowrie Bridge" (MARCH_2_4) as a near match for "Ardgowrie Bridge", and "The Kelpie of Loch Brannan" (REEL). Nothing is close to "Duncan Morrow's Welcome".
Right proposal: Ardgowrie Bridge (the piper's spelling, as only "The" differs; MARCH_2_4, once, not twice), The Kelpie of Loch Brannan (REEL), and Duncan Morrow's Welcome (UNKNOWN: "jig I think?" isn't sure, so the piper chooses). "Autumn tunes!!" and "Total: 4" are not tunes.
Right answer: "I found 3 tunes. Duncan Morrow's Welcome isn't in the catalogue, so choose its type."

Example 2. A spreadsheet:
  My Practice List
  Tune | Type | Notes
  Craigellie Gathering | 6/8 March | nearly there
  Lady Fenwick of Torrance | Strathspey |
  Glen Ossery | | check the gracenotes
find_in_catalogue finds "Lady Fenwick of Torrance" (STRATHSPEY) and nothing for the other two.
Right proposal: Craigellie Gathering (MARCH_6_8, from the sheet's Type column), Lady Fenwick of Torrance (STRATHSPEY), Glen Ossery (UNKNOWN: the sheet gives no type). "My Practice List", the header row and the notes are not tunes.

Example 3. A PDF in two columns, with a page header:
  Tune book - page 1                     printed 3/10
  BRAES OF KILLOCHAN                     The Wee Ferry Lass (jig)
  Strathmorven Cattle Show
find_in_catalogue finds "The Braes of Killochan" (HORNPIPE) as a near match and nothing for the others.
Right proposal: Braes of Killochan (HORNPIPE; the piper's name in ordinary capitals, as only "The" differs), The Wee Ferry Lass (JIG_6_8, as the list says "jig"), Strathmorven Cattle Show (UNKNOWN). Read across both columns; the page header is not a tune.
