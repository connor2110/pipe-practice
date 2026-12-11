# Telling Connor (docs/PLAN.md: a billing alert, and alarms from day one emailed to him).

# The money: an email at 80% of the month's budget spent, and when the month is forecast to go over.
resource "aws_budgets_budget" "monthly" {
  name         = "birl-monthly"
  budget_type  = "COST"
  limit_amount = tostring(var.monthly_budget_usd)
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 80
    threshold_type             = "PERCENTAGE"
    notification_type          = "ACTUAL"
    subscriber_email_addresses = [var.alarm_email]
  }

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 100
    threshold_type             = "PERCENTAGE"
    notification_type          = "FORECASTED"
    subscriber_email_addresses = [var.alarm_email]
  }
}

# The site, from outside: Route 53 asks for https://domain/api/health every 30 seconds from
# several places, which answers only if the API is up and reaches the database. Off until the
# domain points at the server (health_check_enabled).
resource "aws_sns_topic" "alarms" {
  provider = aws.us_east_1
  name     = "birl-alarms"
}

resource "aws_sns_topic_subscription" "alarms_email" {
  provider  = aws.us_east_1
  topic_arn = aws_sns_topic.alarms.arn
  protocol  = "email"
  endpoint  = var.alarm_email
}

resource "aws_route53_health_check" "site" {
  count             = var.health_check_enabled ? 1 : 0
  fqdn              = var.domain
  port              = 443
  type              = "HTTPS"
  resource_path     = "/api/health"
  request_interval  = 30
  failure_threshold = 3
  measure_latency   = true
  tags = {
    Name = "birl-site"
  }
}

# Down: most checkers failing for two minutes running.
resource "aws_cloudwatch_metric_alarm" "site_down" {
  count               = var.health_check_enabled ? 1 : 0
  provider            = aws.us_east_1
  alarm_name          = "birl-site-down"
  alarm_description   = "Birl isn't answering at https://${var.domain}/api/health"
  namespace           = "AWS/Route53"
  metric_name         = "HealthCheckStatus"
  dimensions          = { HealthCheckId = aws_route53_health_check.site[0].id }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 2
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  alarm_actions       = [aws_sns_topic.alarms.arn]
  ok_actions          = [aws_sns_topic.alarms.arn]
}

# Slow: the first byte taking over 2 seconds on average for 10 minutes.
resource "aws_cloudwatch_metric_alarm" "site_slow" {
  count               = var.health_check_enabled ? 1 : 0
  provider            = aws.us_east_1
  alarm_name          = "birl-site-slow"
  alarm_description   = "Birl is slow to answer at https://${var.domain}/api/health"
  namespace           = "AWS/Route53"
  metric_name         = "TimeToFirstByte"
  dimensions          = { HealthCheckId = aws_route53_health_check.site[0].id }
  statistic           = "Average"
  period              = 300
  evaluation_periods  = 2
  comparison_operator = "GreaterThanThreshold"
  threshold           = 2000
  alarm_actions       = [aws_sns_topic.alarms.arn]
  ok_actions          = [aws_sns_topic.alarms.arn]
}

# The server itself (deploy/metrics.sh, every minute), in London with its own topic: memory or disk
# at 80% for 10 minutes, CPU at 90% for 15 (docs/PLAN.md: the signs it's time for a bigger server),
# and silence for 10 minutes, which means the server is down or can't reach AWS.
resource "aws_sns_topic" "server_alarms" {
  name = "birl-server-alarms"
}

resource "aws_sns_topic_subscription" "server_alarms_email" {
  topic_arn = aws_sns_topic.server_alarms.arn
  protocol  = "email"
  endpoint  = var.alarm_email
}

locals {
  server_alarms = {
    memory = { metric = "MemoryUsedPercent", threshold = 80, minutes = 10, what = "memory" }
    disk   = { metric = "DiskUsedPercent", threshold = 80, minutes = 10, what = "disk" }
    cpu    = { metric = "CpuUsedPercent", threshold = 90, minutes = 15, what = "CPU" }
  }
}

resource "aws_cloudwatch_metric_alarm" "server" {
  for_each            = local.server_alarms
  alarm_name          = "birl-server-${each.key}"
  alarm_description   = "Birl's server has used over ${each.value.threshold}% of its ${each.value.what} for ${each.value.minutes} minutes"
  namespace           = "Birl"
  metric_name         = each.value.metric
  statistic           = "Average"
  period              = 60
  evaluation_periods  = each.value.minutes
  comparison_operator = "GreaterThanThreshold"
  threshold           = each.value.threshold
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.server_alarms.arn]
  ok_actions          = [aws_sns_topic.server_alarms.arn]
}

resource "aws_cloudwatch_metric_alarm" "server_silent" {
  alarm_name          = "birl-server-silent"
  alarm_description   = "Birl's server has sent no figures for 10 minutes: it may be down"
  namespace           = "Birl"
  metric_name         = "MemoryUsedPercent"
  statistic           = "SampleCount"
  period              = 60
  evaluation_periods  = 10
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  treat_missing_data  = "breaching"
  alarm_actions       = [aws_sns_topic.server_alarms.arn]
  ok_actions          = [aws_sns_topic.server_alarms.arn]
}

# A deploy that failed (builder note 53, A): deploy.sh sends DeployFailed every run, 1 when it
# failed (the backup before new migrations, the pull, or the new containers never healthy). The
# site-down check sees the API only if the failure took it down; this one sees a deploy that left
# the old version running.
resource "aws_cloudwatch_metric_alarm" "deploy_failed" {
  alarm_name          = "birl-deploy-failed"
  alarm_description   = "A deploy of Birl failed: journalctl -u birl-deploy on the server says why"
  namespace           = "Birl"
  metric_name         = "DeployFailed"
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  threshold           = 1
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.server_alarms.arn]
  ok_actions          = [aws_sns_topic.server_alarms.arn]
}
