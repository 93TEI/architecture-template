# Every subnet uses the VPC's own default Network ACL (ncloud_vpc.main's
# computed default_network_acl_no) rather than a custom one: traffic
# control between tiers is enforced by Access Control Groups
# (security-groups.tf), the same layering NCP's own VPC guides use (NACL
# = coarse subnet-level, ACG = the real per-instance firewall). Adding
# custom per-subnet NACL rules on top would duplicate what the ACGs
# already enforce, so it's left out of this minimal reference stack.

resource "ncloud_subnet" "web" {
  count = length(var.web_subnet_cidrs)

  vpc_no         = ncloud_vpc.main.vpc_no
  subnet         = var.web_subnet_cidrs[count.index]
  zone           = local.zones[count.index].zone_code
  network_acl_no = ncloud_vpc.main.default_network_acl_no
  subnet_type    = "PUBLIC"
  usage_type     = "GEN"
  name           = "${var.project_name}-web-${count.index}"
}

resource "ncloud_subnet" "was" {
  count = length(var.was_subnet_cidrs)

  vpc_no         = ncloud_vpc.main.vpc_no
  subnet         = var.was_subnet_cidrs[count.index]
  zone           = local.zones[count.index].zone_code
  network_acl_no = ncloud_vpc.main.default_network_acl_no
  subnet_type    = "PRIVATE"
  usage_type     = "GEN"
  name           = "${var.project_name}-was-${count.index}"
}

resource "ncloud_subnet" "db" {
  count = length(var.db_subnet_cidrs)

  vpc_no         = ncloud_vpc.main.vpc_no
  subnet         = var.db_subnet_cidrs[count.index]
  zone           = local.zones[count.index].zone_code
  network_acl_no = ncloud_vpc.main.default_network_acl_no
  subnet_type    = "PRIVATE"
  usage_type     = "GEN"
  name           = "${var.project_name}-db-${count.index}"
}

# Dedicated LOADB-usage subnets. NCP's ncloud_lb resources sit in their
# own subnet (via subnet_no_list), separate from the GEN subnets the
# server instances themselves live in. One per visibility (public/private)
# is enough for this reference stack; it is not itself AZ-redundant the
# way the server subnets are (NCP's managed LB service handles its own
# internal redundancy, so this simplification is intentional, not an
# oversight — see infra/terraform/README.md).
resource "ncloud_subnet" "loadb_public" {
  vpc_no         = ncloud_vpc.main.vpc_no
  subnet         = var.loadb_public_subnet_cidr
  zone           = local.zones[0].zone_code
  network_acl_no = ncloud_vpc.main.default_network_acl_no
  subnet_type    = "PUBLIC"
  usage_type     = "LOADB"
  name           = "${var.project_name}-loadb-public"
}

resource "ncloud_subnet" "loadb_private" {
  vpc_no         = ncloud_vpc.main.vpc_no
  subnet         = var.loadb_private_subnet_cidr
  zone           = local.zones[0].zone_code
  network_acl_no = ncloud_vpc.main.default_network_acl_no
  subnet_type    = "PRIVATE"
  usage_type     = "LOADB"
  name           = "${var.project_name}-loadb-private"
}

# Dedicated NATGW-usage subnet for the NAT Gateway (nat-gateway.tf).
# Reusing the Web/GEN subnet for this was flagged in review as
# contradicting the provider's own docs/resources/nat_gateway.md
# example, which pairs the NAT Gateway with a usage_type=NATGW subnet —
# the same dedicated-subnet-per-purpose pattern already used above for
# usage_type=LOADB, now applied consistently to the NAT Gateway too.
#
# One per AZ (not just zones[0]): a single shared NAT Gateway meant that
# if that one AZ went down, the *other* AZ's WAS/DB servers lost internet
# egress too even though they themselves were healthy — servers were
# AZ-redundant but the "way out" wasn't. Fixed per explicit instruction;
# see nat-gateway.tf for the matching per-AZ NAT Gateway + route table.
resource "ncloud_subnet" "natgw" {
  count = length(local.zones)

  vpc_no         = ncloud_vpc.main.vpc_no
  subnet         = var.natgw_subnet_cidrs[count.index]
  zone           = local.zones[count.index].zone_code
  network_acl_no = ncloud_vpc.main.default_network_acl_no
  subnet_type    = "PUBLIC"
  usage_type     = "NATGW"
  name           = "${var.project_name}-natgw-subnet-${count.index}"
}
