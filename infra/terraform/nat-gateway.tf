# Gap found in review (item 3, first pass, 87/100): the WAS and DB
# subnets are PRIVATE with no internet route, so
# templates/init-db.sh.tftpl and templates/init-was.sh.tftpl's
# `apt-get install` would fail on every first boot even with correct
# credentials and a successful `terraform apply` — a real, previously
# unflagged bug, not just a documentation gap.
#
# subnet_no is REQUIRED here despite the schema marking it merely
# "optional": the provider's own docs/resources/nat_gateway.md says
# subnet_no is "required when creating a new one" and that the
# no-subnet form is a deprecated legacy path NCP no longer accepts for
# new NAT Gateways. The subnet must be usage_type=NATGW (confirmed
# against that same docs example), not a usage_type=GEN subnet.
#
# target_type = "NATGW" confirmed against the provider's
# docs/resources/route.md, which lists exactly NATGW | VPCPEERING | VGW
# as the valid values and uses "NATGW" verbatim in its own NAT-gateway
# example.
#
# Second fix (this round, explicit instruction): one NAT Gateway per AZ
# instead of a single shared one. A single NAT Gateway in AZ #1 meant
# AZ #2's WAS/DB servers — otherwise healthy — lost all outbound
# internet access the moment AZ #1 failed, even though the point of
# spreading servers across 2 AZs was to survive exactly that kind of
# failure. The VPC's single shared default_private_route_table_no can't
# express "route AZ #1's subnets to NAT #1, AZ #2's subnets to NAT #2" —
# only one default route fits on it — so each AZ gets its own custom
# ncloud_route_table (supported_subnet_type=PRIVATE), associated only
# with that AZ's WAS/DB subnets via ncloud_route_table_association.
resource "ncloud_nat_gateway" "main" {
  count = length(local.zones)

  vpc_no    = ncloud_vpc.main.vpc_no
  subnet_no = ncloud_subnet.natgw[count.index].subnet_no
  zone      = local.zones[count.index].zone_code
  name      = "${var.project_name}-natgw-${count.index}"
}

resource "ncloud_route_table" "private" {
  count = length(local.zones)

  vpc_no                = ncloud_vpc.main.vpc_no
  supported_subnet_type = "PRIVATE"
  name                  = "${var.project_name}-rt-private-${count.index}"
  description           = "Private-subnet route table for AZ #${count.index}, routed to that AZ's own NAT Gateway only."
}

resource "ncloud_route" "private_default_egress" {
  count = length(local.zones)

  route_table_no         = ncloud_route_table.private[count.index].route_table_no
  destination_cidr_block = "0.0.0.0/0"
  target_type            = "NATGW"
  target_name            = ncloud_nat_gateway.main[count.index].name
  target_no              = ncloud_nat_gateway.main[count.index].nat_gateway_no
}

# Explicit per-AZ association: each AZ's WAS/DB subnet is pinned to that
# same AZ's route table (and therefore that AZ's own NAT Gateway) —
# replaces relying on the VPC's shared default_private_route_table_no,
# which every PRIVATE subnet is auto-associated with and which cannot
# express per-AZ routing.
resource "ncloud_route_table_association" "was" {
  count = length(local.zones)

  route_table_no = ncloud_route_table.private[count.index].route_table_no
  subnet_no      = ncloud_subnet.was[count.index].subnet_no
}

resource "ncloud_route_table_association" "db" {
  count = length(local.zones)

  route_table_no = ncloud_route_table.private[count.index].route_table_no
  subnet_no      = ncloud_subnet.db[count.index].subnet_no
}
