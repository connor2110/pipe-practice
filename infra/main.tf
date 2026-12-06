# Birl's AWS (release 3; docs/PLAN.md section 9, "Hosting shape"): one Lightsail server in London
# running the Compose stack in deploy/, a bucket for its nightly backups, a monthly budget, and a
# check from outside that emails when the site is down or slow. Written and validated in CI; Connor
# applies it once his AWS account is set up (infra/README.md).

terraform {
  required_version = ">= 1.13"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }
}

provider "aws" {
  region = "eu-west-2"
  default_tags {
    tags = {
      app = "birl"
    }
  }
}

# Route 53's health checks report their metrics in us-east-1, so their alarms live there.
provider "aws" {
  alias  = "us_east_1"
  region = "us-east-1"
  default_tags {
    tags = {
      app = "birl"
    }
  }
}
