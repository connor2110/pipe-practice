# Birl's AWS, in Terraform

What release 3 runs on (docs/PLAN.md section 9, "Hosting shape"), for Connor to apply once his AWS account is set up. CI checks the files on every pull request (`terraform fmt` and `validate`); nothing applies them automatically.

| File | What it makes |
| --- | --- |
| `server.tf` | The Lightsail server: Ubuntu 24.04, 2 GB, in London, with a fixed address. Ports 80 and 443 are open to all, and 22 only to `admin_cidr`. |
| `first-boot.sh` | The server's first boot: Docker and Compose, the AWS CLI, and automatic security updates. |
| `backups.tf` | A private, encrypted bucket for the nightly dumps that deletes each after `backup_days`. Also a `birl-backup` user that can only put, list and read in it. |
| `alerts.tf` | A monthly budget that emails at 80% and when the month is forecast to go over. Also an outside HTTPS check of `/api/health` that emails when the site is down or slow. The check is off until the domain points at the server. |
| `outputs.tf` | The server's address, `BACKUP_TARGET`, and the backup user's name. |

Roughly $12 a month for the server, a few pence for the bucket, and about $1.50 for the health check while it's on.

## Applying it (Connor)

1. **The account:** an AWS account with multi-factor sign-in on the root user, and an admin user (IAM Identity Center) for everyday use, never the root.
2. **Tools:** install Terraform 1.13 or later and the AWS CLI, then sign in as that admin (`aws configure sso`).
3. **The variables:** make `infra/terraform.tfvars` (git ignores it) with:
   ```hcl
   alarm_email    = "you@example.com"
   admin_cidr     = "203.0.113.7/32"   # your address, from whatismyip
   ssh_public_key = "ssh-ed25519 AAAA... you@pc"
   ```
4. **Apply:** from `infra/`, run `terraform init`, then `terraform plan`, read it, then `terraform apply`.
5. **Confirm the emails:** AWS sends two, one from the budget and one from the alarms topic. Each needs its link clicking once.
6. **The backup key:** run `aws iam create-access-key --user-name birl-backup`. On the server, as root, run `aws configure` with that key and region `eu-west-2`. The key's secret never enters Terraform's state.
7. **Then deploy/README.md:** put the `backup_target` output in the server's `.env` as `BACKUP_TARGET`.
8. **Once sign-in is in:** point the domain's A record at `server_ip`. When the site answers on HTTPS, set `health_check_enabled = true` and apply again.

## The state

Terraform keeps what it made in `terraform.tfstate`, in `infra/` (git ignores it). Back it up; the bucket isn't the place, as it's for the database. It holds no secrets: the backup key is made outside Terraform. Moving it to an S3 backend can come later, if anyone else ever applies this.

## Not here yet

- **Memory, CPU and disk alarms.** Lightsail's own metrics don't reach CloudWatch, and memory and disk need an agent on the server. That's the next step: a small timer on the server sending them, with alarms, at about 80% memory or disk.
- **A role for GitHub Actions (OIDC).** CI publishes images to GitHub's own registry and the server pulls them, so Actions needs no AWS access yet.
