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
