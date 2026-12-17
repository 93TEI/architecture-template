variable "region" {
  description = "Naver Cloud region code (e.g. KR)."
  type        = string
  default     = "KR"
}

variable "project_name" {
  description = "Prefix used for every resource name, so this stack can be instantiated more than once per account without name collisions."
  type        = string
  default     = "architecture-template"
}

# --- Network layout -----------------------------------------------------
# AGENTS.md section 5: 1 VPC, 3 tiers (Web/WAS/DB), each spread across 2
# availability zones for the "minimum 2 instances per tier" requirement.
# The actual zone CODES are looked up at apply-time via the ncloud_zones
# data source (see vpc.tf) instead of being hardcoded here, since they are
# account/region-specific and this file must not guess them.

variable "vpc_cidr" {
  description = "CIDR block for the VPC."
  type        = string
  default     = "10.0.0.0/16"
}

variable "web_subnet_cidrs" {
  description = "Public Web-subnet CIDRs, one per AZ (nginx instances)."
  type        = list(string)
  default     = ["10.0.1.0/24", "10.0.2.0/24"]
}

variable "was_subnet_cidrs" {
  description = "Private WAS-subnet CIDRs, one per AZ (Spring Boot + Spring Batch instances)."
  type        = list(string)
  default     = ["10.0.11.0/24", "10.0.12.0/24"]
}

variable "db_subnet_cidrs" {
  description = "Private DB-subnet CIDRs, one per AZ (MariaDB)."
  type        = list(string)
  default     = ["10.0.21.0/24", "10.0.22.0/24"]
}

variable "loadb_public_subnet_cidr" {
  description = "Dedicated usage_type=LOADB subnet for the public Web load balancer. NCP's ncloud_lb resources are documented to be placed in a subnet via subnet_no_list; LOADB is the enum value the provider docs label \"For LoadBalancer\", so each LB tier gets its own LOADB subnet rather than sharing a GEN server subnet."
  type        = string
  default     = "10.0.31.0/28"
}

variable "loadb_private_subnet_cidr" {
  description = "Dedicated usage_type=LOADB subnet shared by the private WAS and DB load balancers."
  type        = string
  default     = "10.0.32.0/28"
}

variable "natgw_subnet_cidr" {
  description = "Dedicated usage_type=NATGW subnet for the NAT Gateway (nat-gateway.tf), mirroring how the LOADB subnets above are dedicated to load balancers rather than shared with server traffic — this is what the provider's own docs/resources/nat_gateway.md example does."
  type        = string
  default     = "10.0.33.0/28"
}

# --- Compute --------------------------------------------------------------

variable "jenkins_ssh_allowed_cidr" {
  description = <<-EOT
    CIDR allowed to SSH into WAS instances on port 22 for Jenkins'
    direct-SSH deploy (AGENTS.md section 4). No default on purpose: the
    AGENTS.md infra diagram puts the WAS subnet entirely inside a Private
    subnet, but doesn't say where Jenkins itself runs relative to that
    subnet (on a bastion, peered VPC, VPN, or inside the VPC). That gap is
    not resolved here — forcing the caller to supply this value instead of
    defaulting to 0.0.0.0/0 is a deliberate guard against silently opening
    SSH to the internet; actually closing the gap (e.g. a bastion host or
    Jenkins-in-VPC) is a TODO, see infra/terraform/README.md.
  EOT
  type        = string
}

variable "server_image_name_filter" {
  description = "Regex used to select the base OS image via the ncloud_server_image data source's product_name filter (e.g. an Ubuntu LTS image). The exact image names available are account/region-specific — verify with `terraform plan` before apply, don't assume this regex matches on the first try."
  type        = string
  default     = "ubuntu-20.04"
}

variable "web_server_spec_filter" {
  description = "Regex for the ncloud_server_product data source's product_name filter, for Web/WAS instances. Kept small since this is a reference architecture, not a sizing exercise."
  type        = string
  default     = "2.*vCPU.*4GB"
}

variable "db_server_spec_filter" {
  description = "Regex for the ncloud_server_product data source's product_name filter, for the DB instance."
  type        = string
  default     = "2.*vCPU.*8GB"
}

# --- Application bootstrap (consumed by init scripts, see compute.tf) -----

variable "db_name" {
  description = "Application database name, created by the DB instance's init script."
  type        = string
  default     = "architecture_template"
}

variable "db_username" {
  description = "Application DB user, created by the DB instance's init script. Must match SPRING_DATASOURCE_USERNAME in the app's deploy environment file."
  type        = string
}

variable "db_password" {
  description = "Application DB user's password. No default — must be supplied via a non-committed terraform.tfvars, TF_VAR_db_password, or a secrets manager. Never commit a real value (terraform.tfvars is gitignored; only terraform.tfvars.example is tracked, with placeholder text)."
  type        = string
  sensitive   = true
}
