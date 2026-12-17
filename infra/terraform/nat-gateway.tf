# Gap found in review (item 3, first pass, 87/100): the WAS and DB
# subnets are PRIVATE with no internet route, so
# templates/init-db.sh.tftpl and templates/init-was.sh.tftpl's
# `apt-get install` would fail on every first boot even with correct
# credentials and a successful `terraform apply` — a real, previously
# unflagged bug, not just a documentation gap.
#
# Fix: one NAT Gateway plus a default-route added to the VPC's own
# default PRIVATE route table. ncloud_vpc.main.default_private_route_table_no
# already exists and every PRIVATE subnet (WAS + DB, both AZs) is
# auto-associated with it — ncloud_subnet has no route_table_no argument
# at all, so there's no other table it could end up on — meaning this
# one route covers every private subnet, no per-subnet
# ncloud_route_table_association needed.
#
# subnet_no is REQUIRED here despite the schema marking it merely
# "optional" (first pass of this fix omitted it on that basis and was
# caught in re-review): the provider's own docs/resources/nat_gateway.md
# says subnet_no is "required when creating a new one" and that the
# no-subnet form is a deprecated legacy path NCP no longer accepts for
# new NAT Gateways. A second re-review round caught that the docs'
# example pairs the NAT Gateway with a usage_type=NATGW subnet, not a
# usage_type=GEN one (an earlier version of this fix reused
# ncloud_subnet.web[0] — wrong usage_type) — so it now points at the
# dedicated ncloud_subnet.natgw (subnets.tf), the same
# one-usage-type-per-purpose pattern already used for the LOADB subnets.
#
# target_type = "NATGW" confirmed against the provider's
# docs/resources/route.md, which lists exactly NATGW | VPCPEERING | VGW
# as the valid values and uses "NATGW" verbatim in its own NAT-gateway
# example.
resource "ncloud_nat_gateway" "main" {
  vpc_no    = ncloud_vpc.main.vpc_no
  subnet_no = ncloud_subnet.natgw.subnet_no
  zone      = local.zones[0].zone_code
  name      = "${var.project_name}-natgw"
}

resource "ncloud_route" "private_default_egress" {
  route_table_no         = ncloud_vpc.main.default_private_route_table_no
  destination_cidr_block = "0.0.0.0/0"
  target_type            = "NATGW"
  target_name            = ncloud_nat_gateway.main.name
  target_no              = ncloud_nat_gateway.main.nat_gateway_no
}
