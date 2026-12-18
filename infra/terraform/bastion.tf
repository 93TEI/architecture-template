# Jenkins -> WAS SSH access path. WAS lives in a Private subnet with no
# direct route from the internet (by design, AGENTS.md section 5), so
# Jenkins (wherever it runs) cannot SSH straight to WAS to run
# deploy/scripts/remote-deploy.sh. Two options were compared:
#   A) a bastion host here in the Web (Public) subnet, used as an SSH
#      ProxyJump hop.
#   B) move Jenkins itself into the VPC's private network.
# B was rejected: it solves "Jenkins -> WAS" but just relocates the same
# class of problem one level up ("how does Jenkins itself get reached,
# by webhooks/developers/etc, if it's now also private"). A doesn't
# introduce that new problem, so it's the one implemented here.
#
# Reuses the existing Web subnet (already Public) rather than a new
# dedicated subnet, to keep this minimal reference stack's network
# layout unchanged otherwise.

resource "ncloud_access_control_group" "bastion" {
  vpc_no      = ncloud_vpc.main.vpc_no
  name        = "${var.project_name}-acg-bastion"
  description = "Bastion host: SSH only from ops_allowed_cidr (no default — must be set explicitly, never 0.0.0.0/0)."
}

resource "ncloud_access_control_group_rule" "bastion" {
  access_control_group_no = ncloud_access_control_group.bastion.access_control_group_no

  inbound {
    protocol    = "TCP"
    port_range  = "22"
    ip_block    = var.ops_allowed_cidr
    description = "SSH from operator/Jenkins' own network"
  }

  outbound {
    protocol    = "TCP"
    port_range  = "22"
    ip_block    = "0.0.0.0/0"
    description = "SSH onward to WAS instances only (ProxyJump hop)"
  }
}

resource "ncloud_network_interface" "bastion" {
  name                  = "${var.project_name}-nic-bastion"
  subnet_no             = ncloud_subnet.web[0].subnet_no
  access_control_groups = [ncloud_access_control_group.bastion.access_control_group_no]
}

resource "ncloud_server" "bastion" {
  name                      = "${var.project_name}-bastion"
  login_key_name            = ncloud_login_key.main.key_name
  server_image_product_code = data.ncloud_server_image.base.product_code
  server_product_code       = data.ncloud_server_product.web_was.product_code
  # No init_script: a bastion needs nothing beyond a clean OS and SSH
  # (already present on the base image) — unlike Web/WAS/DB, there is no
  # app-specific first-boot setup to automate here.

  network_interface {
    network_interface_no = ncloud_network_interface.bastion.network_interface_no
    order                = 0
  }
}
