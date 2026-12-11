#!/bin/sh
# The server's first boot (Lightsail user data, run once as root): Docker and its Compose plugin from
# Docker's own repository, the AWS CLI for the backups, and unattended security updates. Setting up
# Birl itself is deploy/README.md.
# Plain sh, not bash: Lightsail wraps user data in its own script and runs it with sh, which ignores
# the first line, so a bash-only option (pipefail) stopped it before it started (6 Dec 2026).
set -eu
export DEBIAN_FRONTEND=noninteractive

apt-get update
apt-get install -y ca-certificates curl unzip unattended-upgrades python3

install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc
. /etc/os-release
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu ${VERSION_CODENAME} stable" \
  > /etc/apt/sources.list.d/docker.list
apt-get update
apt-get install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin
systemctl enable --now docker

curl -fsSL "https://awscli.amazonaws.com/awscli-exe-linux-x86_64.zip" -o /tmp/awscliv2.zip
unzip -q /tmp/awscliv2.zip -d /tmp
/tmp/aws/install
rm -rf /tmp/aws /tmp/awscliv2.zip

dpkg-reconfigure -f noninteractive unattended-upgrades
install -d -m 0755 /opt/birl
