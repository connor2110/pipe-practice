# The server: Ubuntu 24.04 on a 2 GB Lightsail plan in London, with a fixed address, and only
# ports 80 and 443 open to everyone (Caddy), 22 to Connor's address alone.

resource "aws_lightsail_key_pair" "admin" {
  name       = "birl-admin"
  public_key = var.ssh_public_key
}

resource "aws_lightsail_instance" "birl" {
  name              = "birl"
  availability_zone = "eu-west-2a"
  blueprint_id      = "ubuntu_24_04"
  bundle_id         = var.bundle_id
  key_pair_name     = aws_lightsail_key_pair.admin.name
  # First boot: Docker with Compose, and the AWS CLI for the backups. The rest is deploy/README.md.
  user_data = file("${path.module}/first-boot.sh")

  # The live server holds the database and /opt/birl/.env: never replaced or destroyed by a plan.
  # User data runs only at first boot, so a change to first-boot.sh is for a new server, not this
  # one; without this, a plan wanted to replace it (builder note 34, 8 Dec 2026).
  lifecycle {
    ignore_changes  = [user_data]
    prevent_destroy = true
  }
}

# Its own name: Lightsail refuses two resources named alike ("Some names are already in use").
resource "aws_lightsail_static_ip" "birl" {
  name = "birl-ip"
}

resource "aws_lightsail_static_ip_attachment" "birl" {
  static_ip_name = aws_lightsail_static_ip.birl.name
  instance_name  = aws_lightsail_instance.birl.name
}

# Replaces Lightsail's default ports: this list is the whole firewall.
resource "aws_lightsail_instance_public_ports" "birl" {
  instance_name = aws_lightsail_instance.birl.name

  port_info {
    protocol  = "tcp"
    from_port = 80
    to_port   = 80
    cidrs     = ["0.0.0.0/0"]
  }

  port_info {
    protocol  = "tcp"
    from_port = 443
    to_port   = 443
    cidrs     = ["0.0.0.0/0"]
  }

  port_info {
    protocol  = "tcp"
    from_port = 22
    to_port   = 22
    cidrs     = [var.admin_cidr]
  }
}
