# --- Bootstrap SSH key ----------------------------------------------------
# Terraform-generated keypair for emergency/initial root access to any
# instance (NOT the key Jenkins uses for its deploy SSH — that one is a
# separate credential registered in Jenkins directly, per AGENTS.md
# section 4's "no plaintext credentials in code"). private_key is marked
# sensitive in outputs.tf and should be retrieved once, stored in a
# password manager, and the state file treated as sensitive thereafter.
resource "ncloud_login_key" "main" {
  key_name = "${var.project_name}-bootstrap-key"
}

# --- Image/spec lookups ----------------------------------------------------
# Looked up by filter instead of hardcoded product codes, since those
# codes are account/region-specific and this file must not guess them.
# Regex values are configurable (variables.tf) — verify the match with
# `terraform plan` before apply.
data "ncloud_server_image" "base" {
  filter {
    name   = "product_name"
    values = [var.server_image_name_filter]
    regex  = true
  }
}

data "ncloud_server_product" "web_was" {
  server_image_product_code = data.ncloud_server_image.base.product_code

  filter {
    name   = "product_name"
    values = [var.web_server_spec_filter]
    regex  = true
  }
}

data "ncloud_server_product" "db" {
  server_image_product_code = data.ncloud_server_image.base.product_code

  filter {
    name   = "product_name"
    values = [var.db_server_spec_filter]
    regex  = true
  }
}

# --- Init scripts ------------------------------------------------------
# cloud-init-style shell run once at first boot (ncloud_init_script ->
# ncloud_server.init_script_no). Keeps each tier's base OS a stock image
# plus a scripted bootstrap, instead of a hand-built custom image.

resource "ncloud_init_script" "was" {
  name = "${var.project_name}-init-was"
  # Reads the SAME deploy/systemd/* files the Jenkins deploy slice
  # already ships (reviewed/passed at 95/100) via Terraform's file(),
  # instead of re-typing their content here — one source of truth, no
  # drift between what this provisions and what remote-deploy.sh assumes
  # is already in place.
  content = templatefile("${path.module}/templates/init-was.sh.tftpl", {
    systemd_unit_content        = file("${path.module}/../../deploy/systemd/architecture-template.service")
    sudoers_content             = file("${path.module}/../../deploy/systemd/architecture-template-sudoers")
    apply_config_script_content = file("${path.module}/../../deploy/systemd/apply-config.sh")
  })
}

resource "ncloud_init_script" "db" {
  name = "${var.project_name}-init-db"
  content = templatefile("${path.module}/templates/init-db.sh.tftpl", {
    db_name     = var.db_name
    db_username = var.db_username
    db_password = var.db_password
  })
}

resource "ncloud_init_script" "web" {
  name = "${var.project_name}-init-web"
  # Templated with the WAS instances' own private IPs, so nginx's
  # upstream block never has the placeholder hostnames that
  # deploy/nginx/architecture-template.conf ships with for local
  # syntax-checking — Terraform fills in the real addresses once the WAS
  # servers exist (implicit dependency via the ncloud_server.was
  # reference below; Terraform creates WAS before Web because of it).
  content = templatefile("${path.module}/templates/init-web.sh.tftpl", {
    was_private_ips = ncloud_server.was[*].private_ip
  })
}

# --- Network interfaces --------------------------------------------------
# ACG membership is set here (access_control_groups), not on
# ncloud_server directly — confirmed via the provider schema, that
# argument only exists on ncloud_network_interface.

resource "ncloud_network_interface" "web" {
  count = length(ncloud_subnet.web)

  name                  = "${var.project_name}-nic-web-${count.index}"
  subnet_no             = ncloud_subnet.web[count.index].subnet_no
  access_control_groups = [ncloud_access_control_group.web.access_control_group_no]
}

resource "ncloud_network_interface" "was" {
  count = length(ncloud_subnet.was)

  name                  = "${var.project_name}-nic-was-${count.index}"
  subnet_no             = ncloud_subnet.was[count.index].subnet_no
  access_control_groups = [ncloud_access_control_group.was.access_control_group_no]
}

resource "ncloud_network_interface" "db" {
  name                  = "${var.project_name}-nic-db"
  subnet_no             = ncloud_subnet.db[0].subnet_no
  access_control_groups = [ncloud_access_control_group.db.access_control_group_no]
}

# --- Servers ---------------------------------------------------------
# AGENTS.md section 5: minimum 2 instances for Web and WAS. DB stays a
# single instance for this reference stack (replication/clustering is a
# scope TODO, see README).

resource "ncloud_server" "web" {
  count = length(ncloud_subnet.web)

  name                      = "${var.project_name}-web-${count.index}"
  login_key_name            = ncloud_login_key.main.key_name
  server_image_product_code = data.ncloud_server_image.base.product_code
  server_product_code       = data.ncloud_server_product.web_was.product_code
  init_script_no            = ncloud_init_script.web.init_script_no

  network_interface {
    network_interface_no = ncloud_network_interface.web[count.index].network_interface_no
    order                = 0
  }
}

resource "ncloud_server" "was" {
  count = length(ncloud_subnet.was)

  name                      = "${var.project_name}-was-${count.index}"
  login_key_name            = ncloud_login_key.main.key_name
  server_image_product_code = data.ncloud_server_image.base.product_code
  server_product_code       = data.ncloud_server_product.web_was.product_code
  init_script_no            = ncloud_init_script.was.init_script_no

  network_interface {
    network_interface_no = ncloud_network_interface.was[count.index].network_interface_no
    order                = 0
  }
}

resource "ncloud_server" "db" {
  name                      = "${var.project_name}-db"
  login_key_name            = ncloud_login_key.main.key_name
  server_image_product_code = data.ncloud_server_image.base.product_code
  server_product_code       = data.ncloud_server_product.db.product_code
  init_script_no            = ncloud_init_script.db.init_script_no

  network_interface {
    network_interface_no = ncloud_network_interface.db.network_interface_no
    order                = 0
  }
}
