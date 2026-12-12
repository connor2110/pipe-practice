# Birl on its server

Release 3's hosting (docs/PLAN.md section 9, "Hosting shape"): one small server running the Compose
stack, with HTTPS from Caddy, backups to S3 every 6 hours and a weekly restore test. CI checks all of
this on every pull request (the `production-stack` job), with a local certificate.

**Not without sign-in.** With `GOOGLE_CLIENT_ID` empty, the API has no sign-in: anyone who can reach
it could read and change everything. So on the server the API refuses to start without it
(`BIRL_REQUIRE_SIGN_IN`, true unless `.env` sets it false, as only CI's local trial does).

| File | What it is |
| --- | --- |
| `compose.prod.yaml` | The database, API and web app from the published images, behind Caddy. Only ports 80 and 443 are open. |
| `Caddyfile` | HTTPS for `SITE_ADDRESS`, a certificate from Let's Encrypt, security headers, and HTTP sent on to HTTPS. |
| `.env.example` | What the server's `.env` holds: the database password, the address, where backups go. |
| `deploy.sh` | Pulls the newest images and recreates what changed. Every 5 minutes, by `birl-deploy.timer`. |
| `backup.sh` | A dump of the database, checked, then copied to `BACKUP_TARGET`. Every 6 hours (03:15, 09:15, 15:15 and 21:15 UK time), by `birl-backup.timer`. |
| `restore-test.sh` | Restores the newest backup into a throwaway database and checks it. Weekly, by `birl-restore-test.timer`. |
| `metrics.sh` | The server's memory, disk and CPU, sent to CloudWatch for the alarms in `infra/alerts.tf`; and the app's own: the slowest `/sessions/recommend`, the 5xx answers and the slowest call to Claude, read from the API's Actuator on `127.0.0.1:8081` (published to the server alone, never through Caddy; no alarms on these yet). Every minute, by `birl-metrics.timer`. |
| `systemd/` | The timers and the services they run. |
| `journald/`, `logrotate/` | Keeping the technical log 14 days (docs/PRIVACY.md). |
| `loadtest/` | The load test: how many pipers at once the stack holds, on any machine with Docker, never the server. `loadtest/run.sh` runs it all; `loadtest/README.md` says how. |

## How a change reaches the server

1. A pull request merges to main.
2. CI builds the images and pushes them to GitHub's registry, `ghcr.io/connor2110/pipe-practice/api` and `/web`, tagged with the commit and `latest`. GitHub's own token signs in: no long-lived keys.
3. Within 5 minutes the server's `deploy.sh` pulls them and restarts what changed. The API runs any new migrations as it starts.
   When the new API image has migrations the database hasn't had, `deploy.sh` first takes a backup
   (`backup.sh`, checked as always). If that fails it deploys nothing, and the old version keeps
   running.

**When a deploy fails** (the pull, that backup, or the new containers never healthy), `deploy.sh`
exits with an error, which `journalctl -u birl-deploy` shows. It also sends CloudWatch
`DeployFailed` = 1, and the `birl-deploy-failed` alarm (`infra/alerts.tf`) emails Connor. Before
that alarm, nothing told him unless the failure took the API down: the site-down check asks
`/api/health` through Caddy, so it sees the API, not just the page.

## Going back

Every image is tagged with its commit's first 12 characters as well as `latest`, so an earlier
release can be run again. On the server, in `/opt/birl`:

1. **Pin the earlier release.** Find its commit on GitHub (main's history), then:
   ```
   echo 'BIRL_VERSION=1a2b3c4d5e6f' | sudo birl-set-env
   sudo ./deploy.sh
   ```
   `deploy.sh` now pulls and runs that commit's images, and keeps to them every 5 minutes.
2. **Back to the newest**, once the fix is out: set `BIRL_VERSION=latest` the same way, and run
   `sudo ./deploy.sh`.
3. **If the database has already been changed** (the bad release had a migration): the earlier
   release still runs on it, because migrations only add (the rule in the repository's CLAUDE.md),
   and Flyway leaves alone the migrations it doesn't know. CI checks this on every pull request
   (the `production-stack` job's "Going back" step), with the release before. Only if a migration
   itself did damage: restore the backup `deploy.sh` took just before it ("Restoring for real",
   below). Logs made since that backup are lost.

Tried: CI's "Going back" step runs these same Compose commands on every pull request. It pins the
API to the published `latest` (the release before), checks it's healthy and reads the data, then
goes back to the new images. Not tried on the live server.

The packages must be public for the server to pull them without a key. After the first publish, set each one to public in the repository's Packages settings. Alternatively, keep them private and give the server a read-only token.

## Setting up the server (once)

Connor's to do: the AWS account, billing and the server itself (`infra/`, with its README).

1. A Lightsail server in London, Ubuntu 24.04, 2 GB. Only ports 22 (from Connor's address), 80 and 443 open.
2. Install Docker and the Compose plugin, from Docker's own apt repository.
3. Copy this folder to `/opt/birl`, owned by root.
4. Make `/opt/birl/.env` from `.env.example` and fill it in. Run `chmod 600 .env`. Install the two helpers: `install -m 0755 bin/birl-set-env bin/birl-set-aws-key /usr/local/bin/`. After that, set or change a line of `.env` with `echo 'KEY=value' | sudo birl-set-env`, which prints only the names it sets.
5. The AWS CLI (installed by `infra/first-boot.sh`): sign in as root with the `birl-server` user's key. Pipe "ACCESS_KEY_ID SECRET" into `sudo birl-set-aws-key`, which sets region `eu-west-2` and prints only the key's last four characters. `aws configure` also works. It can only use the backup bucket and send the server's figures (infra/README.md).
6. Copy `systemd/*` to `/etc/systemd/system/`, then run:
   ```
   systemctl daemon-reload
   systemctl enable --now birl-deploy.timer birl-backup.timer birl-restore-test.timer birl-metrics.timer
   ```
7. Keep the technical log 14 days, as docs/PRIVACY.md says. The containers log to the system journal (compose.prod.yaml):
   ```
   mkdir -p /etc/systemd/journald.conf.d && cp journald/birl.conf /etc/systemd/journald.conf.d/
   systemctl restart systemd-journald
   cp logrotate/rsyslog logrotate/ufw /etc/logrotate.d/
   ```
8. Run `./deploy.sh` once by hand, then `./backup.sh` and `./restore-test.sh`, and check all three pass.
9. Point `usebirl.co.uk` at the server's static IP: an A record at GoDaddy, where the domain's DNS is. Caddy gets the certificate on the first visit.
10. The tune-name catalogue, which is private and so never in the repo or the image:
   - Copy the CSV (`name,type`) to `/opt/birl/tune-names/tune-names.csv`.
   - Set `BIRL_TUNE_NAMES_FILE=/tune-names/tune-names.csv` in `.env`.
   - Run `./deploy.sh`, or restart the API.

   Each start adds the file's new names and logs how many.

## Checking on it

- `systemctl list-timers 'birl-*'`: when each last ran and runs next.
- `journalctl -u birl-backup -u birl-restore-test --since '-8 days'`: the backups and restore tests, each with its size and counts.
- `docker compose -f compose.prod.yaml --env-file .env ps`: the four containers and their health.

## The hosting decision: one server

Decided by Connor (11 Dec 2026): "i think we're fine for now but keep a note to explore this further
especially with costs". So Birl runs on **one server**, knowingly:

- **Backups every 6 hours** (03:15, 09:15, 15:15 and 21:15 UK time; Connor, 11 Dec 2026: "Yes, every
  6 hours"), so **up to 6 hours of practice logs can be lost**. Each is checked with `pg_restore`
  before it's kept, and the bucket keeps each for 35 days. (Nightly at 03:15 until then.)
- **A restore test every Sunday** at 04:30, of the newest backup. Its timer was switched on after
  Sunday 6 December's run time, so its first run is Sunday 13 December 2026.
- **If the server is lost, the site is down** until it's rebuilt by hand (below).
- **Nothing alarms on a missing backup.** The alarms (`infra/alerts.tf`) watch the site, and the
  server's memory, disk and CPU; none checks that a backup arrived lately.
- **Size:** a dump was 251 KB on 11 Dec 2026 (226 to 251 KB that week). Four a day for 35 days
  is 140 dumps, about 35 MB at that size: pennies a month in S3.
- To look at later (the planning session keeps this): backups more often, a managed database, a
  second server, and what each costs.

**A deploy's gap.** When a new API image arrives, the API restarts and runs any migrations, and
requests to it fail until it's healthy again. Measured on the live site on 11 Dec 2026 (the health
check asked once a second through Caddy, during a deploy at 21:13 UTC): **22 seconds** of 502
answers from the API, then normal. (Only the API was asked: the web app's container doesn't
restart when only the API's image changes.)

## The load test

How many pipers practising at once one 2 GB server holds (builder note 64). It runs this folder's
`compose.prod.yaml`, memory limits and all, on a machine with Docker (the main PC), never on the
server. From the repository's root:

```
deploy/loadtest/run.sh
```

It builds the images, seeds 200 made-up pipers with a year of practice each, steps from 10 to 200
pipers playing at once, and prints a table for docs/PLAN.md section 9 ("The load test").
[`loadtest/README.md`](loadtest/README.md) has what each piper does, the settings, and how its
test-only sign-in is kept out of the production image.

## Rebuilding the server

**Not tried end to end.** Each step is one this repository already uses, but the whole hasn't been
done, and it mustn't be tried on the live server. From the main PC, where Terraform's state lives:

1. **A new server.** Terraform guards the server (`prevent_destroy`). Lift that for the rebuild,
   then `terraform apply` in `infra/` to make a new instance. The static IP is its own resource, and
   is attached to the new server, so the address and the domain's A record stay as they are.
2. **Set it up** as in "Setting up the server" above, steps 2 to 8. Make `.env` afresh, from the
   list below.
3. **Restore the newest backup.** Find it with `aws s3 ls` on `BACKUP_TARGET`, try it with
   `./restore-test.sh <file>`, then restore it into the new database with `pg_restore --clean
   --if-exists`, with the API and web app stopped. Then `./deploy.sh`.
4. **Point the address at it.** With the static IP kept, nothing to do. If it changed, update the
   A record at GoDaddy and wait for it, then check the certificate arrives.
5. Check: the site and sign-in work, `systemctl list-timers 'birl-*'` shows all four, and a backup
   and the restore test pass by hand.

## The server's secrets

They're kept in `/opt/birl/.env`: owned by root, mode 600, so only root on the server can read it.
That's an accepted exception to the repository's rule of AWS's secret store when deployed (Connor,
11 Dec 2026: "Yes, keep the file"). It's looked at again when the hosting next changes (a managed
database or a second server). Don't move them, or add a secret store, until asked.

What `.env` holds, by name only, and where each comes from on a rebuild:

| Name | Secret | Where it's (re)issued |
| --- | --- | --- |
| `DB_PASSWORD` | yes | Made up anew: a long random string. It only lives here and in the database container. |
| `SITE_ADDRESS` | no | `usebirl.co.uk`. |
| `BACKUP_TARGET` | no | Terraform's `backup_target` output (`infra/`). |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | the secret, yes | Google Cloud console, the project's OAuth client: add a new secret, delete the old. |
| `ANTHROPIC_API_KEY` | yes | Anthropic's console, API keys: a new key, then revoke the old. The Surface keeps its own copy for the model test (it'd need fetching again). |
| `BIRL_ASSISTANT_MODEL` | no | As `compose.prod.yaml` says. |
| `BIRL_TUNE_NAMES_FILE` | no | `/tune-names/tune-names.csv`. The CSV itself is private: from Connor's `birl-data` folder. |
| `BIRL_ADMIN_ACCOUNTS` | no | Connor's account number (1), from the database. |

Outside `.env`: the `birl-server` user's AWS access key, in root's AWS settings (`birl-set-aws-key`).
It's reissued in AWS's IAM console (`infra/README.md`).

## Changing the backup schedule on the server

The server's copy of `systemd/birl-backup.timer` only changes when it's copied over. That needs a
person with the server's key (Connor, or the planning session with his OK):

```
sudo cp /path/to/birl-backup.timer /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl restart birl-backup.timer
systemctl list-timers birl-backup.timer
```

## Restoring for real

Only after losing the database. Stop the API and web app. Restore the chosen dump into the live database with `pg_restore --clean --if-exists`. Then start them again. Try it with `restore-test.sh` on that dump first.
