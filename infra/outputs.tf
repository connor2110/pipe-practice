output "server_ip" {
  description = "The server's fixed address: point birlpractice.com's A record here (once sign-in is in)."
  value       = aws_lightsail_static_ip.birl.ip_address
}

output "backup_target" {
  description = "BACKUP_TARGET for the server's /opt/birl/.env."
  value       = "s3://${aws_s3_bucket.backups.bucket}/nightly"
}

output "server_user" {
  description = "The IAM user whose access key the server uses for backups and its figures (made by hand: infra/README.md)."
  value       = aws_iam_user.server.name
}
