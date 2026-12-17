# AZ codes are looked up live instead of hardcoded — they are
# account/region-specific and this module must not guess them.
data "ncloud_zones" "available" {
  region = var.region
}

locals {
  # First 2 zones returned, matching AGENTS.md's "minimum 2 instances per
  # tier, spread for redundancy" requirement.
  zones = slice(data.ncloud_zones.available.zones, 0, 2)
}

resource "ncloud_vpc" "main" {
  name            = "${var.project_name}-vpc"
  ipv4_cidr_block = var.vpc_cidr
}
