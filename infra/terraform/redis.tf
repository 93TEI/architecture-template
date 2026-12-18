# Session store for Spring Session Data Redis (AGENTS.md section 2).
# Confirmed via `terraform providers schema -json` that the ncloud
# provider ships a real managed resource for this (ncloud_redis +
# ncloud_redis_config_group) — not approximated with ncloud_server, since
# a real managed service exists and this module never runs `terraform
# apply` anyway (so there is no practical difference between "write the
# real resource" and "write it as if it exists": they are the same text).
#
# Placed in the WAS subnet (Private, AZ #1) rather than a new 4th tier:
# Redis here only backs the WAS tier's own session storage, so it shares
# that tier's network boundary instead of inventing a new one.
resource "ncloud_redis_config_group" "session" {
  name          = "${var.project_name}-redis-cfg"
  redis_version = var.redis_version
  description   = "Spring Session Data Redis store config group."
}

resource "ncloud_redis" "session" {
  service_name       = "${var.project_name}-redis"
  server_name_prefix = "redis"
  vpc_no             = ncloud_vpc.main.vpc_no
  subnet_no          = ncloud_subnet.was[0].subnet_no
  config_group_no    = ncloud_redis_config_group.session.id

  # SIMPLE (single-node, no cluster sharding): matches the single-DB-
  # instance scope decision already made for MariaDB — HA/clustering is
  # explicitly out of scope for this minimal reference stack (see
  # infra/terraform/README.md TODOs).
  mode      = "SIMPLE"
  is_ha     = false
  is_backup = false
}

# ncloud_redis.access_control_group_no_list is computed (NCP assigns a
# default ACG automatically; it isn't settable as a resource argument the
# way ncloud_network_interface.access_control_groups is for ncloud_server
# — confirmed via the provider docs). So instead of creating our own ACG
# and attaching it, a rule is added directly onto the ACG NCP already
# created for this Redis instance, restricting it to the WAS subnet only.
resource "ncloud_access_control_group_rule" "redis" {
  access_control_group_no = ncloud_redis.session.access_control_group_no_list[0]

  dynamic "inbound" {
    for_each = var.was_subnet_cidrs
    content {
      protocol    = "TCP"
      port_range  = "6379"
      ip_block    = inbound.value
      description = "Redis from WAS subnet (Spring Session)"
    }
  }

  outbound {
    protocol    = "TCP"
    port_range  = "1-65535"
    ip_block    = "0.0.0.0/0"
    description = "All outbound (managed service internals)"
  }
}
