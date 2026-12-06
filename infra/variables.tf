variable "alarm_email" {
  description = "Where the budget and the site's alarms are emailed (Connor's). Each needs confirming once, from the email AWS sends."
  type        = string
}

variable "admin_cidr" {
  description = "The one address allowed to SSH to the server, as CIDR (\"203.0.113.7/32\"). Nothing else gets port 22."
  type        = string
  validation {
    condition     = can(cidrhost(var.admin_cidr, 0)) && var.admin_cidr != "0.0.0.0/0"
    error_message = "Give one address or a small range, never the whole internet."
  }
}

variable "ssh_public_key" {
  description = "The public half of the key for SSH to the server (the contents of a .pub file)."
  type        = string
}

variable "domain" {
  description = "The site's address, checked from outside for being up and quick."
  type        = string
  default     = "usebirl.co.uk"
}

variable "monthly_budget_usd" {
  description = "The monthly spend that emails a warning: at 80% spent, and when the month is forecast to go over. It covers the whole AWS account, which also runs another small server."
  type        = number
  default     = 30
}

variable "backup_days" {
  description = "How many days a nightly backup is kept before the bucket deletes it."
  type        = number
  default     = 35
}

variable "bundle_id" {
  description = "The Lightsail plan: small_3_0 is 2 GB (docs/PLAN.md: 1 GB is too tight for Java, PostgreSQL and the web server)."
  type        = string
  default     = "small_3_0"
}

variable "health_check_enabled" {
  description = "Whether the outside check runs: turn it on once the domain points at the server, or it alarms from the start."
  type        = bool
  default     = false
}
