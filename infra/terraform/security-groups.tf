# Each tier gets its own ACG, attached to instances via each server's
# ncloud_network_interface (see compute.tf) — not via any "security
# group" argument directly on ncloud_server, which doesn't have one; ACG
# membership lives on the network interface, confirmed via the provider
# schema (ncloud_network_interface.access_control_groups is the only
# resource argument that actually sets it).

resource "ncloud_access_control_group" "web" {
  vpc_no      = ncloud_vpc.main.vpc_no
  name        = "${var.project_name}-acg-web"
  description = "Web tier (nginx): inbound HTTP/HTTPS from the internet only."
}

resource "ncloud_access_control_group_rule" "web" {
  access_control_group_no = ncloud_access_control_group.web.access_control_group_no

  inbound {
    protocol    = "TCP"
    port_range  = "80"
    ip_block    = "0.0.0.0/0"
    description = "HTTP from internet"
  }
  inbound {
    protocol    = "TCP"
    port_range  = "443"
    ip_block    = "0.0.0.0/0"
    description = "HTTPS from internet"
  }

  # Outbound left open (0.0.0.0/0): nginx needs it for OS package
  # installs during the init script and for proxying to WAS. Tightening
  # this to only the WAS subnet/port is a reasonable follow-up but is
  # left out of this minimal reference stack — TODO.
  outbound {
    protocol    = "TCP"
    port_range  = "1-65535"
    ip_block    = "0.0.0.0/0"
    description = "All outbound (see TODO above)"
  }
}

resource "ncloud_access_control_group" "was" {
  vpc_no      = ncloud_vpc.main.vpc_no
  name        = "${var.project_name}-acg-was"
  description = "WAS tier (Spring Boot/Batch): inbound app port from Web subnet only, SSH from Jenkins only."
}

resource "ncloud_access_control_group_rule" "was" {
  access_control_group_no = ncloud_access_control_group.was.access_control_group_no

  dynamic "inbound" {
    for_each = var.web_subnet_cidrs
    content {
      protocol    = "TCP"
      port_range  = "8081"
      ip_block    = inbound.value
      description = "App port from Web subnet (nginx)"
    }
  }

  inbound {
    protocol    = "TCP"
    port_range  = "22"
    ip_block    = var.jenkins_ssh_allowed_cidr
    description = "SSH for Jenkins direct-SSH deploy (AGENTS.md section 4)"
  }

  outbound {
    protocol    = "TCP"
    port_range  = "1-65535"
    ip_block    = "0.0.0.0/0"
    description = "All outbound (package installs, DB access, Keycloak/Redis calls)"
  }
}

resource "ncloud_access_control_group" "db" {
  vpc_no      = ncloud_vpc.main.vpc_no
  name        = "${var.project_name}-acg-db"
  description = "DB tier (MariaDB): inbound 3306 from WAS subnet only."
}

resource "ncloud_access_control_group_rule" "db" {
  access_control_group_no = ncloud_access_control_group.db.access_control_group_no

  dynamic "inbound" {
    for_each = var.was_subnet_cidrs
    content {
      protocol    = "TCP"
      port_range  = "3306"
      ip_block    = inbound.value
      description = "MariaDB from WAS subnet"
    }
  }

  outbound {
    protocol    = "TCP"
    port_range  = "1-65535"
    ip_block    = "0.0.0.0/0"
    description = "All outbound (OS package installs)"
  }
}
