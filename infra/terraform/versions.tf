# Provider/resource argument names below were confirmed against the real
# NaverCloudPlatform/ncloud provider (v4.0.7) via `terraform providers
# schema -json` and the provider's docs/resources/*.md on GitHub — not
# guessed. See infra/terraform/README.md "검증 방법" for how.

terraform {
  required_version = ">= 1.5.0"

  required_providers {
    ncloud = {
      source  = "NaverCloudPlatform/ncloud"
      version = "~> 4.0"
    }
  }
}

# Credentials are NOT passed here. The provider falls back to the
# NCLOUD_ACCESS_KEY / NCLOUD_SECRET_KEY environment variables on its own
# (confirmed in the provider source, internal/provider/provider.go,
# getOrFromEnv calls) when access_key/secret_key are omitted from this
# block, so no secret ever needs to live in .tf/.tfvars files.
#
# support_vpc = true selects the VPC platform (required for every
# resource used in this module — ncloud_vpc, ncloud_subnet, ncloud_lb,
# etc. are all VPC-only resources); the provider errors out ("Classic
# environment is no longer supported") if this is left false.
provider "ncloud" {
  region      = var.region
  support_vpc = true
}
