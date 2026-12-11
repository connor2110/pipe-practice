# Birl on its server

Release 3's hosting (docs/PLAN.md section 9, "Hosting shape"): one small server running the Compose
stack, with HTTPS from Caddy, nightly backups to S3 and a weekly restore test. CI checks all of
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
| `backup.sh` | A dump of the database, checked, then copied to `BACKUP_TARGET`. Nightly, by `birl-backup.timer`. |
| `restore-test.sh` | Restores the newest backup into a throwaway database and checks it. Weekly, by `birl-restore-test.timer`. |
| `metrics.sh` | The server's memory, disk and CPU, sent to CloudWatch for the alarms in `infra/alerts.tf`; and the app's own: the slowest `/sessions/recommend`, the 5xx answers and the slowest call to Claude, read from the API's Actuator on `127.0.0.1:8081` (published to the server alone, never through Caddy; no alarms on these yet). Every minute, by `birl-metrics.timer`. |
| `systemd/` | The timers and the services they run. |
| `journald/`, `logrotate/` | Keeping the technical log 14 days (docs/PRIVACY.md). |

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

## Restoring for real

Only after losing the database. Stop the API and web app. Restore the chosen dump into the live database with `pg_restore --clean --if-exists`. Then start them again. Try it with `restore-test.sh` on that dump first.
